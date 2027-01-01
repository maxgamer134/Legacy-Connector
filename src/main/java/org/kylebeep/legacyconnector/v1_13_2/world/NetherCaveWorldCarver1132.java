package org.kylebeep.legacyconnector.v1_13_2.world;

import com.google.common.collect.ImmutableSet;
import java.util.BitSet;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.configurations.ProbabilityFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/** 1.13.2's {@code NetherCaveWorldCarver}: wider caves up to y 120, lava up to y 31, no surface; as read in its bytecode. */
public class NetherCaveWorldCarver1132 extends CaveWorldCarver1132 {
    public NetherCaveWorldCarver1132() {
        field_202531_g = ImmutableSet.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
                Blocks.GRASS_BLOCK, Blocks.NETHERRACK);
        field_204634_f = ImmutableSet.of(Fluids.LAVA, Fluids.WATER);
    }

    @Override
    public boolean func_202522_a(LevelAccessor level, Random random, int chunkX, int chunkZ, int originalX, int originalZ, BitSet mask,
            ProbabilityFeatureConfiguration config) {
        int range = (func_202520_b() * 2 - 1) * 16;
        int caves = random.nextInt(random.nextInt(random.nextInt(10) + 1) + 1);
        for (int i = 0; i < caves; i++) {
            double x = chunkX * 16 + random.nextInt(16);
            double y = random.nextInt(128);
            double z = chunkZ * 16 + random.nextInt(16);
            int tunnels = 1;
            if (random.nextInt(4) == 0) {
                float width = 1.0F + random.nextFloat() * 6.0F;
                func_203627_a(level, random.nextLong(), originalX, originalZ, x, y, z, width, 0.5, mask);
                tunnels += random.nextInt(4);
            }
            for (int j = 0; j < tunnels; j++) {
                float yaw = random.nextFloat() * (float) (Math.PI * 2);
                float pitch = (random.nextFloat() - 0.5F) * 2.0F / 8.0F;
                float width = (random.nextFloat() * 2.0F + random.nextFloat()) * 2.0F;
                int length = range - random.nextInt(range / 4);
                func_202533_a(level, random.nextLong(), originalX, originalZ, x, y, z, width, yaw, pitch, 0, length, 5.0, mask);
            }
        }
        return true;
    }

    @Override
    protected boolean func_202516_a(LevelAccessor level, long seed, int chunkX, int chunkZ, double x, double y, double z, double horizontal, double vertical,
            BitSet mask) {
        Box box = Box.of(chunkX, chunkZ, x, y, z, horizontal, vertical, 120);
        if (box == null || func_202524_a(level, chunkX, chunkZ, box.minX(), box.maxX(), box.minY(), box.maxY(), box.minZ(), box.maxZ()) || !box.valid()) return false;
        boolean carved = false;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int localX = box.minX(); localX < box.maxX(); localX++) {
            int worldX = localX + chunkX * 16;
            double dx = (worldX + 0.5 - x) / horizontal;
            for (int localZ = box.minZ(); localZ < box.maxZ(); localZ++) {
                int worldZ = localZ + chunkZ * 16;
                double dz = (worldZ + 0.5 - z) / horizontal;
                for (int blockY = box.maxY(); blockY > box.minY(); blockY--) {
                    double dy = (blockY - 1 + 0.5 - y) / vertical;
                    if (dy <= -0.7 || dx * dx + dy * dy + dz * dz >= 1.0) continue;
                    int index = localX | localZ << 4 | blockY << 8;
                    if (mask.get(index)) continue;
                    mask.set(index);
                    if (!func_202519_b(level.getBlockState(pos.set(worldX, blockY, worldZ)))) continue;
                    level.setBlock(pos, blockY <= 31 ? LAVA.createLegacyBlock() : CAVE_AIR, 2);
                    carved = true;
                }
            }
        }
        return carved;
    }
}
