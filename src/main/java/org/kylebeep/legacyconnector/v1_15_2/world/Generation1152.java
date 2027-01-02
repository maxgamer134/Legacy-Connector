package org.kylebeep.legacyconnector.v1_15_2.world;

import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import net.minecraft.world.level.levelgen.synth.PerlinSimplexNoise;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Biomes1152;
import org.kylebeep.legacyconnector.v1_16_5.world.BiomeMembers1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Noises1165;
import org.kylebeep.legacyconnector.v1_16_5.world.SurfaceNoises1165;

/** Calls of 1.15's generator and biome source API ({@code forward/1.15.2/mc-calls.tsv}, section batch 16). */
public final class Generation1152 {
    private Generation1152() {}

    /** 1.15's {@code new PerlinNoise(random, below, above)}: the octaves {@code -below} to {@code above} (1.16 takes the list). */
    public static PerlinNoise perlin(WorldgenRandom random, int below, int above) {
        return Noises1165.perlin(random, IntStream.rangeClosed(-below, above));
    }

    /** 1.15's {@code new PerlinSimplexNoise(random, below, above)}. */
    public static PerlinSimplexNoise simplex(WorldgenRandom random, int below, int above) {
        return new PerlinSimplexNoise(random, IntStream.rangeClosed(-below, above).boxed().collect(Collectors.toList()));
    }

    /** 1.15's {@code new FixedBiomeSource(settings)}. */
    public static FixedBiomeSource fixedSource(LegacyFixedSourceSettings1152 settings) {
        return new FixedBiomeSource(Biomes1165.holder(settings.getBiome()));
    }

    /** 1.15's {@code generator.getSettings()}: a generator of the game has none any more, the defaults answer. */
    public static LegacyGeneratorSettings1152 getSettings(ChunkGenerator generator) {
        return generator instanceof LegacyChunkGenerator1152 g ? g.getSettings() : new LegacyOverworldSettings1152();
    }

    /** 1.15's {@code source.possibleBiomes} (a set of biomes then). */
    public static Set<Biome> possibleBiomes(BiomeSource source) {
        Set<Holder<Biome>> biomes = source instanceof LegacyOverworldSource1152 overworld ? overworld.told() : source.possibleBiomes();
        return biomes.stream().map(Holder::value).collect(Collectors.toSet());
    }

    /** 1.15's {@code source.getPlayerSpawnBiomes()}, the biomes a world's spawn was looked for in. */
    public static List<Biome> playerSpawnBiomes(BiomeSource source) {
        return java.util.stream.Stream.of("FOREST", "PLAINS", "TAIGA", "TAIGA_HILLS", "WOODED_HILLS", "JUNGLE", "JUNGLE_HILLS").map(Biomes1152::vanillaField)
                .distinct().collect(Collectors.toList());
    }

    /** 1.14's and 1.15's {@code BiomeSource.PLAYER_SPAWN_BIOMES}. */
    public static List<Biome> playerSpawnBiomes() {
        return playerSpawnBiomes(null);
    }

    /** 1.15's {@code source.findBiomeHorizontal(x, y, z, radius, biomes, random)}: 1.16 takes a test instead of the list. */
    public static BlockPos findBiomeHorizontal(BiomeSource source, int x, int y, int z, int radius, List<Biome> biomes, Random random) {
        Set<Biome> wanted = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Biome b : biomes) if (b != null) wanted.add(Biomes1165.holder(b).value());
        return BiomeMembers1165.findBiomeHorizontal(source, x, y, z, radius, wanted::contains, random);
    }

    private static final Map<BiomeSource, SimplexNoise> END_NOISE = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    /** 1.15's {@code source.getHeightValue(x, z)}: the height of the end's islands, 0 for a source that is not the end's. */
    public static float getHeightValue(BiomeSource source, int x, int z) {
        return heightValue(source, org.kylebeep.legacyconnector.v1_15_2.migrate.Misc1152.worldSeed(source), x, z);
    }

    /** The biome a source answers for a cell, without the climate a source of the game reads. */
    public static Biome noiseBiome(BiomeSource source, int x, int y, int z) {
        return source instanceof LegacyBiomeSource1152 own ? own.getNoiseBiome(x, y, z) : Biomes1165.getNoiseBiome(source, x, y, z);
    }

    static float heightValue(BiomeSource source, long seed, int x, int z) {
        if (source instanceof LegacyBiomeSource1152 own) return own.getHeightValue(x, z);
        if (!(source instanceof net.minecraft.world.level.biome.TheEndBiomeSource)) return 0.0F;
        SimplexNoise noise = END_NOISE.get(source);
        if (noise == null) {
            WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(seed));
            random.consumeCount(17292);
            END_NOISE.put(source, noise = new SimplexNoise(random));
        }
        return SurfaceNoises1165.endHeight(noise, x, z);
    }

    // ---- steps a mod's generator runs on another one (the world's own), with 1.14's and 1.15's parameters

    public static void fillFromNoise(net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.world.level.LevelAccessor level,
            net.minecraft.world.level.chunk.ChunkAccess chunk) {
        net.minecraft.server.level.ServerLevel server = ((net.minecraft.world.level.ServerLevelAccessor) level).getLevel();
        org.kylebeep.legacyconnector.v1_16_5.world.GeneratorBridge1165.fillFromNoise(generator, level, server.structureManager(), chunk);
    }

    public static void createBiomes(net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        org.kylebeep.legacyconnector.v1_16_5.world.GeneratorBridge1165.createBiomes(generator, null, chunk);
    }

    /** With the region of the step that runs the mod's generator; outside a step nothing. */
    public static void buildSurfaceAndBedrock(net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.world.level.chunk.ChunkAccess chunk) {
        net.minecraft.server.level.WorldGenRegion region = LegacyChunkGenerator1152.stepRegion();
        if (region != null) org.kylebeep.legacyconnector.v1_16_5.world.GeneratorBridge1165.buildSurfaceAndBedrock(generator, region, chunk);
    }

    /** 1.15's {@code EndSpikeFeature.getSpikesForLevel(level)}, which took any level that has a seed; a mod's own spike feature asks it for every End chunk. */
    public static java.util.List<net.minecraft.world.level.levelgen.feature.SpikeFeature.EndSpike> getSpikesForLevel(net.minecraft.world.level.LevelAccessor level) {
        return level instanceof net.minecraft.world.level.WorldGenLevel world
                ? net.minecraft.world.level.levelgen.feature.SpikeFeature.getSpikesForLevel(world) : java.util.List.of();
    }
}
