package org.kylepitcock.legacyconnector.v1_16_5.migrate;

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
            SurfaceBuilder1165 builder = SurfaceBuilder1165.vanilla(n);
            return new ConfiguredSurfaceBuilder1165(builder != null ? builder : SurfaceBuilder1165.DEFAULT, configNamed(n), n);
        });
    }

    private static SurfaceBuilderConfiguration1165 configNamed(String name) {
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
     * 1.16 {@code BiomeGenerationSettings.Builder.surfaceBuilder(...)}: remembered for the biome built from these settings
     * ({@code BiomeTerrain1165}), whose column the layer's surface rule then builds with it.
     */
    public static BiomeGenerationSettings.Builder surfaceBuilder(BiomeGenerationSettings.Builder builder, ConfiguredSurfaceBuilder1165 surface) {
        org.kylepitcock.legacyconnector.v1_16_5.world.BiomeTerrain1165.surfaceBuilder(builder, surface);
        return builder;
    }

    @Override
    public String toString() {
        return "ConfiguredSurfaceBuilder[" + name + "]";
    }
}
