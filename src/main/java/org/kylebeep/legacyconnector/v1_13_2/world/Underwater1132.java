package org.kylebeep.legacyconnector.v1_13_2.world;

import com.google.common.collect.ImmutableSet;
import java.util.BitSet;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;

/** What 1.13.2's two carvers below the sea did with a block: magma and obsidian at y 10, lava below, water above. Read in their bytecode. */
final class Underwater1132 {
    private Underwater1132() {}

    /** The blocks they take; packed ice only the cave. Deepslate and tuff as in {@link WorldCarver1132}. */
    static Set<Block> blocks(boolean cave) {
        ImmutableSet.Builder<Block> blocks = ImmutableSet.builder();
        blocks.add(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL, Blocks.GRASS_BLOCK,
                Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.MAGENTA_TERRACOTTA, Blocks.LIGHT_BLUE_TERRACOTTA,
                Blocks.YELLOW_TERRACOTTA, Blocks.LIME_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.GRAY_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA,
                Blocks.CYAN_TERRACOTTA, Blocks.PURPLE_TERRACOTTA, Blocks.BLUE_TERRACOTTA, Blocks.BROWN_TERRACOTTA, Blocks.GREEN_TERRACOTTA,
                Blocks.RED_TERRACOTTA, Blocks.BLACK_TERRACOTTA, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.MYCELIUM, Blocks.SNOW, Blocks.SAND,
                Blocks.GRAVEL, Blocks.WATER, Blocks.LAVA, Blocks.OBSIDIAN, Blocks.AIR, Blocks.CAVE_AIR, Blocks.DEEPSLATE, Blocks.TUFF);
        if (cave) blocks.add(Blocks.PACKED_ICE);
        return blocks.build();
    }

    /** One block inside the shape. Answers whether it counts as carved (lava does not). */
    static boolean take(WorldCarver1132<?> carver, LevelAccessor level, BitSet mask, Random random, int localX, int y, int localZ, int chunkX, int chunkZ) {
        int index = localX | localZ << 4 | y << 8;
        if (mask.get(index)) return false;
        mask.set(index);
        BlockPos pos = new BlockPos(localX + chunkX * 16, y, localZ + chunkZ * 16);
        if (!carver.func_202519_b(level.getBlockState(pos))) return false;
        if (y < 10) {
            level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2);
            return false;
        }
        if (y == 10) {
            if (random.nextFloat() < 0.25) {
                level.setBlock(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
                level.scheduleTick(pos, Blocks.MAGMA_BLOCK, 0);
            } else {
                level.setBlock(pos, Blocks.OBSIDIAN.defaultBlockState(), 2);
            }
            return true;
        }
        BlockPos water = pos;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos beside = pos.relative(side);
            // the chunk beside has no land yet in 1.21.1 and may not be written: only this chunk's blocks are asked
            if (beside.getX() >> 4 != chunkX || beside.getZ() >> 4 != chunkZ || !level.getBlockState(beside).isAir()) continue;
            water = beside; // the original wrote the water into the open neighbour, whose place its position held by then
            level.scheduleTick(beside, Fluids.WATER, 0);
            break;
        }
        level.setBlock(water, Blocks.WATER.defaultBlockState(), 2);
        return true;
    }
}
