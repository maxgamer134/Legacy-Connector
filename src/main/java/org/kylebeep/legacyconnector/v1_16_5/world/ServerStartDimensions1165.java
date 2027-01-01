package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Lifecycle;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.WorldData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensionGenerator;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensions;
import org.kylebeep.legacyconnector.v1_18_2.world.ModDimensions1182;
import org.kylebeep.legacyconnector.v1_19_2.migrate.RegistryOps1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixedIn1201;

/**
 * Dimension types and dimensions mods of 1.16.5 to 1.18.1 register when the server starts ({@link CodeDimensions}' source for mixins of {@code
 * MinecraftServer.loadLevel}, see {@link ServerStart1165}). The mods' handlers get registries that take both: the game's dimension types, the game's
 * dimensions, and for everything else the registries the source is given. What they add is written as data, so the world has it before it is made, under
 * the mod's own name and folder. In 1.16.5 {@code loadLevel} ran after the packs were read and the world's settings decoded, and a registration put its
 * entry over the one that held the name: a file of the same dimension or type lost, so these lie above all other packs.
 */
public final class ServerStartDimensions1165 {
    /** The source's name in the dimension files and in saved worlds: never change it. */
    static final String LABEL = "server-start";

    /** 1.16's and 1.17's {@code MinecraftServer.registryAccess()} (see {@link ServerStart1165#registryAccess()}). */
    interface OldRegistries {
        RegistryAccess registryAccess();
    }

    /** The registries of the collection running on this thread. */
    private static final ThreadLocal<RegistryAccess> COLLECTING = new ThreadLocal<>();

    private ServerStartDimensions1165() {}

    public static void install() {
        CodeDimensions.addLateSource(LABEL, ServerStartDimensions1165::collect);
    }

    /** While mods' handlers run here, the registries {@code RegistryAccess.builtin()} answers them (their dimension types can be written), else null. */
    public static RegistryAccess collecting() {
        return COLLECTING.get();
    }

    static void collect(MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries, long seed) {
        if (registries == null || !MixedIn1201.any(ServerStart1165.class)) return;
        run(types, stems, registries, seed, ServerStart1165::loadLevel);
    }

    /** Runs {@code start} on a server start that can still take dimensions, and hands on what it added. */
    static void run(MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries, long seed, Consumer<ServerStart1165> start) {
        MappedRegistry<DimensionType> allTypes = ModDimensions1182.gamesTypes();
        for (var e : types.entrySet()) CodeDimensions.register(allTypes, e.getKey(), e.getValue());
        Map<ResourceKey<DimensionType>, DimensionType> knownTypes = entries(allTypes);
        // 1.16's dimensions() held the world's dimensions when the server started, and 1.21.1's settings refuse a set without an overworld
        Map<ResourceKey<LevelStem>, LevelStem> knownStems = worldsStems(registries);
        MappedRegistry<LevelStem> allStems = new MappedRegistry<>(Registries.LEVEL_STEM, Lifecycle.stable());
        knownStems.forEach((key, stem) -> allStems.register(key, stem, RegistrationInfo.BUILT_IN));

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        WorldData world = server == null ? null : server.getWorldData();
        WorldGenSettings settings = Generators1165.worldGenSettings(seed, world == null || world.worldGenOptions().generateStructures(),
                world != null && world.worldGenOptions().generateBonusChest(), allStems);
        RegistryAccess.Frozen access = new WithTypes(allTypes, registries);
        RegistryAccess before = COLLECTING.get();
        COLLECTING.set(access);
        try {
            start.accept(new ServerStart1165(worldData(settings, world), access));
        } finally {
            if (before == null) COLLECTING.remove();
            else COLLECTING.set(before);
        }

        for (var e : allTypes.entrySet()) if (knownTypes.get(e.getKey()) != e.getValue()) CodeDimensions.put(types, e.getKey(), e.getValue());
        for (var e : allStems.entrySet()) {
            if (knownStems.get(e.getKey()) == e.getValue()) continue;
            CodeDimensions.register(stems, e.getKey(), named(e.getValue(), allTypes));
        }
    }

    private static <T> Map<ResourceKey<T>, T> entries(Registry<T> registry) {
        Map<ResourceKey<T>, T> out = new LinkedHashMap<>();
        for (var e : registry.entrySet()) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** {@code stem} with the registered holder of its type: a mod gives the type itself, which may be one of the game's. */
    private static LevelStem named(LevelStem stem, Registry<DimensionType> types) {
        if (stem.type().unwrapKey().isPresent()) return stem;
        Optional<ResourceKey<DimensionType>> key = types.getResourceKey(stem.type().value());
        if (key.isEmpty()) return stem;
        Holder<DimensionType> holder = types.getHolderOrThrow(key.get());
        return new LevelStem(holder, stem.generator());
    }

    /**
     * The dimensions there are without the mods asked here: a world's, less those written from code (a mod that asks first whether its dimension is there
     * must not find it), or before a world the three of the game's default preset.
     */
    private static Map<ResourceKey<LevelStem>, LevelStem> worldsStems(RegistryAccess registries) {
        Registry<LevelStem> world = registries.registry(Registries.LEVEL_STEM).orElse(null);
        if (world == null || world.get(LevelStem.OVERWORLD) == null) {
            return VanillaRegistries.createLookup().lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).value().createWorldDimensions().dimensions();
        }
        Map<ResourceKey<LevelStem>, LevelStem> out = entries(world);
        out.entrySet().removeIf(e -> !e.getKey().equals(LevelStem.OVERWORLD) && e.getValue().generator() instanceof CodeDimensionGenerator);
        return out;
    }

    /** World data that answers {@code settings}, and for the rest the running world's ({@code world}; null: there is none yet, and such a question throws). */
    private static WorldData worldData(WorldGenSettings settings, WorldData world) {
        return (WorldData) Proxy.newProxyInstance(ServerStartDimensions1165.class.getClassLoader(), new Class<?>[] {WorldData.class, RegistryOps1192.OwnSettings.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "legacyconnector$worldGenSettings":
                            return settings;
                        case "worldGenOptions":
                            return settings.options();
                        case "equals":
                            return proxy == args[0];
                        case "hashCode":
                            return System.identityHashCode(proxy);
                        case "toString":
                            return "the world data of a server start collecting dimensions";
                        default:
                            if (world == null) throw new IllegalStateException("No world is loaded yet: " + method.getName() + " has no answer while dimensions are collected");
                            try {
                                return method.invoke(world, args);
                            } catch (InvocationTargetException e) {
                                throw e.getCause();
                            }
                    }
                });
    }

    /** {@code rest} with {@code types} as its dimension types. */
    private record WithTypes(MappedRegistry<DimensionType> types, RegistryAccess rest) implements RegistryAccess.Frozen {
        @Override
        @SuppressWarnings("unchecked")
        public <E> Optional<Registry<E>> registry(ResourceKey<? extends Registry<? extends E>> key) {
            return key.equals(Registries.DIMENSION_TYPE) ? Optional.of((Registry<E>) (Registry<?>) types) : rest.registry(key);
        }

        @Override
        public Stream<RegistryEntry<?>> registries() {
            return Stream.concat(Stream.of(new RegistryEntry<>(Registries.DIMENSION_TYPE, types)),
                    rest.registries().filter(e -> !e.key().equals(Registries.DIMENSION_TYPE)));
        }

        @Override
        public RegistryAccess.Frozen freeze() {
            return this;   // the default would freeze the types
        }
    }
}
