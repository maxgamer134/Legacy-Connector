package org.kylebeep.legacyconnector.v1_16_5.world;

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
 * 1.16's canyon carver on {@link WorldCarver1165} (forward stage A1): the base of 1.16's underwater canyon ({@link UnderwaterCanyonWorldCarver1165}) and
 * how a 1.16 world generator's game canyon carves ({@link Carvers1165}). 1.17 rewrote the game's canyon for its configuration; this is 1.16's, from its
 * bytecode: one canyon from a random point of the start chunk, its width per height step in {@code rs} (1.16's {@code field_202536_i}).
 */
public class CanyonWorldCarver1165 extends WorldCarver1165 {
    /** Of each thread: one carver object carves several chunks at once here, 1.16 carved one after the other. */
    private final ThreadLocal<float[]> rs = ThreadLocal.withInitial(() -> new float[1024]);

    public CanyonWorldCarver1165(Codec<?> legacyCodec) {
        super(legacyCodec, 256);
    }

    /** 1.16's {@code isStartChunk}: the configuration's probability. */
    @Override
    public boolean isStartChunk(Random random, int chunkX, int chunkZ, CarverConfiguration config) {
        return random.nextFloat() <= config.probability;
    }

    /** 1.16's {@code carve}: one canyon. */
    @Override
    public boolean carve(ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel, int chunkX, int chunkZ, int originChunkX,
            int originChunkZ, BitSet carvingMask, CarverConfiguration config) {
        int range = (getRange() * 2 - 1) * 16;
        double x = chunkX * 16 + random.nextInt(16);
        double y = random.nextInt(random.nextInt(40) + 8) + 20;
        double z = chunkZ * 16 + random.nextInt(16);
        float yaw = random.nextFloat() * ((float) Math.PI * 2F);
        float pitch = (random.nextFloat() - 0.5F) * 2.0F / 8.0F;
        float thickness = (random.nextFloat() * 2.0F + random.nextFloat()) * 2.0F;
        int length = range - random.nextInt(range / 4);
        genCanyon(chunk, biomes, random.nextLong(), seaLevel, originChunkX, originChunkZ, x, y, z, thickness, yaw, pitch, 0, length, 3.0, carvingMask);
        return true;
    }

    private void genCanyon(ChunkAccess chunk, Function<BlockPos, Biome> biomes, long seed, int seaLevel, int chunkX, int chunkZ, double x, double y,
            double z, float thickness, float yaw, float pitch, int step, int end, double yScale, BitSet carvingMask) {
        Random random = new Random(seed);
        float width = 1.0F;
        float[] rs = this.rs.get();
        for (int i = 0; i < 256; i++) {
            if (i == 0 || random.nextInt(3) == 0) width = 1.0F + random.nextFloat() * random.nextFloat();
            rs[i] = width * width;
        }
        float yawChange = 0.0F;
        float pitchChange = 0.0F;
        for (int s = step; s < end; s++) {
            double horizontal = 1.5 + Mth.sin(s * (float) Math.PI / end) * thickness;
            double vertical = horizontal * yScale;
            horizontal *= random.nextFloat() * 0.25 + 0.75;
            vertical *= random.nextFloat() * 0.25 + 0.75;
            float cos = Mth.cos(pitch);
            float sin = Mth.sin(pitch);
            x += Mth.cos(yaw) * cos;
            y += sin;
            z += Mth.sin(yaw) * cos;
            pitch *= 0.7F;
            pitch += pitchChange * 0.05F;
            yaw += yawChange * 0.05F;
            pitchChange *= 0.8F;
            yawChange *= 0.5F;
            pitchChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
            yawChange += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
            if (random.nextInt(4) == 0) continue;
            if (!canReach(chunkX, chunkZ, x, z, s, end, thickness)) return;
            sphere(chunk, biomes, seed, seaLevel, chunkX, chunkZ, x, y, z, horizontal, vertical, carvingMask);
        }
    }

    /** 1.16's {@code canReach(...)}: whether the rest of the canyon can still reach the carved chunk. */
    protected boolean canReach(int chunkX, int chunkZ, double x, double z, int step, int end, float thickness) {
        double dx = x - (chunkX * 16 + 8);
        double dz = z - (chunkZ * 16 + 8);
        double left = end - step;
        double reach = thickness + 2.0F + 16.0F;
        return dx * dx + dz * dz - left * left <= reach * reach;
    }

    /** 1.16's canyon {@code skip}: the ellipsoid, wider where {@code rs} says at that height. */
    @Override
    protected boolean skip(double dx, double dy, double dz, int y) {
        return (dx * dx + dz * dz) * rs.get()[y - 1] + dy * dy / 6.0 >= 1.0;
    }
}
