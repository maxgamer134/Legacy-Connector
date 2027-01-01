package org.kylebeep.legacyconnector.v1_13_2.world;

import java.util.BitSet;
import java.util.Random;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;

/** 1.13.2's {@code CaveWorldCarver}: caves of a round room and tunnels, over the world; its random numbers, shapes and heights as read in its bytecode. */
public class CaveWorldCarver1132 extends WorldCarver1132<ProbabilityFeatureConfiguration> {
    @Override
    public boolean func_212246_a(BlockGetter level, Random random, int chunkX, int chunkZ, ProbabilityFeatureConfiguration config) {
        return random.nextFloat() <= config.probability;
    }

    @Override
    public boolean func_202522_a(LevelAccessor level, Random random, int chunkX, int chunkZ, int originalX, int originalZ, BitSet mask,
            ProbabilityFeatureConfiguration config) {
        int range = (func_202520_b() * 2 - 1) * 16;
        int caves = random.nextInt(random.nextInt(random.nextInt(15) + 1) + 1);
        for (int i = 0; i < caves; i++) {
            double x = chunkX * 16 + random.nextInt(16);
            double y = random.nextInt(random.nextInt(120) + 8);
            double z = chunkZ * 16 + random.nextInt(16);
            int tunnels = 1;
            if (random.nextInt(4) == 0) {
                float width = 1.0F + random.nextFloat() * 6.0F;
                func_203627_a(level, random.nextLong(), originalX, originalZ, x, y, z, width, 0.5, mask);
                tunnels += random.nextInt(4);
            }
            for (int j = 0; j < tunnels; j++) {
                float yaw = random.nextFloat() * (float) (Math.PI * 2);
                float pitch = (random.nextFloat() - 0.5F) / 4.0F;
                float width = random.nextFloat() * 2.0F + random.nextFloat();
                if (random.nextInt(10) == 0) width *= random.nextFloat() * random.nextFloat() * 3.0F + 1.0F;
                int length = range - random.nextInt(range / 4);
                func_202533_a(level, random.nextLong(), originalX, originalZ, x, y, z, width, yaw, pitch, 0, length, 1.0, mask);
            }
        }
        return true;
    }

    /** A round room. */
    protected void func_203627_a(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, float width, double heightRatio,
            BitSet mask) {
        double horizontal = 1.5 + Mth.sin((float) (Math.PI / 2)) * width;
        func_202516_a(level, seed, chunkX, chunkZ, x + 1.0, y, z, horizontal, horizontal * heightRatio, mask);
    }

    /** A tunnel from {@code step} to {@code steps}, which may split in two once. */
    protected void func_202533_a(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, float width, float yaw, float pitch,
            int step, int steps, double heightRatio, BitSet mask) {
        Random random = new Random(seed);
        int split = random.nextInt(steps / 2) + steps / 4;
        boolean steep = random.nextInt(6) == 0;
        float yawTurn = 0.0F;
        float pitchTurn = 0.0F;
        for (int i = step; i < steps; i++) {
            double horizontal = 1.5 + Mth.sin((float) Math.PI * i / steps) * width;
            double vertical = horizontal * heightRatio;
            float flat = Mth.cos(pitch);
            x += Mth.cos(yaw) * flat;
            y += Mth.sin(pitch);
            z += Mth.sin(yaw) * flat;
            pitch *= steep ? 0.92F : 0.7F;
            pitch += pitchTurn * 0.1F;
            yaw += yawTurn * 0.1F;
            pitchTurn *= 0.9F;
            yawTurn *= 0.75F;
            pitchTurn += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
            yawTurn += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
            if (i == split && width > 1.0F) {
                func_202533_a(level, random.nextLong(), chunkX, chunkZ, x, y, z, random.nextFloat() * 0.5F + 0.5F, yaw - (float) (Math.PI / 2),
                        pitch / 3.0F, i, steps, 1.0, mask);
                func_202533_a(level, random.nextLong(), chunkX, chunkZ, x, y, z, random.nextFloat() * 0.5F + 0.5F, yaw + (float) (Math.PI / 2),
                        pitch / 3.0F, i, steps, 1.0, mask);
                return;
            }
            if (random.nextInt(4) != 0) {
                if (!func_202515_a(chunkX, chunkZ, x, z, i, steps, width)) return;
                func_202516_a(level, seed, chunkX, chunkZ, x, y, z, horizontal, vertical, mask);
            }
        }
    }

    @Override
    protected boolean func_202516_a(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, double horizontal, double vertical,
            BitSet mask) {
        Box box = Box.of(chunkX, chunkZ, x, y, z, horizontal, vertical, 248);
        if (box == null || func_202524_a(level, chunkX, chunkZ, box.minX(), box.maxX(), box.minY(), box.maxY(), box.minZ(), box.maxZ())) return false;
        boolean carved = false;
        for (int localX = box.minX(); localX < box.maxX(); localX++) {
            int worldX = localX + chunkX * 16;
            double dx = (worldX + 0.5 - x) / horizontal;
            for (int localZ = box.minZ(); localZ < box.maxZ(); localZ++) {
                int worldZ = localZ + chunkZ * 16;
                double dz = (worldZ + 0.5 - z) / horizontal;
                if (dx * dx + dz * dz >= 1.0) continue;
                Column column = new Column();
                for (int blockY = box.maxY(); blockY > box.minY(); blockY--) {
                    double dy = (blockY - 0.5 - y) / vertical;
                    if (dy <= -0.7 || dx * dx + dy * dy + dz * dz >= 1.0) continue;
                    carved |= take(level, mask, column, worldX, blockY, worldZ, 11, localX | localZ << 4 | blockY << 8);
                }
            }
        }
        return carved;
    }
}
