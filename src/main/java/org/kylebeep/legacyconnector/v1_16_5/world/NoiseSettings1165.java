package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.Map;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;

/**
 * Forward stage A1: 1.16's {@code NoiseSettings} members that 1.18 dropped (the sampling scales, the top and bottom slides, the density factor and
 * offset, the surface noise kind, random density offset, island noise, amplified) and the bedrock positions of 1.16's
 * {@code NoiseGeneratorSettings}. 1.21.1's noise settings are a record of the heights and cell sizes; the 1.16 constructor makes that record and keeps
 * the rest beside it (by identity), so a 1.16 generator that reads its settings back (Twilight Forest's noise columns) gets its own values. The
 * game's settings answer 1.16 vanilla's values for the same kind of world (nether and end by their 1.21.1 sizes, else the overworld; checked
 * against the 1.16.5 game's {@code NoiseGeneratorSettings}).
 */
public final class NoiseSettings1165 {
    /** The 1.16 values of a noise settings record. */
    public record Legacy(NoiseSamplingSettings1165 sampling, NoiseSlideSettings1165 topSlide, NoiseSlideSettings1165 bottomSlide, double densityFactor,
            double densityOffset, boolean useSimplexSurfaceNoise, boolean randomDensityOffset, boolean islandNoiseOverride, boolean amplified) {
    }

    static final Legacy OVERWORLD = new Legacy(new NoiseSamplingSettings1165(0.9999999814507745D, 0.9999999814507745D, 80.0D, 160.0D),
            new NoiseSlideSettings1165(-10, 3, 0), new NoiseSlideSettings1165(-30, 0, 0), 1.0D, -0.46875D, true, true, false, false);
    static final Legacy NETHER = new Legacy(new NoiseSamplingSettings1165(1.0D, 3.0D, 80.0D, 60.0D), new NoiseSlideSettings1165(120, 3, 0),
            new NoiseSlideSettings1165(320, 4, -1), 0.0D, 0.019921875D, false, false, false, false);
    static final Legacy END = new Legacy(new NoiseSamplingSettings1165(2.0D, 1.0D, 80.0D, 160.0D), new NoiseSlideSettings1165(-3000, 64, -46),
            new NoiseSlideSettings1165(-30, 7, 1), 0.0D, 0.0D, true, false, true, false);

    private static final Map<NoiseSettings, Legacy> LEGACY = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private NoiseSettings1165() {
    }

    /** 1.16's {@code new NoiseSettings(height, sampling, topSlide, bottomSlide, sizeHorizontal, sizeVertical, densityFactor, densityOffset, ...)}. */
    public static NoiseSettings create(int height, NoiseSamplingSettings1165 sampling, NoiseSlideSettings1165 topSlide, NoiseSlideSettings1165 bottomSlide,
            int sizeHorizontal, int sizeVertical, double densityFactor, double densityOffset, boolean useSimplexSurfaceNoise, boolean randomDensityOffset,
            boolean islandNoiseOverride, boolean amplified) {
        NoiseSettings made;
        try {
            made = NoiseSettings.create(0, height, sizeHorizontal, sizeVertical);
        } catch (IllegalStateException e) {
            // a height 1.18's checks refuse (not a multiple of 16): kept as given, as 1.16 kept it
            made = new NoiseSettings(0, height, sizeHorizontal, sizeVertical);
        }
        LEGACY.put(made, new Legacy(sampling, topSlide, bottomSlide, densityFactor, densityOffset, useSimplexSurfaceNoise, randomDensityOffset,
                islandNoiseOverride, amplified));
        return made;
    }

    /** The 1.16 values a 1.16 constructor gave {@code settings}, or null for settings of the game or a data pack. */
    public static Legacy own(NoiseSettings settings) {
        return LEGACY.get(settings);
    }

    /** The 1.16 values of {@code settings}: those it was made with, else 1.16 vanilla's for its kind of world. */
    public static Legacy legacy(NoiseSettings settings) {
        Legacy own = LEGACY.get(settings);
        if (own != null) return own;
        if (settings.height() == 128 && settings.noiseSizeHorizontal() == 1 && settings.noiseSizeVertical() == 2) return NETHER;
        if (settings.height() == 128 && settings.noiseSizeHorizontal() == 2 && settings.noiseSizeVertical() == 1) return END;
        return OVERWORLD;
    }

    public static NoiseSamplingSettings1165 noiseSamplingSettings(NoiseSettings settings) {
        return legacy(settings).sampling();
    }

    public static NoiseSlideSettings1165 topSlideSettings(NoiseSettings settings) {
        return legacy(settings).topSlide();
    }

    public static NoiseSlideSettings1165 bottomSlideSettings(NoiseSettings settings) {
        return legacy(settings).bottomSlide();
    }

    public static double densityFactor(NoiseSettings settings) {
        return legacy(settings).densityFactor();
    }

    public static double densityOffset(NoiseSettings settings) {
        return legacy(settings).densityOffset();
    }

    public static boolean useSimplexSurfaceNoise(NoiseSettings settings) {
        return legacy(settings).useSimplexSurfaceNoise();
    }

    public static boolean randomDensityOffset(NoiseSettings settings) {
        return legacy(settings).randomDensityOffset();
    }

    public static boolean islandNoiseOverride(NoiseSettings settings) {
        return legacy(settings).islandNoiseOverride();
    }

    public static boolean isAmplified(NoiseSettings settings) {
        return legacy(settings).amplified();
    }

    /** 1.16's {@code getBedrockRoofPosition()}: -10 (none) for the overworld and end, 0 for the nether. */
    public static int bedrockRoofPosition(NoiseGeneratorSettings settings) {
        int[] own = BEDROCK.get(settings);
        if (own != null) return own[0];
        return legacy(settings.noiseSettings()) == NETHER ? 0 : -10;
    }

    /** 1.16's {@code getBedrockFloorPosition()}: 0, -10 (none) for the end. */
    public static int bedrockFloorPosition(NoiseGeneratorSettings settings) {
        int[] own = BEDROCK.get(settings);
        if (own != null) return own[1];
        return legacy(settings.noiseSettings()) == END ? -10 : 0;
    }

    /** The bedrock roof and floor a 1.16 constructor gave settings (by identity: the settings are a record). */
    private static final Map<NoiseGeneratorSettings, int[]> BEDROCK = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static volatile net.minecraft.core.HolderGetter<NoiseGeneratorSettings> presets;

    /** The game's preset {@code key} (its noise router, surface rule and spawn target). */
    static NoiseGeneratorSettings preset(net.minecraft.resources.ResourceKey<NoiseGeneratorSettings> key) {
        net.minecraft.core.HolderGetter<NoiseGeneratorSettings> p = presets;
        if (p == null) {
            presets = p = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.NOISE_SETTINGS);
        }
        return p.getOrThrow(key).value();
    }

    /** The game presets whose router 1.16 settings borrow ({@link #preset}). */
    private static final java.util.List<net.minecraft.resources.ResourceKey<NoiseGeneratorSettings>> PRESETS = java.util.List.of(NoiseGeneratorSettings.OVERWORLD,
            NoiseGeneratorSettings.AMPLIFIED, NoiseGeneratorSettings.LARGE_BIOMES, NoiseGeneratorSettings.NETHER, NoiseGeneratorSettings.CAVES,
            NoiseGeneratorSettings.END, NoiseGeneratorSettings.FLOATING_ISLANDS);

    /**
     * {@code value} with the router and surface rule of the world's own preset when it borrowed them from the game's built-in preset ({@link #preset}
     * reads the built-in registries, as a mod builds its settings in code before any world exists). The built-in router's density functions and
     * noises are holders of that registry set: a generator holding them directly cannot be written into the world's level.dat ("is not valid in
     * current registry set": the world's generation settings were not saved and the world could not be opened again). Other settings are returned
     * as they are.
     */
    public static NoiseGeneratorSettings rebind(NoiseGeneratorSettings value, net.minecraft.core.HolderLookup.Provider world) {
        if (value == null || world == null) return value;
        var lookup = world.lookup(net.minecraft.core.registries.Registries.NOISE_SETTINGS).orElse(null);
        if (lookup == null) return value;
        for (var key : PRESETS) {
            NoiseGeneratorSettings builtin;
            try {
                builtin = preset(key);
            } catch (RuntimeException e) {
                continue;
            }
            if (builtin.noiseRouter() != value.noiseRouter()) continue;
            var own = lookup.get(key).orElse(null);
            if (own == null || own.value().noiseRouter() == value.noiseRouter()) return value;
            NoiseGeneratorSettings made = new NoiseGeneratorSettings(value.noiseSettings(), value.defaultBlock(), value.defaultFluid(), own.value().noiseRouter(),
                    own.value().surfaceRule(), value.spawnTarget(), value.seaLevel(), value.disableMobGeneration(), value.aquifersEnabled(), value.oreVeinsEnabled(),
                    value.useLegacyRandomSource());
            int[] bedrock = BEDROCK.get(value);
            if (bedrock != null) BEDROCK.put(made, bedrock);
            return made;
        }
        return value;
    }

    private static boolean stone(net.minecraft.world.level.block.state.BlockState block) {
        return block != null && block.is(net.minecraft.world.level.block.Blocks.STONE);
    }

    /** {@code preset} with a mod's default block and fluid. */
    private static NoiseGeneratorSettings withBlocks(NoiseGeneratorSettings preset, net.minecraft.world.level.block.state.BlockState block,
            net.minecraft.world.level.block.state.BlockState fluid) {
        if (block == preset.defaultBlock() && fluid == preset.defaultFluid()) return preset;
        return new NoiseGeneratorSettings(preset.noiseSettings(), block, fluid, preset.noiseRouter(), preset.surfaceRule(), preset.spawnTarget(),
                preset.seaLevel(), preset.disableMobGeneration(), preset.aquifersEnabled(), preset.oreVeinsEnabled(), preset.useLegacyRandomSource());
    }

    /** 1.16 {@code NoiseGeneratorSettings.overworld(structures, amplified, id)}: the game's overworld (amplified) settings, which 1.16's became. */
    public static NoiseGeneratorSettings overworld(org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171 structures, boolean amplified,
            net.minecraft.resources.Identifier id) {
        return preset(amplified ? NoiseGeneratorSettings.AMPLIFIED : NoiseGeneratorSettings.OVERWORLD);
    }

    /** 1.16 {@code NoiseGeneratorSettings.nether(structures, block, fluid, id)}: the nether settings (stone and water: 1.16's caves), with the blocks. */
    public static NoiseGeneratorSettings nether(org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171 structures,
            net.minecraft.world.level.block.state.BlockState block, net.minecraft.world.level.block.state.BlockState fluid,
            net.minecraft.resources.Identifier id) {
        return withBlocks(preset(stone(block) ? NoiseGeneratorSettings.CAVES : NoiseGeneratorSettings.NETHER), block, fluid);
    }

    /** 1.16 {@code NoiseGeneratorSettings.end(structures, block, fluid, id, ...)}: the end settings (stone: 1.16's floating islands), with the blocks. */
    public static NoiseGeneratorSettings end(org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171 structures,
            net.minecraft.world.level.block.state.BlockState block, net.minecraft.world.level.block.state.BlockState fluid,
            net.minecraft.resources.Identifier id, boolean disableMobGeneration, boolean islands) {
        return withBlocks(preset(stone(block) ? NoiseGeneratorSettings.FLOATING_ISLANDS : NoiseGeneratorSettings.END), block, fluid);
    }

    /**
     * 1.16's {@code new NoiseGeneratorSettings(structures, noise, block, fluid, bedrockRoof, bedrockFloor, seaLevel, disableMobGeneration)}: the
     * mod's heights, blocks, sea level and mob flag with the noise router, surface rule and spawn target of the game's settings of the same kind
     * (end for island noise, nether for 1.16's nether density, else overworld or amplified); 1.18 settings carry a router, 1.16 ones its parameters.
     */
    public static NoiseGeneratorSettings create(org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171 structures, NoiseSettings noise,
            net.minecraft.world.level.block.state.BlockState block, net.minecraft.world.level.block.state.BlockState fluid, int bedrockRoof, int bedrockFloor,
            int seaLevel, boolean disableMobGeneration) {
        Legacy kind = legacy(noise);
        net.minecraft.resources.ResourceKey<NoiseGeneratorSettings> key = kind.islandNoiseOverride() ? NoiseGeneratorSettings.END
                : kind.densityFactor() == 0 ? NoiseGeneratorSettings.NETHER
                : kind.amplified() ? NoiseGeneratorSettings.AMPLIFIED : NoiseGeneratorSettings.OVERWORLD;
        NoiseGeneratorSettings base = preset(key);
        NoiseGeneratorSettings made = new NoiseGeneratorSettings(noise, block, fluid, base.noiseRouter(), base.surfaceRule(), base.spawnTarget(), seaLevel,
                disableMobGeneration, base.aquifersEnabled(), base.oreVeinsEnabled(), base.useLegacyRandomSource());
        BEDROCK.put(made, new int[] {bedrockRoof, bedrockFloor});
        return made;
    }

    private static volatile NoiseGeneratorSettings builtinOverworld;

    /** 1.16's {@code NoiseGeneratorSettings.BUILTIN_OVERWORLD}: the game's overworld settings. */
    public static NoiseGeneratorSettings builtinOverworld(String field) {
        NoiseGeneratorSettings s = builtinOverworld;
        if (s == null) builtinOverworld = s = preset(NoiseGeneratorSettings.OVERWORLD);
        return s;
    }
}
