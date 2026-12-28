package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.BitSet;
import java.util.Random;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * 1.16's underwater carving, shared by its underwater cave and canyon carvers (1.16's {@code UnderwaterCaveWorldCarver.carveBlock} static helper, from its
 * bytecode): at y 10 magma one time in four else obsidian, below it lava (not counted as carved), above it water, kept from flowing out sideways into
 * open neighbours of the chunk (1.16 then put the water into that neighbour and left the carved block as it was). The blocks they carve are
 * 1.16's list, with deepslate and tuff where 1.16 had stone.
 */
final class UnderwaterCarving1165 {
    private UnderwaterCarving1165() {
    }

    /** 1.16's underwater carvers' {@code replaceableBlocks}. */
    static Set<Block> replaceable() {
        return new java.util.HashSet<>(java.util.List.of(Blocks.STONE, Blocks.GRANITE, Blocks.DIORITE, Blocks.ANDESITE, Blocks.DIRT, Blocks.COARSE_DIRT,
                Blocks.PODZOL, Blocks.GRASS_BLOCK, Blocks.TERRACOTTA, Blocks.WHITE_TERRACOTTA, Blocks.ORANGE_TERRACOTTA, Blocks.MAGENTA_TERRACOTTA,
                Blocks.LIGHT_BLUE_TERRACOTTA, Blocks.YELLOW_TERRACOTTA, Blocks.LIME_TERRACOTTA, Blocks.PINK_TERRACOTTA, Blocks.GRAY_TERRACOTTA,
                Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.CYAN_TERRACOTTA, Blocks.PURPLE_TERRACOTTA, Blocks.BLUE_TERRACOTTA, Blocks.BROWN_TERRACOTTA,
                Blocks.GREEN_TERRACOTTA, Blocks.RED_TERRACOTTA, Blocks.BLACK_TERRACOTTA, Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.MYCELIUM, Blocks.SNOW,
                Blocks.SAND, Blocks.GRAVEL, Blocks.WATER, Blocks.LAVA, Blocks.OBSIDIAN, Blocks.AIR, Blocks.CAVE_AIR, Blocks.PACKED_ICE,
                Blocks.DEEPSLATE, Blocks.TUFF));
    }

    /**
     * 1.16's {@code carveBlock} of the underwater carvers. 1.16 scheduled a tick for the magma and the water; 1.21.1's carvers mark the position for
     * post-processing instead, which updates it when the chunk is finished.
     */
    static boolean carveBlock(WorldCarver1165 carver, ChunkAccess chunk, BitSet carvingMask, Random random, BlockPos.MutableBlockPos pos, int seaLevel,
            int chunkX, int chunkZ, int x, int z, int localX, int y, int localZ) {
        if (y >= seaLevel || y < 0) return false;
        int index = localX | localZ << 4 | y << 8;
        if (carvingMask.get(index)) return false;
        carvingMask.set(index);
        pos.set(x, y, z);
        BlockState state = chunk.getBlockState(pos);
        if (!carver.canReplaceBlock(state)) return false;
        if (y == 10) {
            if (random.nextFloat() < 0.25) {
                chunk.setBlockState(pos, Blocks.MAGMA_BLOCK.defaultBlockState(), false ? 64 : 0);
                chunk.markPosForPostprocessing(pos);
            } else {
                chunk.setBlockState(pos, Blocks.OBSIDIAN.defaultBlockState(), false ? 64 : 0);
            }
            return true;
        }
        if (y < 10) {
            chunk.setBlockState(pos, Blocks.LAVA.defaultBlockState(), false ? 64 : 0);
            return false;
        }
        boolean flowing = false;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            int nx = x + direction.getStepX();
            int nz = z + direction.getStepZ();
            if (nx >> 4 != chunkX || nz >> 4 != chunkZ || chunk.getBlockState(pos.set(nx, y, nz)).isAir()) {
                // 1.16 put the water where the position stood then: the open neighbour (or the last neighbour looked at), not the carved block
                chunk.setBlockState(pos, Blocks.WATER.defaultBlockState(), false ? 64 : 0);
                chunk.markPosForPostprocessing(pos);
                flowing = true;
                break;
            }
        }
        pos.set(x, y, z);
        if (!flowing) {
            chunk.setBlockState(pos, Blocks.WATER.defaultBlockState(), false ? 64 : 0);
        }
        return true;
    }
}
