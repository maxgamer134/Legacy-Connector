package org.kylebeep.legacyconnector.v1_15_2.world;

import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;
import org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyLevelType1152;
import org.kylebeep.legacyconnector.v1_16_5.world.Biomes1165;

/** 1.15's {@code OverworldLevelSource} (MCP {@code OverworldChunkGenerator}): the terrain follows the depth and scale of the biomes around a column. */
public class LegacyOverworldGenerator1152 extends LegacyNoiseGenerator1152 {
    private static final float[] BIOME_WEIGHTS = new float[25];

    static {
        for (int i = -2; i <= 2; i++) {
            for (int j = -2; j <= 2; j++) BIOME_WEIGHTS[i + 2 + (j + 2) * 5] = 10.0F / (float) Math.sqrt(i * i + j * j + 0.2F);
        }
    }

    private final PerlinNoise depthNoise;
    private final boolean isAmplified;
    /** 1.15's generator held the world's mob spawners; a mod's chunk generator ticks the village siege from here. */
    public final net.minecraft.world.entity.ai.village.VillageSiege villageSiege = new net.minecraft.world.entity.ai.village.VillageSiege();

    public LegacyOverworldGenerator1152(LevelAccessor level, BiomeSource source, LegacyOverworldSettings1152 settings) {
        super(level, source, 4, 8, 256, settings, true);
        random.consumeCount(2620);
        this.depthNoise = Generation1152.perlin(random, 15, 0);
        this.isAmplified = level != null && LegacyLevelType1152.of(level.getLevelData()) == LegacyLevelType1152.AMPLIFIED;
    }

    @Override
    public void baseSpawnOriginalMobs(WorldGenRegion region) {
        net.minecraft.world.level.ChunkPos center = region.getCenter();
        WorldgenRandom spawnRandom = new WorldgenRandom(new LegacyRandomSource(0L));
        spawnRandom.setDecorationSeed(region.getSeed(), center.getMinBlockX(), center.getMinBlockZ());
        NaturalSpawner.spawnMobsForChunkGeneration(region, region.getBiome(center.getWorldPosition().atY(region.getMaxBuildHeight() - 1)), center, spawnRandom);
    }

    @Override
    protected void fillNoiseColumn(double[] column, int x, int z) {
        fillNoiseColumn(column, x, z, 684.412F, 684.412F, 8.555149841308594D, 4.277574920654297D, 3, -10);
    }

    @Override
    protected double getYOffset(double depth, double scale, int y) {
        double offset = (y - (8.5D + depth * 8.5D / 8.0D * 4.0D)) * 12.0D * 128.0D / 256.0D / scale;
        return offset < 0.0D ? offset * 4.0D : offset;
    }

    @Override
    protected double[] getDepthAndScale(int x, int z) {
        float scaleSum = 0.0F;
        float depthSum = 0.0F;
        float weights = 0.0F;
        int sea = getSeaLevel();
        float centerDepth = Biomes1165.getDepth(Generation1152.noiseBiome(biomeSource, x, sea, z));
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Biome biome = Generation1152.noiseBiome(biomeSource, x + dx, sea, z + dz);
                float rawDepth = Biomes1165.getDepth(biome);
                float depth = rawDepth;
                float scale = Biomes1165.getScale(biome);
                if (isAmplified && depth > 0.0F) {
                    depth = 1.0F + depth * 2.0F;
                    scale = 1.0F + scale * 4.0F;
                }
                float weight = BIOME_WEIGHTS[dx + 2 + (dz + 2) * 5] / (depth + 2.0F);
                if (rawDepth > centerDepth) weight /= 2.0F;
                scaleSum += scale * weight;
                depthSum += depth * weight;
                weights += weight;
            }
        }
        float scale = scaleSum / weights * 0.9F + 0.1F;
        float depth = (depthSum / weights * 4.0F - 1.0F) / 8.0F;
        return new double[] {depth + getRdepth(x, z), scale};
    }

    @SuppressWarnings("deprecation")
    private double getRdepth(int x, int z) {
        double value = depthNoise.getValue(x * 200, 10.0D, z * 200, 1.0D, 0.0D, true) * 65535.0D / 8000.0D;
        if (value < 0.0D) value = -value * 0.3D;
        value = value * 3.0D - 2.0D;
        return value < 0.0D ? value / 28.0D : Math.min(value, 1.0D) / 40.0D;
    }

    @Override
    public int getSpawnHeight() {
        return 64;
    }
}
