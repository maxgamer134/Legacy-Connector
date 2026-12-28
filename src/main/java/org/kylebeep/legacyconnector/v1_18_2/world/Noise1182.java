package org.kylebeep.legacyconnector.v1_18_2.world;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.OverworldBiomeBuilder;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseRouterData;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.Noises;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.kylebeep.legacyconnector.v1_19_2.migrate.BuiltinRegistries1192;

/**
 * Forward stage B (1.18.2 to 1.19.2): 1.18.2's noise settings. A 1.18.2 {@code NoiseSettings} also carried the 3D noise sampling, the top and bottom
 * slides and the terrain shaper; 1.19 moved all three into the density functions of the router, so a 1.21.1 {@code NoiseSettings} is only the height
 * and cell size. The settings a mod makes are 1.21.1 ones, and the three parts are kept beside each (by identity) for the routers built from it here.
 *
 * <p>The routers are 1.18.2's ({@code NoiseRouterData.overworld}, {@code noNewCaves}, {@code end}) written with 1.21.1's density functions, the way 1.19
 * rewrote vanilla's: the slides of the settings become the y gradients of {@code NoiseRouterData.slide} (top: from {@code (size + offset) * cellHeight}
 * to {@code offset * cellHeight} below the top; bottom: from {@code offset * cellHeight} to {@code (size + offset) * cellHeight} above the bottom), the
 * sampling becomes the dimension's own {@code BlendedNoise} (scales divided by the cell width and height, smeared over the cell height), and the shaper
 * picks vanilla's overworld offset, factor and jaggedness functions or the constants of the flat shapers. With vanilla's own settings this gives
 * exactly 1.21.1's routers; 1.19 also moved the initial density's slide and its -0.703125 offset (applied when 1.18.2 scanned for the surface) into
 * the router, which is done here too.
 */
public final class Noise1182 {
    private Noise1182() {
    }

    /** The 1.18.2 parts of a settings object: its sampling, slides and shaper. */
    public record Extra(NoiseSamplingSettings1182 sampling, NoiseSlider1182 top, NoiseSlider1182 bottom, TerrainShaper1182 shaper) {
    }

    private static final Map<NoiseSettings, Extra> EXTRAS = new MapMaker().weakKeys().makeMap();

    // vanilla 1.18.2's settings (NoiseSettings' constants and overworldNoiseSettings)
    private static final Extra OVERWORLD_EXTRA = new Extra(new NoiseSamplingSettings1182(1.0, 1.0, 80.0, 160.0),
            new NoiseSlider1182(-0.078125, 2, 8), new NoiseSlider1182(0.1171875, 3, 0), TerrainShaper1182.overworld(false));
    private static final Extra NETHER_LIKE = new Extra(new NoiseSamplingSettings1182(1.0, 3.0, 80.0, 60.0),
            new NoiseSlider1182(0.9375, 3, 0), new NoiseSlider1182(2.5, 4, -1), TerrainShaper1182.nether());
    private static final Extra END_LIKE = new Extra(new NoiseSamplingSettings1182(2.0, 1.0, 80.0, 160.0),
            new NoiseSlider1182(-23.4375, 64, -46), new NoiseSlider1182(-0.234375, 7, 1), TerrainShaper1182.end());

    private static final NoiseSettings NETHER = remember(NoiseSettings.create(0, 128, 1, 2), NETHER_LIKE);
    private static final NoiseSettings END = remember(NoiseSettings.create(0, 128, 2, 1), END_LIKE);
    private static final NoiseSettings CAVES = remember(NoiseSettings.create(-64, 192, 1, 2),
            new Extra(NETHER_LIKE.sampling(), NETHER_LIKE.top(), NETHER_LIKE.bottom(), TerrainShaper1182.caves()));
    private static final NoiseSettings FLOATING_ISLANDS = remember(NoiseSettings.create(0, 256, 2, 1),
            new Extra(END_LIKE.sampling(), END_LIKE.top(), END_LIKE.bottom(), TerrainShaper1182.floatingIslands()));

    private static NoiseSettings remember(NoiseSettings settings, Extra extra) {
        EXTRAS.put(settings, extra);
        return settings;
    }

    /** The 1.18.2 parts of {@code settings}: the ones it was made with, else vanilla's overworld ones (a settings object 1.21.1 made). */
    public static Extra extra(NoiseSettings settings) {
        Extra extra = EXTRAS.get(settings);
        return extra != null ? extra : OVERWORLD_EXTRA;
    }

    // ------------------------------------------------------------------ NoiseSettings

    /** {@code NoiseSettings.create(minY, height, sampling, top, bottom, sizeHorizontal, sizeVertical, shaper)} and its constructor. */
    public static NoiseSettings create(int minY, int height, NoiseSamplingSettings1182 sampling, NoiseSlider1182 top, NoiseSlider1182 bottom,
            int sizeHorizontal, int sizeVertical, TerrainShaper1182 shaper) {
        return remember(NoiseSettings.create(minY, height, sizeHorizontal, sizeVertical), new Extra(sampling, top, bottom, shaper));
    }

    /** {@code NoiseSettings.NETHER_NOISE_SETTINGS} and the other three (protected in 1.21.1, and without the 1.18.2 parts there). */
    public static NoiseSettings settings(String field) {
        return switch (field) {
            case "NETHER_NOISE_SETTINGS" -> NETHER;
            case "END_NOISE_SETTINGS" -> END;
            case "CAVES_NOISE_SETTINGS" -> CAVES;
            case "FLOATING_ISLANDS_NOISE_SETTINGS" -> FLOATING_ISLANDS;
            default -> throw new IllegalArgumentException("not a 1.18.2 noise settings constant: " + field);
        };
    }

    /** {@code NoiseSettings.overworldNoiseSettings(amplified)} (1.18.2). */
    public static NoiseSettings overworldNoiseSettings(boolean amplified) {
        return create(-64, 384, new NoiseSamplingSettings1182(1.0, 1.0, 80.0, 160.0), new NoiseSlider1182(-0.078125, 2, amplified ? 0 : 8),
                new NoiseSlider1182(amplified ? 0.4 : 0.1171875, 3, 0), 1, 2, TerrainShaper1182.overworld(amplified));
    }

    public static NoiseSamplingSettings1182 noiseSamplingSettings(NoiseSettings settings) {
        return extra(settings).sampling();
    }

    public static NoiseSlider1182 topSlideSettings(NoiseSettings settings) {
        return extra(settings).top();
    }

    public static NoiseSlider1182 bottomSlideSettings(NoiseSettings settings) {
        return extra(settings).bottom();
    }

    public static TerrainShaper1182 terrainShaper(NoiseSettings settings) {
        return extra(settings).shaper();
    }

    /** {@code settings.getCellCountY()} (1.18.2): the height in cells. */
    public static int getCellCountY(NoiseSettings settings) {
        return settings.height() / settings.getCellHeight();
    }

    /** {@code settings.getMinCellY()} (1.18.2): the bottom in cells. */
    public static int getMinCellY(NoiseSettings settings) {
        return Math.floorDiv(settings.minY(), settings.getCellHeight());
    }

    // ------------------------------------------------------------------ NoiseGeneratorSettings

    /**
     * 1.18.2's {@code new NoiseGeneratorSettings(noise, block, fluid, router, surface, seaLevel, noMobs, aquifers, oreVeins, legacyRandom)}: 1.19 added the
     * spawn target, which 1.18.2 took from the overworld's biome builder for every dimension.
     */
    public static NoiseGeneratorSettings generatorSettings(NoiseSettings noise, BlockState defaultBlock, BlockState defaultFluid, NoiseRouter router,
            SurfaceRules.RuleSource surface, int seaLevel, boolean disableMobGeneration, boolean aquifers, boolean oreVeins, boolean legacyRandomSource) {
        return new NoiseGeneratorSettings(noise, defaultBlock, defaultFluid, router, surface, new OverworldBiomeBuilder().spawnTarget(), seaLevel,
                disableMobGeneration, aquifers, oreVeins, legacyRandomSource);
    }

    /**
     * 1.18.2's {@code NoiseGeneratorSettings.bootstrap()}: the first built-in noise settings, the overworld's (mods copied its parts into their
     * dimension's settings). 1.21.1's settings are data: the running server's overworld settings, or vanilla's built-in ones before a world exists.
     */
    public static Holder<NoiseGeneratorSettings> bootstrap() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess().registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        return net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
    }

    // ------------------------------------------------------------------ NoiseRouterData (1.18.2 forms; also reached by reflection, NoiseRouters1192)

    /** {@code NoiseRouterData.overworld(settings, largeBiomes)}: 1.18.2's overworld router with noise caves. */
    public static NoiseRouter overworld(NoiseSettings settings, boolean large) {
        return overworldWithNewCaves(settings, large);
    }

    /** {@code NoiseRouterData.overworldWithoutCaves(settings)}. */
    public static NoiseRouter overworldWithoutCaves(NoiseSettings settings) {
        return noNewCaves(settings);
    }

    /** {@code NoiseRouterData.nether(settings)}. */
    public static NoiseRouter nether(NoiseSettings settings) {
        return noNewCaves(settings);
    }

    /** {@code NoiseRouterData.overworldWithNewCaves(settings, largeBiomes)} (1.18.2): 1.21.1's overworld router with the settings' slides, noise and shaper. */
    public static NoiseRouter overworldWithNewCaves(NoiseSettings settings, boolean large) {
        Extra extra = extra(settings);
        Terrain t = terrain(extra.shaper(), large);
        DensityFunction shiftX = function("shift_x");
        DensityFunction shiftZ = function("shift_z");
        DensityFunction barrier = DensityFunctions.noise(noise(Noises.AQUIFER_BARRIER), 0.5);
        DensityFunction floodedness = DensityFunctions.noise(noise(Noises.AQUIFER_FLUID_LEVEL_FLOODEDNESS), 0.67);
        DensityFunction spread = DensityFunctions.noise(noise(Noises.AQUIFER_FLUID_LEVEL_SPREAD), 0.7142857142857143);
        DensityFunction lava = DensityFunctions.noise(noise(Noises.AQUIFER_LAVA));
        DensityFunction temperature = DensityFunctions.shiftedNoise2d(shiftX, shiftZ, 0.25, noise(large ? Noises.TEMPERATURE_LARGE : Noises.TEMPERATURE));
        DensityFunction vegetation = DensityFunctions.shiftedNoise2d(shiftX, shiftZ, 0.25, noise(large ? Noises.VEGETATION_LARGE : Noises.VEGETATION));
        DensityFunction initial = noiseGradientDensity(DensityFunctions.cache2d(t.factor()), t.depth());
        DensityFunction sloped = slopedCheese(t, base3d(settings, extra));
        DensityFunction surfaceCaves = DensityFunctions.min(sloped, DensityFunctions.mul(DensityFunctions.constant(5.0), function("overworld/caves/entrances")));
        DensityFunction withCaves = DensityFunctions.rangeChoice(sloped, -1000000.0, 1.5625, surfaceCaves, underground(sloped));
        DensityFunction finalDensity = DensityFunctions.min(postProcess(slide(settings, extra, withCaves)), function("overworld/caves/noodle"));
        DensityFunction y = function("y");
        // the y range of the ore vein types (OreVeinifier.VeinType, protected: copper 0 to 50, iron -60 to -8; the same in 1.18.2 and 1.21.1)
        int minVein = -60;
        int maxVein = 50;
        DensityFunction veinToggle = yLimitedInterpolatable(y, DensityFunctions.noise(noise(Noises.ORE_VEININESS), 1.5, 1.5), minVein, maxVein, 0);
        DensityFunction veinA = yLimitedInterpolatable(y, DensityFunctions.noise(noise(Noises.ORE_VEIN_A), 4.0, 4.0), minVein, maxVein, 0).abs();
        DensityFunction veinB = yLimitedInterpolatable(y, DensityFunctions.noise(noise(Noises.ORE_VEIN_B), 4.0, 4.0), minVein, maxVein, 0).abs();
        DensityFunction veinRidged = DensityFunctions.add(DensityFunctions.constant(-0.08F), DensityFunctions.max(veinA, veinB));
        DensityFunction veinGap = DensityFunctions.noise(noise(Noises.ORE_GAP));
        return new NoiseRouter(barrier, floodedness, spread, lava, temperature, vegetation, t.continents(), t.erosion(), t.depth(), function("overworld/ridges"),
                initialDensity(settings, extra, initial), finalDensity, veinToggle, veinRidged, veinGap);
    }

    /** {@code NoiseRouterData.noNewCaves(settings)} (1.18.2): the climate of the overworld, the settings' terrain, no aquifers, caves or ore veins. */
    public static NoiseRouter noNewCaves(NoiseSettings settings) {
        Extra extra = extra(settings);
        Terrain t = terrain(extra.shaper(), false);
        DensityFunction shiftX = function("shift_x");
        DensityFunction shiftZ = function("shift_z");
        DensityFunction temperature = DensityFunctions.shiftedNoise2d(shiftX, shiftZ, 0.25, noise(Noises.TEMPERATURE));
        DensityFunction vegetation = DensityFunctions.shiftedNoise2d(shiftX, shiftZ, 0.25, noise(Noises.VEGETATION));
        DensityFunction initial = noiseGradientDensity(DensityFunctions.cache2d(t.factor()), t.depth());
        DensityFunction finalDensity = postProcess(slide(settings, extra, slopedCheese(t, base3d(settings, extra))));
        DensityFunction zero = DensityFunctions.zero();
        return new NoiseRouter(zero, zero, zero, zero, temperature, vegetation, t.continents(), t.erosion(), t.depth(), function("overworld/ridges"),
                initialDensity(settings, extra, initial), finalDensity, zero, zero, zero);
    }

    /** {@code NoiseRouterData.end(settings)} (1.18.2): the end islands with the settings' 3D noise and slides. */
    public static NoiseRouter end(NoiseSettings settings) {
        Extra extra = extra(settings);
        DensityFunction islands = DensityFunctions.cache2d(DensityFunctions.endIslands(0L));
        DensityFunction finalDensity = postProcess(slide(settings, extra, DensityFunctions.add(DensityFunctions.endIslands(0L), base3d(settings, extra))));
        DensityFunction zero = DensityFunctions.zero();
        return new NoiseRouter(zero, zero, zero, zero, zero, zero, zero, islands, zero, zero,
                slide(settings, extra, DensityFunctions.add(islands, DensityFunctions.constant(-0.703125))), finalDensity, zero, zero, zero);
    }

    // ------------------------------------------------------------------ the parts

    /** The continents, erosion, factor, depth and jaggedness a shaper gives. */
    private record Terrain(DensityFunction continents, DensityFunction erosion, DensityFunction factor, DensityFunction depth, DensityFunction jaggedness) {
    }

    private static Terrain terrain(TerrainShaper1182 shaper, boolean large) {
        DensityFunction continents = function(large ? "overworld_large_biomes/continents" : "overworld/continents");
        DensityFunction erosion = function(large ? "overworld_large_biomes/erosion" : "overworld/erosion");
        if (shaper.kind() == TerrainShaper1182.OVERWORLD) {
            // 1.21.1 registers the overworld shaper's functions for the normal, large-biome and amplified settings (an amplified large-biome world
            // had no settings of its own in 1.18.2 either: amplified wins)
            String set = shaper.amplified() ? "overworld_amplified/" : large ? "overworld_large_biomes/" : "overworld/";
            return new Terrain(continents, erosion, function(set + "factor"), function(set + "depth"), function(set + "jaggedness"));
        }
        // constant splines: 1.18.2's offset added -0.50375 (TerrainShaper.offset), the depth is the y gradient plus the offset
        DensityFunction depth = DensityFunctions.add(DensityFunctions.yClampedGradient(-64, 320, 1.5, -1.5),
                DensityFunctions.constant(shaper.constantOffset() + NoiseRouterData.GLOBAL_OFFSET));
        return new Terrain(continents, erosion, DensityFunctions.constant(shaper.constantFactor()), depth,
                DensityFunctions.constant(shaper.constantJaggedness()));
    }

    private static DensityFunction slopedCheese(Terrain t, DensityFunction base3d) {
        DensityFunction jagged = DensityFunctions.noise(noise(Noises.JAGGED), 1500.0, 0.0);
        DensityFunction withJaggedness = DensityFunctions.add(t.depth(), DensityFunctions.mul(t.jaggedness(), jagged.halfNegative()));
        return DensityFunctions.add(noiseGradientDensity(t.factor(), withJaggedness), base3d);
    }

    /** The settings' 3D noise: 1.18.2 sampled it per cell, 1.21.1 per block, smeared over the cell height. */
    private static DensityFunction base3d(NoiseSettings settings, Extra extra) {
        NoiseSamplingSettings1182 s = extra.sampling();
        return BlendedNoise.createUnseeded(s.xzScale() / settings.getCellWidth(), s.yScale() / settings.getCellHeight(), s.xzFactor(), s.yFactor(),
                settings.getCellHeight());
    }

    /** 1.18.2's top and bottom slides of the settings as 1.21.1's y gradients ({@code NoiseRouterData.slide}). */
    private static DensityFunction slide(NoiseSettings settings, Extra extra, DensityFunction input) {
        int cell = settings.getCellHeight();
        int top = settings.minY() + settings.height();
        DensityFunction density = input;
        NoiseSlider1182 t = extra.top();
        if (t.size() > 0) {
            DensityFunction g = DensityFunctions.yClampedGradient(top - (t.size() + t.offset()) * cell, top - t.offset() * cell, 1.0, 0.0);
            density = DensityFunctions.lerp(g, t.target(), density);
        }
        NoiseSlider1182 b = extra.bottom();
        if (b.size() > 0) {
            DensityFunction g = DensityFunctions.yClampedGradient(settings.minY() + b.offset() * cell, settings.minY() + (b.size() + b.offset()) * cell, 0.0, 1.0);
            density = DensityFunctions.lerp(g, b.target(), density);
        }
        return density;
    }

    /** 1.18.2's surface scan read {@code slide(clamp(initial - 0.703125, -64, 64)) > 0.390625}; 1.21.1 reads the router's value against the same bound. */
    private static DensityFunction initialDensity(NoiseSettings settings, Extra extra, DensityFunction initial) {
        return slide(settings, extra, DensityFunctions.add(initial, DensityFunctions.constant(-0.703125)).clamp(-64.0, 64.0));
    }

    private static DensityFunction postProcess(DensityFunction density) {
        return DensityFunctions.mul(DensityFunctions.interpolated(DensityFunctions.blendDensity(density)), DensityFunctions.constant(0.64)).squeeze();
    }

    private static DensityFunction noiseGradientDensity(DensityFunction factor, DensityFunction depth) {
        return DensityFunctions.mul(DensityFunctions.constant(4.0), DensityFunctions.mul(depth, factor).quarterNegative());
    }

    private static DensityFunction yLimitedInterpolatable(DensityFunction y, DensityFunction inRange, int minY, int maxY, int outOfRange) {
        return DensityFunctions.interpolated(DensityFunctions.rangeChoice(y, minY, maxY + 1, inRange, DensityFunctions.constant(outOfRange)));
    }

    /** The cheese, spaghetti and pillar caves below the surface ({@code NoiseRouterData.underground}, the same in 1.18.2 and 1.21.1). */
    private static DensityFunction underground(DensityFunction sloped) {
        DensityFunction spaghetti2d = function("overworld/caves/spaghetti_2d");
        DensityFunction roughness = function("overworld/caves/spaghetti_roughness_function");
        DensityFunction layer = DensityFunctions.noise(noise(Noises.CAVE_LAYER), 8.0);
        DensityFunction layered = DensityFunctions.mul(DensityFunctions.constant(4.0), layer.square());
        DensityFunction cheese = DensityFunctions.noise(noise(Noises.CAVE_CHEESE), 0.6666666666666666);
        DensityFunction cheeseCaves = DensityFunctions.add(DensityFunctions.add(DensityFunctions.constant(0.27), cheese).clamp(-1.0, 1.0),
                DensityFunctions.add(DensityFunctions.constant(1.5), DensityFunctions.mul(DensityFunctions.constant(-0.64), sloped)).clamp(0.0, 0.5));
        DensityFunction caves = DensityFunctions.add(layered, cheeseCaves);
        DensityFunction open = DensityFunctions.min(DensityFunctions.min(caves, function("overworld/caves/entrances")),
                DensityFunctions.add(spaghetti2d, roughness));
        DensityFunction pillars = function("overworld/caves/pillars");
        DensityFunction pillarsInRange = DensityFunctions.rangeChoice(pillars, -1000000.0, 0.03, DensityFunctions.constant(-1000000.0), pillars);
        return DensityFunctions.max(open, pillarsInRange);
    }

    /** A vanilla density function by name, as a reference written by id when the settings become data. */
    private static DensityFunction function(String path) {
        ResourceKey<DensityFunction> key = ResourceKey.create(Registries.DENSITY_FUNCTION, Identifier.withDefaultNamespace(path));
        return new DensityFunctions.HolderHolder(BuiltinRegistries1192.reference(key));
    }

    private static Holder<NormalNoise.NoiseParameters> noise(ResourceKey<NormalNoise.NoiseParameters> key) {
        return BuiltinRegistries1192.reference(key);
    }

    /** {@code ObfuscationReflectionHelper.findMethod(NoiseRouterData.class, name, NoiseSettings.class, ...)}: the 1.18.2 router method here, or null. */
    public static java.lang.reflect.Method routerMethod(String name, Class<?>... params) {
        try {
            return Noise1182.class.getMethod(name, params);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }
}
