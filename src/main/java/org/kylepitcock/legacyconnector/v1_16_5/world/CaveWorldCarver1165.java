package org.kylepitcock.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import java.util.BitSet;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;

/**
 * The super class of a 1.16 mod's carver that extended the game's {@code CaveWorldCarver} (forward stage A1; the loader's {@code Carver1165Pass} puts
 * it in place). 1.17 rewrote the game's cave carver for its configuration class, which a 1.16 mod's carver (built with 1.16's
 * {@code ProbabilityFeatureConfiguration} codec, overriding {@code canReplaceBlock} or {@code carveBlock}) does not have. This is 1.16's cave carver
 * on {@link WorldCarver1165}: tunnels and rooms carved through 1.16's {@code carveSphere}, so the mod's overrides decide what is carved.
 */
public class CaveWorldCarver1165 extends WorldCarver1165 {
    public CaveWorldCarver1165(Codec<?> legacyCodec, int genHeight) {
        super(legacyCodec, genHeight);
    }

    /** 1.16's {@code isStartChunk}: the configuration's probability. */
    @Override
    public boolean isStartChunk(Random random, int chunkX, int chunkZ, CarverConfiguration config) {
        return random.nextFloat() <= config.probability;
    }

    /** 1.16's {@code carve}: a few tunnels from random points of the start chunk, some with a room. */
    @Override
    public boolean carve(ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX,
            int originChunkZ, BitSet carvingMask, CarverConfiguration config) {
        int range = (getRange() * 2 - 1) * 16;
        int tunnels = random.nextInt(random.nextInt(random.nextInt(getCaveBound()) + 1) + 1);
        for (int i = 0; i < tunnels; i++) {
            double x = chunkX * 16 + random.nextInt(16);
            double y = getCaveY(random);
            double z = chunkZ * 16 + random.nextInt(16);
            int branches = 1;
            if (random.nextInt(4) == 0) {
                float thickness = 1.0F + random.nextFloat() * 6.0F;
                genRoom(chunk, biomes, random.nextLong(), seaLevel, originChunkX, originChunkZ, x, y, z, thickness, 0.5, carvingMask);
                branches += random.nextInt(4);
            }
            for (int k = 0; k < branches; k++) {
                float yaw = random.nextFloat() * ((float) Math.PI * 2F);
                float pitch = (random.nextFloat() - 0.5F) / 4.0F;
                float thickness = getThickness(random);
                int length = range - random.nextInt(range / 4);
                genTunnel(chunk, biomes, random.nextLong(), seaLevel, originChunkX, originChunkZ, x, y, z, thickness, yaw, pitch, 0, length, getYScale(),
                        carvingMask);
            }
        }
        return true;
    }

    /** 1.16's {@code getCaveBound()}. */
    protected int getCaveBound() {
        return 15;
    }

    /** 1.16's {@code getThickness(random)}. */
    protected float getThickness(Random random) {
        float thickness = random.nextFloat() * 2.0F + random.nextFloat();
        if (random.nextInt(10) == 0) thickness *= random.nextFloat() * random.nextFloat() * 3.0F + 1.0F;
        return thickness;
    }

    /** 1.16's {@code getYScale()}. */
    protected double getYScale() {
        return 1.0;
    }

    /** 1.16's {@code getCaveY(random)}. */
    protected int getCaveY(Random random) {
        return random.nextInt(random.nextInt(120) + 8);
    }

    /** 1.16's {@code genRoom(...)}: one sphere. */
    protected void genRoom(ChunkAccess chunk, Function<BlockPos, Biome> biomes, long seed, int seaLevel, int chunkX, int chunkZ, double x, double y,
            double z, float radius, double yScale, BitSet carvingMask) {
        double horizontal = 1.5 + Mth.sin((float) Math.PI / 2F) * radius;
        double vertical = horizontal * yScale;
        carveSphere(chunk, biomes, seed, seaLevel, chunkX, chunkZ, x + 1.0, y, z, horizontal, vertical, carvingMask);
    }

    /** 1.16's {@code genTunnel(...)}: a winding tunnel of spheres that may split in two. */
    protected void genTunnel(ChunkAccess chunk, Function<BlockPos, Biome> biomes, long seed, int seaLevel, int chunkX, int chunkZ, double x, double y,
            double z, float thickness, float yaw, float pitch, int start, int end, double yScale, BitSet carvingMask) {
        Random random = new Random(seed);
        int split = random.nextInt(end / 2) + end / 4;
        boolean steep = random.nextInt(6) == 0;
        float yawChange = 0.0F;
        float pitchChange = 0.0F;
        for (int i = start; i < end; i++) {
            double horizontal = 1.5 + Mth.sin((float) Math.PI * i / end) * thickness;
            double vertical = horizontal * yScale;
            float cos = Mth.cos(pitch);
            x += Mth.cos(yaw) * cos;
            y += Mth.sin(pitch);
            z += Mth.sin(yaw) * cos;
            pitch *= steep ? 0.92F : 0.7F;
            pitch += pitchChange * 0.1F;
            yaw += yawChange * 0.1F;
            pitchChange *= 0.9F;
            yawChange *= 0.75F;
            pitchChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
            yawChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
            if (i == split && thickness > 1.0F) {
                genTunnel(chunk, biomes, random.nextLong(), seaLevel, chunkX, chunkZ, x, y, z, random.nextFloat() * 0.5F + 0.5F, yaw - (float) Math.PI / 2F,
                        pitch / 3.0F, i, end, 1.0, carvingMask);
                genTunnel(chunk, biomes, random.nextLong(), seaLevel, chunkX, chunkZ, x, y, z, random.nextFloat() * 0.5F + 0.5F, yaw + (float) Math.PI / 2F,
                        pitch / 3.0F, i, end, 1.0, carvingMask);
                return;
            }
            if (random.nextInt(4) != 0) {
                if (!canReach(chunkX, chunkZ, x, z, i, end, thickness)) return;
                carveSphere(chunk, biomes, seed, seaLevel, chunkX, chunkZ, x, y, z, horizontal, vertical, carvingMask);
            }
        }
    }

    /** 1.16's {@code canReach(...)}: whether the rest of the tunnel can still reach the carved chunk. */
    protected boolean canReach(int chunkX, int chunkZ, double x, double z, int step, int end, float thickness) {
        double dx = x - (chunkX * 16 + 8);
        double dz = z - (chunkZ * 16 + 8);
        double left = end - step;
        double reach = thickness + 2.0F + 16.0F;
        return dx * dx + dz * dz - left * left <= reach * reach;
    }

    /** 1.16's cave {@code skip}: also the flat floor below {@code dy = -0.7}. */
    @Override
    protected boolean skip(double dx, double dy, double dz, int y) {
        return dy <= -0.7 || dx * dx + dy * dy + dz * dz >= 1.0;
    }
}
