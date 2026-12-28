package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Forward stage A1: 1.16's own multi-noise biome source, built by its private constructor {@code MultiNoiseBiomeSource(seed, parameters, temperature,
 * humidity, altitude, weirdness)} (mods reach it through a constructor {@code @Invoker}). 1.18 replaced the source by one that reads the generator's
 * climate; a 1.16 source made of a mod's own biome points places them with 1.16's sampling, which this class keeps: four noises seeded with
 * {@code seed}..{@code seed + 3} (1.21.1 still has 1.16's noise as {@code NormalNoise.createLegacyNetherBiome}), sampled at y 0, and the point of the
 * smallest {@link ClimateParameters1165#fitness} wins (the void when there is none). The level's climate sampler is not used. Saved under the layer's
 * {@code legacyconnector:multi_noise_1165} with 1.16's field names, so the world loads with the same source.
 */
public class MultiNoiseBiomeSource1165 extends MultiNoiseBiomeSource {
    private static final Codec<Pair<ClimateParameters1165, Supplier<Biome>>> POINT = RecordCodecBuilder.create(i -> i.group(
            ClimateParameters1165.CODEC.fieldOf("parameters").forGetter(Pair::getFirst),
            Biome.CODEC.fieldOf("biome").forGetter(p -> Biomes1165.holder(p.getSecond().get()))).apply(i, (point, biome) -> Pair.of(point, biome::value)));
    public static final MapCodec<MultiNoiseBiomeSource1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.LONG.fieldOf("seed").forGetter(s -> s.seed),
            POINT.listOf().fieldOf("biomes").forGetter(s -> s.parameters),
            NormalNoise.NoiseParameters.DIRECT_CODEC.fieldOf("temperature_noise").forGetter(s -> s.temperatureParams),
            NormalNoise.NoiseParameters.DIRECT_CODEC.fieldOf("humidity_noise").forGetter(s -> s.humidityParams),
            NormalNoise.NoiseParameters.DIRECT_CODEC.fieldOf("altitude_noise").forGetter(s -> s.altitudeParams),
            NormalNoise.NoiseParameters.DIRECT_CODEC.fieldOf("weirdness_noise").forGetter(s -> s.weirdnessParams))
            .apply(i, MultiNoiseBiomeSource1165::new));

    private final long seed;
    private final List<Pair<ClimateParameters1165, Supplier<Biome>>> parameters;
    private final NormalNoise.NoiseParameters temperatureParams;
    private final NormalNoise.NoiseParameters humidityParams;
    private final NormalNoise.NoiseParameters altitudeParams;
    private final NormalNoise.NoiseParameters weirdnessParams;
    private final NormalNoise temperatureNoise;
    private final NormalNoise humidityNoise;
    private final NormalNoise altitudeNoise;
    private final NormalNoise weirdnessNoise;
    /** The registered holders of the points' biomes, resolved on first use (the suppliers may name biomes registered later). */
    private volatile Holder<Biome>[] holders;

    /** 1.16's {@code MultiNoiseBiomeSource(seed, parameters, temperature, humidity, altitude, weirdness)}. */
    public MultiNoiseBiomeSource1165(long seed, List<Pair<ClimateParameters1165, Supplier<Biome>>> parameters, NormalNoise.NoiseParameters temperature,
            NormalNoise.NoiseParameters humidity, NormalNoise.NoiseParameters altitude, NormalNoise.NoiseParameters weirdness) {
        // every reader of the parent's parameters is overridden below: 1.16's points are not 1.18 climate ranges
        super(Either.left(null));
        this.seed = seed;
        this.parameters = List.copyOf(parameters);
        this.temperatureParams = temperature;
        this.humidityParams = humidity;
        this.altitudeParams = altitude;
        this.weirdnessParams = weirdness;
        this.temperatureNoise = noise(seed, temperature);
        this.humidityNoise = noise(seed + 1L, humidity);
        this.altitudeNoise = noise(seed + 2L, altitude);
        this.weirdnessNoise = noise(seed + 3L, weirdness);
    }

    /** The factory the 1.16 constructor (and a constructor {@code @Invoker} of it) is rewritten to. */
    public static MultiNoiseBiomeSource create(long seed, List<Pair<ClimateParameters1165, Supplier<Biome>>> parameters, NormalNoise.NoiseParameters temperature,
            NormalNoise.NoiseParameters humidity, NormalNoise.NoiseParameters altitude, NormalNoise.NoiseParameters weirdness) {
        return new MultiNoiseBiomeSource1165(seed, parameters, temperature, humidity, altitude, weirdness);
    }

    private static NormalNoise noise(long seed, NormalNoise.NoiseParameters parameters) {
        return Noises1165.normal(new WorldgenRandom(new LegacyRandomSource(seed)), parameters.firstOctave(), parameters.amplitudes());
    }

    @Override
    protected MapCodec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        List<Holder<Biome>> out = new ArrayList<>();
        for (Holder<Biome> h : holders()) if (h != null) out.add(h);
        return out.stream();
    }

    /** 1.16's {@code getNoiseBiome(x, y, z)}: the biome of the closest point to the climate sampled at (x, 0, z); the sampler is not used. */
    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return closest(new ClimateParameters1165((float) temperatureNoise.getValue(x, 0, z), (float) humidityNoise.getValue(x, 0, z),
                (float) altitudeNoise.getValue(x, 0, z), (float) weirdnessNoise.getValue(x, 0, z), 0.0F));
    }

    /** A 1.18 climate point (the debug lookup) read as 1.16's: continentalness stands for the altitude. */
    @Override
    public Holder<Biome> getNoiseBiome(Climate.TargetPoint point) {
        return closest(new ClimateParameters1165(Climate.unquantizeCoord(point.temperature()), Climate.unquantizeCoord(point.humidity()),
                Climate.unquantizeCoord(point.continentalness()), Climate.unquantizeCoord(point.weirdness()), 0.0F));
    }

    private Holder<Biome> closest(ClimateParameters1165 sampled) {
        Holder<Biome>[] hs = holders();
        int best = -1;
        float bestFitness = 0.0F;
        // Stream.min keeps the first of equal points, as here
        for (int i = 0; i < hs.length; i++) {
            if (hs[i] == null) continue;
            float f = parameters.get(i).getFirst().fitness(sampled);
            if (best < 0 || f < bestFitness) {
                best = i;
                bestFitness = f;
            }
        }
        return best >= 0 ? hs[best] : voidBiome();
    }

    @SuppressWarnings("unchecked")
    private Holder<Biome>[] holders() {
        Holder<Biome>[] hs = holders;
        if (hs != null) return hs;
        hs = new Holder[parameters.size()];
        boolean complete = true;
        for (int i = 0; i < hs.length; i++) {
            Biome biome;
            try {
                biome = parameters.get(i).getSecond().get();
            } catch (RuntimeException e) {
                biome = null;
            }
            if (biome == null) {
                complete = false;
                continue;
            }
            hs[i] = Biomes1165.holder(biome);
            complete &= hs[i].unwrapKey().isPresent();
        }
        // a point whose biome is not registered yet (no server) is asked again later; registered holders never change
        if (complete) holders = hs;
        return hs;
    }

    private static Holder<Biome> voidBiome() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.THE_VOID);
        throw new IllegalStateException("a 1.16 multi-noise source with no biome was sampled before a server runs");
    }

    /** 1.16's {@code seed}: the seed of the four noises. */
    public long seed() {
        return seed;
    }
}
