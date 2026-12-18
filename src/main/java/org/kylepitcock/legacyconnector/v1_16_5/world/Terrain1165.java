package org.kylepitcock.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

/**
 * {@code legacyconnector:terrain_1165}: the biome part of 1.16's terrain height, for noise settings the loader approximated from 1.16
 * ({@code NoiseSettings1165}). 1.16 blended the depth and scale of the 5x5 biomes around a column and turned them into a density offset
 * ({@code output = depth}: {@code (depth * 0.5 - 0.125) * 0.265625}) and a density multiplier ({@code output = scale}: {@code 96 / (scale * 0.9 + 0.1)}).
 * Since 1.18 density functions cannot see biomes, so this one finds them itself, the way the 1.16 biome source chose them: by checkerboard, or by
 * the nearest 1.16 climate point in the same climate noises the dimension's biome source reads ({@code multi_noise}), or all alike ({@code average},
 * a source the layer cannot follow). A fixed source of a biome with a file needs no function (the loader writes constants). Inexact by design: the 1.16 noises are seeded from the world seed now, not the file's seed.
 */
public record Terrain1165(String output, boolean amplified, String source, int checkerShift, List<Entry> biomes, DensityFunction temperature,
        DensityFunction humidity, DensityFunction altitude, DensityFunction weirdness) implements DensityFunction {

    /**
     * One biome: its 1.16 depth and scale and its climate point (temperature, humidity, altitude, weirdness, offset). Depth and scale the loader
     * could not read (a biome built in code) come from {@link BiomeTerrain1165}: what the mod's builder said, or inferred from the biome's name.
     */
    public record Entry(String biome, float depth, float scale, float t, float h, float a, float w, float o) {
        public Entry(float depth, float scale, float t, float h, float a, float w, float o) {
            this("", depth, scale, t, h, a, w, o);
        }

        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("biome", "").forGetter(Entry::biome),
                Codec.FLOAT.optionalFieldOf("depth").forGetter(e -> java.util.Optional.of(e.depth())),
                Codec.FLOAT.optionalFieldOf("scale").forGetter(e -> java.util.Optional.of(e.scale())),
                Codec.FLOAT.optionalFieldOf("temperature", 0f).forGetter(Entry::t),
                Codec.FLOAT.optionalFieldOf("humidity", 0f).forGetter(Entry::h),
                Codec.FLOAT.optionalFieldOf("altitude", 0f).forGetter(Entry::a),
                Codec.FLOAT.optionalFieldOf("weirdness", 0f).forGetter(Entry::w),
                Codec.FLOAT.optionalFieldOf("offset", 0f).forGetter(Entry::o)).apply(i, (biome, depth, scale, t, h, a, w, o) -> new Entry(biome,
                        depth.orElseGet(() -> BiomeTerrain1165.depth(biome)), scale.orElseGet(() -> BiomeTerrain1165.scale(biome)), t, h, a, w, o)));
    }

    public static final MapCodec<Terrain1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("output").forGetter(Terrain1165::output),
            Codec.BOOL.optionalFieldOf("amplified", false).forGetter(Terrain1165::amplified),
            Codec.STRING.fieldOf("source").forGetter(Terrain1165::source),
            Codec.INT.optionalFieldOf("checker_shift", 4).forGetter(Terrain1165::checkerShift),
            Entry.CODEC.listOf().fieldOf("biomes").forGetter(Terrain1165::biomes),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("temperature", DensityFunctions.zero()).forGetter(Terrain1165::temperature),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("humidity", DensityFunctions.zero()).forGetter(Terrain1165::humidity),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("altitude", DensityFunctions.zero()).forGetter(Terrain1165::altitude),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("weirdness", DensityFunctions.zero()).forGetter(Terrain1165::weirdness))
            .apply(i, Terrain1165::new));
    private static final KeyDispatchDataCodec<Terrain1165> DATA_CODEC = KeyDispatchDataCodec.of(CODEC);

    private static final float[] WEIGHTS = new float[25];
    static {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) WEIGHTS[x + 2 + (z + 2) * 5] = 10.0F / (float) Math.sqrt(x * x + z * z + 0.2F);
        }
    }

    @Override
    public double compute(FunctionContext context) {
        if (biomes.isEmpty()) return 0;
        int qx = context.blockX() >> 2;
        int qz = context.blockZ() >> 2;
        float centerDepth = biomeAt(qx, qz).depth;
        float sumScale = 0, sumDepth = 0, sumWeight = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Entry b = biomeAt(qx + dx, qz + dz);
                float depth = b.depth;
                float scale = b.scale;
                if (amplified && depth > 0) {
                    depth = 1.0F + depth * 2.0F;
                    scale = 1.0F + scale * 4.0F;
                }
                float weight = (b.depth > centerDepth ? 0.5F : 1.0F) * WEIGHTS[dx + 2 + (dz + 2) * 5] / (depth + 2.0F);
                sumScale += scale * weight;
                sumDepth += depth * weight;
                sumWeight += weight;
            }
        }
        return value(output, sumDepth / sumWeight, sumScale / sumWeight);
    }

    /** The density term 1.16 derived from the blended depth and scale. */
    public static double value(String output, float depth, float scale) {
        return "scale".equals(output) ? 96.0 / Math.max(0.01F, scale * 0.9F + 0.1F) : (depth * 0.5F - 0.125F) * 0.265625;
    }

    private Entry biomeAt(int qx, int qz) {
        if (biomes.size() == 1) return biomes.get(0);
        if ("average".equals(source)) return average();
        if ("checkerboard".equals(source)) return biomes.get(Math.floorMod((qx >> checkerShift) + (qz >> checkerShift), biomes.size()));
        if (!"multi_noise".equals(source)) return biomes.get(0);
        SinglePointContext at = new SinglePointContext(qx << 2, 0, qz << 2);
        double t = temperature.compute(at), h = humidity.compute(at), a = altitude.compute(at), w = weirdness.compute(at);
        Entry best = biomes.get(0);
        double bestFit = Double.MAX_VALUE;
        for (Entry b : biomes) {
            double fit = (b.t - t) * (b.t - t) + (b.h - h) * (b.h - h) + (b.a - a) * (b.a - a) + (b.w - w) * (b.w - w) + b.o * b.o;
            if (fit < bestFit) {
                bestFit = fit;
                best = b;
            }
        }
        return best;
    }

    /** A source the layer cannot follow (a mod's own): every biome counts the same. */
    private Entry average() {
        float d = 0, s = 0;
        for (Entry b : biomes) {
            d += b.depth;
            s += b.scale;
        }
        return new Entry(d / biomes.size(), s / biomes.size(), 0, 0, 0, 0, 0);
    }

    @Override
    public void fillArray(double[] array, ContextProvider contextProvider) {
        contextProvider.fillAllDirectly(array, this);
    }

    @Override
    public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new Terrain1165(output, amplified, source, checkerShift, biomes, temperature.mapAll(visitor), humidity.mapAll(visitor),
                altitude.mapAll(visitor), weirdness.mapAll(visitor)));
    }

    @Override
    public double minValue() {
        return bound(false);
    }

    @Override
    public double maxValue() {
        return bound(true);
    }

    /** A weighted average stays between the smallest and the largest biome's value. */
    private double bound(boolean max) {
        double r = max ? -Double.MAX_VALUE : Double.MAX_VALUE;
        for (Entry b : biomes) {
            float depth = amplified && b.depth > 0 ? 1.0F + b.depth * 2.0F : b.depth;
            float scale = amplified && b.depth > 0 ? 1.0F + b.scale * 4.0F : b.scale;
            double v = value(output, depth, scale);
            r = max ? Math.max(r, v) : Math.min(r, v);
        }
        return biomes.isEmpty() ? 0 : r;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return DATA_CODEC;
    }
}
