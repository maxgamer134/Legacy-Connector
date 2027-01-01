package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * Density function {@code legacyconnector:noise_terrain_1165}: the density of a 1.16 or 1.17 noise generator at its noise cells, computed by 1.16's own
 * column code ({@link NoiseTerrain1165}) from the settings of the mod's file. The loader writes it into the router of a converted 1.16 dimension
 * ({@code NoiseSettings1165}) inside {@code minecraft:interpolated}, 1.21's interpolation between the same cells, so the land has 1.16's blocks.
 * <ul>
 *   <li>The noises are seeded with the generator's seed from the dimension file, as 1.16 did (the land of such a dimension is the same in every
 *       world); settings no dimension of the jar uses have none and take the world's.</li>
 *   <li>1.16 blended the depth and scale of the 5x5 biomes around a cell. A density function cannot see the biome source, so this one finds the
 *       biomes as the 1.16 source did: by checkerboard, by the nearest 1.16 climate point in the source's noises ({@code multi_noise}), or, for a
 *       source the layer cannot follow, all alike ({@code average}). 1.16 looked them up with the cell's number as biome coordinates.</li>
 *   <li>{@code noise: false} leaves the 3D noise out: the plain height of the land, for the router's initial density.</li>
 * </ul>
 */
public final class TerrainFunction1165 implements DensityFunction {
    /** Where the biomes of the 5x5 blend come from. {@code climate}: 1.16's temperature, humidity, altitude and weirdness noises. */
    public record Biomes(String source, int checkerShift, List<Terrain1165.Entry> entries, List<ClimateNoise1165> climate) {
        static final Codec<Biomes> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("source", "fixed").forGetter(Biomes::source),
                Codec.INT.optionalFieldOf("checker_shift", 4).forGetter(Biomes::checkerShift),
                Terrain1165.Entry.CODEC.listOf().optionalFieldOf("biomes", List.of()).forGetter(Biomes::entries),
                ClimateNoise1165.CODEC.codec().listOf().optionalFieldOf("climate", List.of()).forGetter(Biomes::climate)).apply(i, Biomes::new));
    }

    /** The shape of the noise: {@code gradientCells} is 32 for 1.17's settings (a fixed number there), the cell count for 1.16's. */
    public record Shape(int minY, int height, int sizeHorizontal, int sizeVertical, Optional<Integer> gradientCells) {
        static final MapCodec<Shape> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("min_y", 0).forGetter(Shape::minY),
                Codec.intRange(1, 4096).fieldOf("height").forGetter(Shape::height),
                Codec.intRange(1, 4).fieldOf("size_horizontal").forGetter(Shape::sizeHorizontal),
                Codec.intRange(1, 4).fieldOf("size_vertical").forGetter(Shape::sizeVertical),
                Codec.intRange(1, 4096).optionalFieldOf("gradient_cells").forGetter(Shape::gradientCells)).apply(i, Shape::new));
    }

    private static final Codec<NoiseSamplingSettings1165> SAMPLING = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("xz_scale").forGetter(NoiseSamplingSettings1165::xzScale),
            Codec.DOUBLE.fieldOf("y_scale").forGetter(NoiseSamplingSettings1165::yScale),
            Codec.DOUBLE.fieldOf("xz_factor").forGetter(NoiseSamplingSettings1165::xzFactor),
            Codec.DOUBLE.fieldOf("y_factor").forGetter(NoiseSamplingSettings1165::yFactor)).apply(i, NoiseSamplingSettings1165::new));
    private static final Codec<NoiseSlideSettings1165> SLIDE = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("target").forGetter(NoiseSlideSettings1165::target),
            Codec.INT.fieldOf("size").forGetter(NoiseSlideSettings1165::size),
            Codec.INT.fieldOf("offset").forGetter(NoiseSlideSettings1165::offset)).apply(i, NoiseSlideSettings1165::new));
    private static final MapCodec<NoiseSettings1165.Legacy> LEGACY = RecordCodecBuilder.mapCodec(i -> i.group(
            SAMPLING.fieldOf("sampling").forGetter(NoiseSettings1165.Legacy::sampling),
            SLIDE.fieldOf("top_slide").forGetter(NoiseSettings1165.Legacy::topSlide),
            SLIDE.fieldOf("bottom_slide").forGetter(NoiseSettings1165.Legacy::bottomSlide),
            Codec.DOUBLE.fieldOf("density_factor").forGetter(NoiseSettings1165.Legacy::densityFactor),
            Codec.DOUBLE.fieldOf("density_offset").forGetter(NoiseSettings1165.Legacy::densityOffset),
            Codec.BOOL.optionalFieldOf("simplex_surface_noise", true).forGetter(NoiseSettings1165.Legacy::useSimplexSurfaceNoise),
            Codec.BOOL.optionalFieldOf("random_density_offset", false).forGetter(NoiseSettings1165.Legacy::randomDensityOffset),
            Codec.BOOL.optionalFieldOf("island_noise_override", false).forGetter(NoiseSettings1165.Legacy::islandNoiseOverride),
            Codec.BOOL.optionalFieldOf("amplified", false).forGetter(NoiseSettings1165.Legacy::amplified)).apply(i, NoiseSettings1165.Legacy::new));

    public static final MapCodec<TerrainFunction1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.LONG.optionalFieldOf("seed").forGetter(f -> f.seed),
            Codec.BOOL.optionalFieldOf("noise", true).forGetter(f -> f.noise),
            Shape.CODEC.forGetter(f -> f.shape),
            LEGACY.forGetter(f -> f.legacy),
            Biomes.CODEC.fieldOf("terrain").forGetter(f -> f.biomes)).apply(i, TerrainFunction1165::new));
    private static final KeyDispatchDataCodec<TerrainFunction1165> DATA_CODEC = KeyDispatchDataCodec.of(CODEC);
    /** Far above any density the column can hold (the settings' own limits allow no tighter bound that holds for every file). */
    private static final double BOUND = 1.0E9;

    private final Optional<Long> seed;
    private final boolean noise;
    private final Shape shape;
    private final NoiseSettings1165.Legacy legacy;
    private final Biomes biomes;
    private final ClimateParameters1165[] points;
    private final long[] terrain;
    private final long average;
    private volatile NoiseTerrain1165 seeded;
    /** Each generation thread's last column and the biome terrain of the cells it blended last. */
    private final ThreadLocal<Columns> columns = ThreadLocal.withInitial(Columns::new);

    public TerrainFunction1165(Optional<Long> seed, boolean noise, Shape shape, NoiseSettings1165.Legacy legacy, Biomes biomes) {
        this.seed = seed;
        this.noise = noise;
        this.shape = shape;
        this.legacy = legacy;
        this.biomes = biomes;
        List<Terrain1165.Entry> entries = biomes.entries();
        this.points = new ClimateParameters1165[entries.size()];
        this.terrain = new long[entries.size()];
        float depths = 0.0F;
        float scales = 0.0F;
        for (int k = 0; k < points.length; k++) {
            Terrain1165.Entry e = entries.get(k);
            points[k] = new ClimateParameters1165(e.t(), e.h(), e.a(), e.w(), e.o());
            terrain[k] = NoiseTerrain1165.pack(e.depth(), e.scale());
            depths += e.depth();
            scales += e.scale();
        }
        // no biome known: a plain 1.16 biome
        this.average = points.length == 0 ? NoiseTerrain1165.pack(0.1F, 0.2F) : NoiseTerrain1165.pack(depths / points.length, scales / points.length);
    }

    private static final java.util.Map<net.minecraft.world.level.levelgen.NoiseGeneratorSettings, Boolean> LAND =
            new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Whether the settings' land is a 1.16 or 1.17 generator's: its final density asks this function. Looked up once per settings object. */
    public static boolean isLandOf(net.minecraft.world.level.levelgen.NoiseGeneratorSettings settings) {
        Boolean known = LAND.get(settings);
        if (known == null) {
            boolean[] found = new boolean[1];
            settings.noiseRouter().finalDensity().mapAll(f -> {
                if (f instanceof TerrainFunction1165) found[0] = true;
                return f;
            });
            LAND.put(settings, known = found[0]);
        }
        return known;
    }

    private static final class Columns {
        private static final int CELLS = 1024;
        NoiseTerrain1165 of;
        double[] values;
        int x;
        int z;
        final long[] keys = new long[CELLS];
        final long[] packed = new long[CELLS];
        final boolean[] known = new boolean[CELLS];
    }

    private NoiseTerrain1165 noises() {
        long s = seed.isPresent() ? seed.get() : SurfaceNoises1165.worldSeed();
        NoiseTerrain1165 now = seeded;
        if (now == null || now.seed != s) {
            synchronized (this) {
                now = seeded;
                if (now == null || now.seed != s) {
                    int cellHeight = shape.sizeVertical() * 4;
                    now = new NoiseTerrain1165(legacy, shape.height(), shape.sizeHorizontal(), shape.sizeVertical(), 0, s,
                            Math.floorDiv(shape.minY(), cellHeight), shape.gradientCells().orElse(shape.height() / cellHeight),
                            shape.gradientCells().isPresent());
                    seeded = now;
                }
            }
        }
        return now;
    }

    /** The densities of the noise cell column {@code cellX, cellZ}, lowest cell first (cell count + 1 values). The array is this thread's: read it at once. */
    double[] column(int cellX, int cellZ) {
        NoiseTerrain1165 noises = noises();
        Columns c = columns.get();
        if (c.of != noises) {
            c.of = noises;
            c.values = null;
            java.util.Arrays.fill(c.known, false);
        }
        if (c.values != null && c.x == cellX && c.z == cellZ) return c.values;
        double[] values = c.values != null ? c.values : new double[noises.cellCountY + 1];
        c.values = null;
        noises.fillNoiseColumn(values, cellX, cellZ, (x, z) -> terrainAt(c, x, z), noise);
        c.x = cellX;
        c.z = cellZ;
        c.values = values;
        return values;
    }

    private long terrainAt(Columns c, int x, int z) {
        if (points.length <= 1 || "average".equals(biomes.source())) return average;
        long key = (long) x << 32 | z & 0xFFFFFFFFL;
        int slot = (x & 31) << 5 | z & 31;
        if (c.known[slot] && c.keys[slot] == key) return c.packed[slot];
        long found = terrain[biomeAt(x, z)];
        c.keys[slot] = key;
        c.packed[slot] = found;
        c.known[slot] = true;
        return found;
    }

    /** The index of the biome 1.16's source had at quart {@code x, z}. */
    int biomeAt(int x, int z) {
        if ("checkerboard".equals(biomes.source())) {
            return Math.floorMod((x >> biomes.checkerShift()) + (z >> biomes.checkerShift()), points.length);
        }
        if (!"multi_noise".equals(biomes.source()) || biomes.climate().size() < 4) return 0;
        List<ClimateNoise1165> climate = biomes.climate();
        ClimateParameters1165 here = new ClimateParameters1165(climate.get(0).at(x, z), climate.get(1).at(x, z), climate.get(2).at(x, z),
                climate.get(3).at(x, z), 0.0F);
        int best = 0;
        float fitness = points[0].fitness(here);
        for (int k = 1; k < points.length; k++) {
            float f = points[k].fitness(here);
            if (f < fitness) {
                fitness = f;
                best = k;
            }
        }
        return best;
    }

    private double at(int x, int y, int z) {
        int cellWidth = shape.sizeHorizontal() * 4;
        double[] values = column(Math.floorDiv(x, cellWidth), Math.floorDiv(z, cellWidth));
        int cell = Math.floorDiv(y - shape.minY(), shape.sizeVertical() * 4);
        return values[Math.max(0, Math.min(values.length - 1, cell))];
    }

    /** The density at the noise cell of the block (1.21 asks at cell corners and interpolates between them). */
    @Override
    public double compute(FunctionContext context) {
        return at(context.blockX(), context.blockY(), context.blockZ());
    }

    @Override
    public void fillArray(double[] array, ContextProvider provider) {
        // a column of cells in 1.21's order: its x and z stay, so the column is made once
        provider.fillAllDirectly(array, this);
    }

    /** With the depth and scale recorded for the biomes by now (see {@link Terrain1165#current}): a level's random state maps every function. */
    @Override
    public DensityFunction mapAll(Visitor visitor) {
        List<Terrain1165.Entry> now = Terrain1165.current(biomes.entries());
        return visitor.apply(now == biomes.entries() ? this
                : new TerrainFunction1165(seed, noise, shape, legacy, new Biomes(biomes.source(), biomes.checkerShift(), now, biomes.climate())));
    }

    @Override
    public double minValue() {
        return -BOUND;
    }

    @Override
    public double maxValue() {
        return BOUND;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return DATA_CODEC;
    }
}
