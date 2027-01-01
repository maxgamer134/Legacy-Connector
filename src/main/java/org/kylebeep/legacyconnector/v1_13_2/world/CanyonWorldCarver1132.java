package org.kylebeep.legacyconnector.v1_13_2.world;

import java.util.BitSet;
import java.util.Random;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;

/** 1.13.2's {@code CanyonWorldCarver}: ravines, over the world; its random numbers, shapes and heights as read in its bytecode. */
public class CanyonWorldCarver1132 extends WorldCarver1132<ProbabilityFeatureConfiguration> {
    /** The width of each layer of the running ravine; per thread, since 1.21.1 carves chunks side by side with one carver. */
    private final ThreadLocal<float[]> widths = ThreadLocal.withInitial(() -> new float[1024]);

    @Override
    public boolean func_212246_a(BlockGetter level, Random random, int chunkX, int chunkZ, ProbabilityFeatureConfiguration config) {
        return random.nextFloat() <= config.probability;
    }

    @Override
    public boolean func_202522_a(LevelAccessor level, Random random, int chunkX, int chunkZ, int originalX, int originalZ, BitSet mask,
            ProbabilityFeatureConfiguration config) {
        int range = (func_202520_b() * 2 - 1) * 16;
        double x = chunkX * 16 + random.nextInt(16);
        double y = random.nextInt(random.nextInt(40) + 8) + 20;
        double z = chunkZ * 16 + random.nextInt(16);
        float yaw = random.nextFloat() * (float) (Math.PI * 2);
        float pitch = (random.nextFloat() - 0.5F) * 2.0F / 8.0F;
        float width = (random.nextFloat() * 2.0F + random.nextFloat()) * 2.0F;
        int length = range - random.nextInt(range / 4);
        canyon(level, random.nextLong(), originalX, originalZ, x, y, z, width, yaw, pitch, length, mask);
        return true;
    }

    /** 1.13.2's private {@code func_202535_a}, which only its own carve called, always from step 0 with the height ratio 3. */
    private void canyon(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, float width, float yaw, float pitch, int steps,
            BitSet mask) {
        Random random = new Random(seed);
        float[] layers = widths.get();
        float layer = 1.0F;
        for (int i = 0; i < 256; i++) {
            if (i == 0 || random.nextInt(3) == 0) layer = 1.0F + random.nextFloat() * random.nextFloat();
            layers[i] = layer * layer;
        }
        float yawTurn = 0.0F;
        float pitchTurn = 0.0F;
        for (int i = 0; i < steps; i++) {
            double horizontal = 1.5 + Mth.sin(i * (float) Math.PI / steps) * width;
            double vertical = horizontal * 3.0;
            horizontal *= random.nextFloat() * 0.25 + 0.75;
            vertical *= random.nextFloat() * 0.25 + 0.75;
            float flat = Mth.cos(pitch);
            x += Mth.cos(yaw) * flat;
            y += Mth.sin(pitch);
            z += Mth.sin(yaw) * flat;
            pitch *= 0.7F;
            pitch += pitchTurn * 0.05F;
            yaw += yawTurn * 0.05F;
            pitchTurn *= 0.8F;
            yawTurn *= 0.5F;
            pitchTurn += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2.0F;
            yawTurn += (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4.0F;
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
        if (box == null || func_202524_a(level, chunkX, chunkZ, box.minX(), box.maxX(), box.minY(), box.maxY(), box.minZ(), box.maxZ()) || !box.valid()) return false;
        float[] layers = widths.get();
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
                    double dy = (blockY - 1 + 0.5 - y) / vertical;
                    if ((dx * dx + dz * dz) * layers[blockY - 1] + dy * dy / 6.0 >= 1.0) continue;
                    carved |= take(level, mask, column, worldX, blockY, worldZ, 11, localX | localZ << 4 | blockY << 8);
                }
            }
        }
        return carved;
    }
}
