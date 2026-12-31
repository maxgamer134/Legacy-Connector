package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.level.biome.BiomeGenerationSettings;

/**
 * 1.16's {@code ConfiguredSurfaceBuilder} (the blocks a biome laid on top of its terrain). 1.18 replaced per-biome surface builders by the
 * dimension's surface rules, which give every biome of a modern overworld the grass/dirt surface of 1.16's default builder. A 1.16 biome's
 * surface builder is kept as a named value and does not change the biome; {@code ConfiguredSurfaceBuilders} constants read through
 * {@link #named} ({@code forward/1.16.5/mc-fields.tsv}).
 */
public final class ConfiguredSurfaceBuilder1165 {
    private static final Map<String, ConfiguredSurfaceBuilder1165> NAMED = new ConcurrentHashMap<>();

    /** 1.16's public fields. */
    public final SurfaceBuilder1165 surfaceBuilder;
    public final SurfaceBuilderConfiguration1165 config;
    private final String name;

    /** 1.16 {@code new ConfiguredSurfaceBuilder(builder, config)}. */
    public ConfiguredSurfaceBuilder1165(SurfaceBuilder1165 surfaceBuilder, SurfaceBuilderConfiguration1165 config) {
        this(surfaceBuilder, config, String.valueOf(surfaceBuilder));
    }

    private ConfiguredSurfaceBuilder1165(SurfaceBuilder1165 surfaceBuilder, SurfaceBuilderConfiguration1165 config, String name) {
        this.surfaceBuilder = surfaceBuilder;
        this.config = config;
        this.name = name;
    }

    /** {@code ConfiguredSurfaceBuilders.<name>} of 1.16: the builder of that name (else the default one), with the config of that name (else grass). */
    public static ConfiguredSurfaceBuilder1165 named(String name) {
        return NAMED.computeIfAbsent(name, n -> {
            // the 1.16 constants whose builder or config has another name than the constant (ConfiguredSurfaceBuilders of 1.16)
            String[] parts = VANILLA_PARTS.getOrDefault(n.toUpperCase(java.util.Locale.ROOT), new String[] {n, n});
            SurfaceBuilder1165 builder = SurfaceBuilder1165.vanilla(parts[0]);
            return new ConfiguredSurfaceBuilder1165(builder != null ? builder : SurfaceBuilder1165.DEFAULT, configNamed(parts[1]), n);
        });
    }

    /** 1.16 constant name -> {builder, config} where they differ from the constant's name. */
    private static final Map<String, String[]> VANILLA_PARTS = Map.of(
            "NETHER", new String[] {"NETHER", "HELL"},
            "CRIMSON_FOREST", new String[] {"NETHER_FOREST", "CRIMSON_FOREST"},
            "WARPED_FOREST", new String[] {"NETHER_FOREST", "WARPED_FOREST"},
            "END", new String[] {"DEFAULT", "THEEND"},
            "WOODED_BADLANDS", new String[] {"WOODED_BADLANDS", "BADLANDS"},
            "ERODED_BADLANDS", new String[] {"ERODED_BADLANDS", "BADLANDS"},
            "NOPE", new String[] {"NOPE", "STONE"},
            "ICE_SPIKES", new String[] {"DEFAULT", "ICE_SPIKES"});

    private static SurfaceBuilderConfiguration1165 configNamed(String name) {
        // 1.16's ice spikes: snow blocks over dirt (a config ConfiguredSurfaceBuilders made in place)
        if ("ICE_SPIKES".equalsIgnoreCase(name)) {
            return new SurfaceBuilderConfig1165(net.minecraft.world.level.block.Blocks.SNOW_BLOCK.defaultBlockState(),
                    net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState());
        }
        try {
            if (SurfaceBuilder1165.class.getField("CONFIG_" + name.toUpperCase(java.util.Locale.ROOT)).get(null) instanceof SurfaceBuilderConfiguration1165 c) return c;
        } catch (ReflectiveOperationException e) {
            // no config of that name (a builder with its own rules)
        }
        return SurfaceBuilder1165.CONFIG_GRASS;
    }

    /** 1.16 {@code config()}. */
    public SurfaceBuilderConfiguration1165 config() {
        return config;
    }

    /**
     * 1.16's {@code ConfiguredSurfaceBuilder.CODEC}: a configured surface builder named by its id ({@code minecraft:grass}); one 1.16 vanilla had
     * by that name, else the default builder with grass.
     */
    public static final com.mojang.serialization.Codec<java.util.function.Supplier<ConfiguredSurfaceBuilder1165>> CODEC =
            net.minecraft.resources.ResourceLocation.CODEC.<java.util.function.Supplier<ConfiguredSurfaceBuilder1165>>xmap(
                    ConfiguredSurfaceBuilder1165::supplierOf, ConfiguredSurfaceBuilder1165::idOf);

    private static java.util.function.Supplier<ConfiguredSurfaceBuilder1165> supplierOf(net.minecraft.resources.ResourceLocation id) {
        ConfiguredSurfaceBuilder1165 named = named(id.getPath());
        return () -> named;
    }

    private static net.minecraft.resources.ResourceLocation idOf(java.util.function.Supplier<ConfiguredSurfaceBuilder1165> supplier) {
        // a vanilla name as it is; a mod's own configured builder (named by its builder object) as a valid path
        String name = supplier.get().name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
        return net.minecraft.resources.ResourceLocation.withDefaultNamespace(name);
    }

    /** 1.16 {@code initNoise(seed)}: seeds the builder's own noise before {@link #apply}. */
    public void initNoise(long seed) {
        surfaceBuilder.initNoise(seed);
    }

    /** 1.16 {@code apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed)}: the builder with this config. */
    public void apply(java.util.Random random, net.minecraft.world.level.chunk.ChunkAccess chunk, net.minecraft.world.level.biome.Biome biome, int x, int z,
            int height, double noise, net.minecraft.world.level.block.state.BlockState defaultBlock, net.minecraft.world.level.block.state.BlockState defaultFluid,
            int seaLevel, long seed) {
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, 0, seed);
    }

    /** 1.17's {@code apply}, with the lowest surface level before the seed. */
    public void apply(java.util.Random random, net.minecraft.world.level.chunk.ChunkAccess chunk, net.minecraft.world.level.biome.Biome biome, int x, int z,
            int height, double noise, net.minecraft.world.level.block.state.BlockState defaultBlock, net.minecraft.world.level.block.state.BlockState defaultFluid,
            int seaLevel, int minSurfaceLevel, long seed) {
        surfaceBuilder.apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, minSurfaceLevel, seed, config);
    }

    /**
     * 1.16 {@code BiomeGenerationSettings.Builder.surfaceBuilder(...)}: remembered for the biome built from these settings
     * ({@code BiomeTerrain1165}), whose column the layer's surface rule then builds with it.
     */
    public static BiomeGenerationSettings.Builder surfaceBuilder(BiomeGenerationSettings.Builder builder, ConfiguredSurfaceBuilder1165 surface) {
        org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceBuilder(builder, surface);
        return builder;
    }

    @Override
    public String toString() {
        return "ConfiguredSurfaceBuilder[" + name + "]";
    }
}
