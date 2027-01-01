package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.mojang.serialization.Codec;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.util.StringRepresentable;
import net.neoforged.bus.api.BusBuilder;

/** Small Forge 1.18.2 / Minecraft 1.18.2 members whose shape changed by 1.21.1 (forward stage B call rows). */
public final class Misc1182 {
    private Misc1182() {}

    /** 1.18.2's {@code StringRepresentable.fromEnum(values, byName)}: 1.19 finds the constant by its serialized name itself. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Codec<?> fromEnum(Supplier values, Function byName) {
        return StringRepresentable.fromEnum(values);
    }

    /**
     * Forge 1.18.2's {@code ConfigValue.get()}: before the config file was loaded it gave the default (mods read common values in their constructor);
     * Forge 41 and NeoForge throw. Once loaded, the value as read.
     */
    @SuppressWarnings({"rawtypes"})
    public static Object configGet(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue value) {
        try {
            return value.get();
        } catch (IllegalStateException notLoaded) {
            return value.getDefault();
        }
    }

    /** {@link #configGet} typed as the call's owner (a method reference {@code value::get} captures that type). */
    public static Object configGet(net.neoforged.neoforge.common.ModConfigSpec.BooleanValue value) {
        return configGet((net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) value);
    }

    public static Object configGet(net.neoforged.neoforge.common.ModConfigSpec.IntValue value) {
        return configGet((net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) value);
    }

    public static Object configGet(net.neoforged.neoforge.common.ModConfigSpec.LongValue value) {
        return configGet((net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) value);
    }

    public static Object configGet(net.neoforged.neoforge.common.ModConfigSpec.DoubleValue value) {
        return configGet((net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) value);
    }

    @SuppressWarnings({"rawtypes"})
    public static Object configGet(net.neoforged.neoforge.common.ModConfigSpec.EnumValue value) {
        return configGet((net.neoforged.neoforge.common.ModConfigSpec.ConfigValue) value);
    }

    /** Forge 1.18.2's {@code new EventBus(builder)}. */
    public static net.neoforged.bus.EventBus newBus(BusBuilder builder) {
        return (net.neoforged.bus.EventBus) builder.build();
    }

    /** Forge 1.18.2's {@code new BusBuilder()} (an interface with a factory since). */
    public static BusBuilder busBuilder() {
        return BusBuilder.builder();
    }

    private static final java.util.Map<Class<?>, net.minecraft.core.Registry<?>> REGISTRY_OF = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Forge 1.18.2's {@code FriendlyByteBuf.writeRegistryId(entry)}: the entry knew its registry. Writes the registry's name, then the id, the form
     * {@code readRegistryId()} reads back. The registry is the built-in one that holds the entry (cached per class).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void writeRegistryId(net.minecraft.network.FriendlyByteBuf buf, Object entry) {
        if (entry instanceof org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyEnchantment) { // in no registry of the game: data of the world
            legacyconnector.v1_20_1.ForgeApi1201.writeRegistryId(buf, legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistries.ENCHANTMENTS, entry);
            return;
        }
        net.minecraft.core.Registry registry = REGISTRY_OF.get(entry.getClass());
        // getResourceKey, not getKey: a defaulted registry (game events, items) answers its default name for any object it does not hold
        if (registry == null || registry.getResourceKey(entry).isEmpty()) {
            registry = null;
            for (net.minecraft.core.Registry<?> r : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
                if (((net.minecraft.core.Registry) r).getResourceKey(entry).isPresent()) {
                    registry = r;
                    break;
                }
            }
            if (registry == null) { // a registry of the world (paintings, banner patterns): another one after each join, so not kept
                registry = org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryNumbers1201.holding(entry);
                if (registry == null) throw new io.netty.handler.codec.EncoderException("Not in any registry: " + entry);
                buf.writeResourceLocation(registry.key().location());
                buf.writeVarInt(org.kylebeep.legacyconnector.v1_20_1.migrate.RegistryNumbers1201.of(registry, registry.key(), entry));
                return;
            }
            REGISTRY_OF.put(entry.getClass(), registry);
        }
        buf.writeResourceLocation(registry.key().location());
        buf.writeVarInt(registry.getId(entry));
    }

    /** FML's {@code FileUtils.getOrCreateDirectory(Path, String)} (gone from NeoForge's loader): creates the folder when missing; the name only labelled the log line. */
    public static java.nio.file.Path getOrCreateDirectory(java.nio.file.Path dir, String name) {
        try {
            java.nio.file.Files.createDirectories(dir);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException("Could not create " + name + " directory " + dir, e);
        }
        return dir;
    }

    /** {@link #writeRegistryId(net.minecraft.network.FriendlyByteBuf, Object)} called through Forge's buffer extension interface. */
    public static void writeRegistryId(net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension buf, Object entry) {
        writeRegistryId((net.minecraft.network.FriendlyByteBuf) buf, entry);
    }

    /**
     * Forge 1.18.2's {@code ResourcePackLoader.getPackFor(modId)}: the mod's own resources as a pack (NeoForge answers a resources supplier). The pack
     * is Forge's path pack type over the mod file's root, the one {@code createPackForMod} gives.
     */
    public static java.util.Optional<legacyconnector.v1_20_1.net.minecraftforge.resource.PathPackResources> getPackFor(String modId) {
        var file = net.neoforged.fml.ModList.get().getModFileById(modId);
        return file == null ? java.util.Optional.empty() : java.util.Optional.of(legacyconnector.v1_20_1.ForgeApi1201.createPackForMod(file));
    }

    /** Forge 1.18.2's {@code CraftingHelper.getIngredient(json)}: an array was a compound ingredient (1.20.1's {@code getIngredient(json, true)}). */
    /**
     * Forge 1.18.2's public {@code RegistryObject.updateReference(IForgeRegistry)} (Registrate and CoFH call it after registering): Forge pushed the value
     * into the object; a {@code DeferredHolder} looks its value up when first read, so there is nothing to push.
     */
    public static void updateReference(net.neoforged.neoforge.registries.DeferredHolder<?, ?> holder,
            legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry<?> registry) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveAdapters1201.updateReference(holder, (Object) registry);
    }

    public static net.minecraft.world.item.crafting.Ingredient getIngredient(com.google.gson.JsonElement json) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(json, true);
    }

    /** Forge 1.18.2's {@code CraftingHelper.processConditions(json, member)}: conditions had no context then (tag conditions read the loaded tags). */
    public static boolean processConditions(com.google.gson.JsonObject json, String member) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.processConditions(json, member, LEGACY_CONTEXT);
    }

    public static boolean processConditions(com.google.gson.JsonArray conditions) {
        return legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.processConditions(conditions, LEGACY_CONTEXT);
    }

    /** Forge 36-40's {@code condition.test()}: no context then; the one {@link #processConditions} uses. A mod's own condition answers through the
     * {@code test(IContext)} bridge stage B gives it (mc-bridges.tsv), which calls its {@code test()}. */
    public static boolean testCondition(net.neoforged.neoforge.common.conditions.ICondition condition) {
        return condition.test(LEGACY_CONTEXT);
    }

    /**
     * The context of a Forge 36-40 condition: it read the game's tags (the ones being loaded once the tag loader had run). Here: the running data reload's
     * tags (NeoForge's context, which a data loader's apply step sees), and where that reload has not loaded its tags yet (a loader's prepare step), the
     * tags bound to the registries, from the reload before (none at the first one). Never the "tags are not allowed here" context: a mod's tag condition
     * in its own data files (a material that needs a tag) failed the whole loader with it.
     */
    private static final net.neoforged.neoforge.common.conditions.ICondition.IContext LEGACY_CONTEXT = new net.neoforged.neoforge.common.conditions.ICondition.IContext() {
        @Override
        public <T> java.util.Map<net.minecraft.resources.ResourceLocation, java.util.Collection<net.minecraft.core.Holder<T>>> getAllTags(
                net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> key) {
            var reload = org.kylebeep.legacyconnector.core.event.GuardedReloadListeners.reloadContext();
            if (reload != null) {
                try {
                    return reload.getAllTags(key);
                } catch (IllegalStateException | UnsupportedOperationException e) {
                    // this reload's tags are not loaded yet: the bound ones
                }
            }
            return boundTags(key);
        }
    };

    @SuppressWarnings("unchecked")
    private static <T> java.util.Map<net.minecraft.resources.ResourceLocation, java.util.Collection<net.minecraft.core.Holder<T>>> boundTags(
            net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> key) {
        var registry = (net.minecraft.core.Registry<T>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(key.location());
        if (registry == null) return java.util.Map.of();
        java.util.Map<net.minecraft.resources.ResourceLocation, java.util.Collection<net.minecraft.core.Holder<T>>> out = new java.util.HashMap<>();
        registry.getTags().forEach(p -> out.put(p.getFirst().location(), p.getSecond().stream().toList()));
        return out;
    }

    /** Minecraft 1.16 to 1.18's {@code PoiType.registerBlockStates(type)}: NeoForge maps a point type's states when the type is registered. */
    public static net.minecraft.world.entity.ai.village.poi.PoiType registerBlockStates(net.minecraft.world.entity.ai.village.poi.PoiType type) {
        return type;
    }

    private static final java.util.UUID[] ARMOR_UUIDS = {java.util.UUID.fromString("845DB27C-C624-495F-8C9F-6020A9A58B6B"),
            java.util.UUID.fromString("D8499B04-0E66-4726-AB29-64469D734E0D"), java.util.UUID.fromString("9F3D476D-C118-4544-8365-64846904B48E"),
            java.util.UUID.fromString("2AD3F246-FEE1-4E67-B886-69FD380BB150")};

    /** Minecraft 1.16 to 1.19.2's {@code ArmorItem.ARMOR_MODIFIER_UUID_PER_SLOT} (feet, legs, chest, head): the same ids, as 1.19.4 kept them per type. */
    public static java.util.UUID[] armorModifierUuids() {
        return ARMOR_UUIDS.clone();
    }

    private static volatile java.lang.reflect.Field poolTemplates;

    /**
     * {@code StructureTemplatePool.templates} read as the {@code List} it was declared as in 1.18.2 (an {@code ObjectArrayList} since 1.19; mods open it
     * with their access transformer and add elements to it): the pool's own list, so what a mod adds is in the pool.
     */
    public static java.util.List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement> poolTemplates(
            net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool pool) {
        try {
            java.lang.reflect.Field f = poolTemplates;
            if (f == null) {
                f = net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.class.getDeclaredField("templates");
                f.setAccessible(true);
                poolTemplates = f;
            }
            @SuppressWarnings("unchecked")
            java.util.List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement> list =
                    (java.util.List<net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement>) f.get(pool);
            return list;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("StructureTemplatePool.templates", e);
        }
    }

    /**
     * 1.18.2's {@code ServerLevel.findNearestBiome(test, pos, radius, step)}: a horizontal search at the position's height. 1.19's 3D search is asked with a
     * vertical step taller than any world, so it stays on that height too.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static com.mojang.datafixers.util.Pair findNearestBiome(net.minecraft.server.level.ServerLevel level, java.util.function.Predicate test,
            net.minecraft.core.BlockPos pos, int radius, int step) {
        return level.findClosestBiome3d(test, pos, radius, step, 8192);
    }

    /**
     * 1.18.2's {@code EntityPredicate.Builder.catType(texture)}: a cat whose texture is that one. 1.19 made cat types a registry; the variant with that
     * texture is matched (none: the builder is left as it was, so the predicate matches any cat, which 1.18.2 did for an unknown texture only on load).
     */
    public static net.minecraft.advancements.critereon.EntityPredicate.Builder catType(net.minecraft.advancements.critereon.EntityPredicate.Builder builder,
            net.minecraft.resources.ResourceLocation texture) {
        for (var variant : net.minecraft.core.registries.BuiltInRegistries.CAT_VARIANT.holders().toList()) {
            if (variant.value().texture().equals(texture)) return builder.subPredicate(net.minecraft.advancements.critereon.EntitySubPredicates.catVariant(variant));
        }
        return builder;
    }

    /** A read of 1.16.5-1.18.2's {@code LevelStorageAccess.levelPath} (the world's folder; Simple Backups zips it): 1.19 keeps it as the level directory's path. */
    public static java.nio.file.Path levelPath(net.minecraft.world.level.storage.LevelStorageSource.LevelStorageAccess access) {
        return access.getLevelDirectory().path();
    }

    /** A read of 1.18.2's {@code Explosion.toBlow} (a {@code List}; 1.19 typed it {@code ObjectArrayList}): the explosion's own list, which mods fill. */
    public static java.util.List<net.minecraft.core.BlockPos> toBlow(net.minecraft.world.level.Explosion explosion) {
        return explosion.getToBlow();
    }

    /**
     * Built on first use, never in this class's static setup: mods call other helpers here while mixins are still being prepared (Supplementaries'
     * registry config), and loading {@code Direction} then loads {@code ExtraCodecs}, a mixin target (ModernFix aborts the launch on such an early load).
     */
    private static final class DirectionsByName {
        static final java.util.Map<String, net.minecraft.core.Direction> MAP = java.util.Arrays.stream(net.minecraft.core.Direction.values())
                .collect(java.util.stream.Collectors.toUnmodifiableMap(net.minecraft.core.Direction::getName, d -> d));
    }

    /** 1.16-1.18.2's {@code Direction.BY_NAME}: each direction by its lower-case name (1.19 dropped the map; {@code Direction.byName} remains). */
    public static java.util.Map<String, net.minecraft.core.Direction> directionsByName() {
        return DirectionsByName.MAP;
    }

    /** A read of 1.18.2's {@code ChunkGenerator.runtimeBiomeSource}: 1.19 keeps one biome source. */
    public static net.minecraft.world.level.biome.BiomeSource runtimeBiomeSource(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        return generator.getBiomeSource();
    }

    /**
     * A write of 1.18.2's {@code ChunkGenerator.runtimeBiomeSource} (BYG puts its own source into the vanilla Nether and End generators, through both
     * fields): 1.19 merged the two, so the write sets the one biome source the generator uses (the mod usually set that one already). The generator's
     * feature index follows the new source before the next chunk is decorated ({@code ChunkGeneratorSwappedSourceMixin}, for every way a mod swaps it).
     */
    public static void setRuntimeBiomeSource(net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.world.level.biome.BiomeSource source) {
        if (generator.getBiomeSource() == source) return;
        try {
            java.lang.reflect.Field f = net.minecraft.world.level.chunk.ChunkGenerator.class.getDeclaredField("biomeSource");
            f.setAccessible(true);
            f.set(generator, source);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.18.2").warn("Could not set the biome source of {}: {}", generator, e.toString());
        }
    }

    /** A read of 1.18.2's {@code BiomeSource.possibleBiomes} (a set then; 1.21.1 keeps a memoised supplier behind {@code possibleBiomes()}). */
    public static java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> possibleBiomes(net.minecraft.world.level.biome.BiomeSource source) {
        return source.possibleBiomes();
    }

    /**
     * {@code Fluid.animateTick(level, pos, state, random)} with a {@code java.util.Random}, called through a mod's invoker of the protected method. The
     * public way in is the fluid state's; a state of another fluid gives way to the fluid's own default state.
     * The row is for virtual calls only: a super call of a mod's fluid would come back to the mod's override through the state.
     */
    public static void fluidAnimateTick(net.minecraft.world.level.material.Fluid fluid, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.level.material.FluidState state, java.util.Random random) {
        (state.getType() == fluid ? state : fluid.defaultFluidState()).animateTick(level, pos, Random1182.source(random));
    }

    /** {@code arm.toString()} until 1.18.2: the hand's name in the player's language; the enum's own text from 1.19 on. */
    public static String armName(net.minecraft.world.entity.HumanoidArm arm) {
        return arm.getCaption().getString();
    }
}
