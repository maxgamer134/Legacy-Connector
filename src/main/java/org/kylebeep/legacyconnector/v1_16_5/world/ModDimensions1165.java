package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.kylebeep.legacyconnector.core.worldgen.CodeDimensions;
import org.kylebeep.legacyconnector.v1_18_2.world.ModDimensions1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MixedIn1201;

/**
 * 1.16's dimension types and dimensions mods added in code ({@link CodeDimensions}' source for 1.16.5). 1.16 built the game's dimension types in
 * {@code DimensionType.registerBuiltin} and its default dimensions in {@code DimensionType.defaultDimensions}; mods mixed into both (1.16 AE2: its
 * spatial storage type and dimension). 1.18 made both data, so those mixins move onto the layer's stand-ins of the two methods ({@link
 * DimensionTypes1165}, mixin-targets C rows), and this source calls them once with the shared empty registries: what the mods' handlers register is
 * written as data, and called again with each world's seed for the dimension's generator (1.16 made it with the seed). A mod may also have mixed into {@code
 * defaultNetherGenerator} and {@code defaultEndGenerator} (BYG: its own nether and end biomes): when one of them answers another generator than the game's,
 * the nether or the end is written with it. Runs only with hosted 1.16 mods.
 */
public final class ModDimensions1165 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Dimensions");

    private ModDimensions1165() {}

    public static void install() {
        CodeDimensions.addSource("1.16.5", ModDimensions1165::collect);
        org.kylebeep.legacyconnector.core.worldgen.BiomeVariants.setSource(new org.kylebeep.legacyconnector.v1_16_5.newbiome.LayerVariants1165());
    }

    static void collect(MappedRegistry<DimensionType> types, MappedRegistry<LevelStem> stems, RegistryAccess registries, long seed) {
        // only with hosted 1.16 mods (no 1.16 mod, no mixin of the 1.16 methods)
        if (!org.kylebeep.legacyconnector.core.flags.Flags.FORGE1201_SOURCES.get("").contains("=1.16.5")) return;
        DimensionTypes1165.registerBuiltin(new RegistryAccess.ImmutableRegistryAccess(List.of(types)));
        MappedRegistry<LevelStem> made;
        DimensionTypes1165.COLLECTING.set(true);
        try {
            made = DimensionTypes1165.defaultDimensions(types, registries.registryOrThrow(Registries.BIOME), registries.registryOrThrow(Registries.NOISE_SETTINGS), seed);
        } finally {
            DimensionTypes1165.COLLECTING.remove();
        }
        for (var e : made.entrySet()) CodeDimensions.register(stems, e.getKey(), e.getValue());
        // the game's own generators, unless a mod's mixin reached the methods that made them or the end's biome source
        boolean changed = MixedIn1201.any(DimensionTypes1165.class);
        changed |= EndBiomeSource1165.changed();
        if (!changed) return;
        Registry<Biome> biomes = withGames(registries.registryOrThrow(Registries.BIOME), Biomes.THE_END);
        Registry<NoiseGeneratorSettings> settings = withGames(registries.registryOrThrow(Registries.NOISE_SETTINGS), NoiseGeneratorSettings.END);
        replaced(stems, LevelStem.NETHER, BuiltinDimensionTypes.NETHER, () -> DimensionTypes1165.defaultNetherGenerator(biomes, settings, seed));
        replaced(stems, LevelStem.END, BuiltinDimensionTypes.END, () -> DimensionTypes1165.defaultEndGenerator(biomes, settings, seed));
    }

    /**
     * {@code registry} when it is a world's (it has the game's {@code known}), else (no world yet: the data is being written, and it holds what mods registered in code alone) one with the
     * game's own entries too, as 1.16's built-in registry had them: the generators name the game's biomes and settings.
     */
    static <T> Registry<T> withGames(Registry<T> registry, ResourceKey<T> known) {
        // its holder, not containsKey: the stand-in before a world knows the game's names without holding their entries
        if (registry.getHolder(known).isPresent()) return registry;
        HolderLookup.RegistryLookup<T> games = VanillaRegistries.createLookup().lookupOrThrow(registry.key());
        MappedRegistry<T> all = new MappedRegistry<>(registry.key(), Lifecycle.stable());
        for (var e : registry.entrySet()) all.register(e.getKey(), e.getValue(), RegistrationInfo.BUILT_IN);
        games.listElements().forEach(h -> {
            if (!all.containsKey(h.key())) all.register(h.key(), h.value(), RegistrationInfo.BUILT_IN);
        });
        return all;
    }

    /** Registers one of the game's dimensions when a mod's mixin of its generator's method answered a generator of its own. */
    static void replaced(MappedRegistry<LevelStem> stems, ResourceKey<LevelStem> key, ResourceKey<DimensionType> type, Supplier<ChunkGenerator> generator) {
        ChunkGenerator made;
        try {
            made = generator.get();
        } catch (RuntimeException | LinkageError e) {
            // the game's dimension stays as its data says
            LOG.warn("The generator 1.16.5 mods give {} could not be made", key.location(), e);
            return;
        }
        if (made == null || DimensionTypes1165.isGamesOwn(made)) return;
        CodeDimensions.register(stems, key, new LevelStem(ModDimensions1182.gamesTypes().getHolderOrThrow(type), made));
    }
}
