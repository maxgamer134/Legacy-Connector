package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Whether the game lets a plant stand where it does. While land is made only what the generation region holds can be asked: a read past it ends in a crash
 * report and an exception. There the answer is no, and the old rule, which has its own way to read far blocks, decides alone.
 */
public final class StandsToday {
    private StandsToday() {}

    /** @param state the plant; null: what stands at the position */
    public static boolean at(Object level, BlockState state, BlockPos pos) {
        if (!(level instanceof LevelReader reader)) return false;
        if (reader instanceof WorldGenRegion && !readable(reader, pos)) return false;
        if (state == null) state = reader.getBlockState(pos);
        // the other plants (cane, cocoa, cactus, vines) look at the blocks beside them, which may be in the next chunk
        if (reader instanceof WorldGenRegion && !(state.getBlock() instanceof BushBlock)) {
            for (Direction side : Direction.Plane.HORIZONTAL) if (!readable(reader, pos.relative(side))) return false;
        }
        return state.canSurvive(reader, pos);
    }

    private static boolean readable(LevelReader level, BlockPos pos) {
        return RegionChunks.readable(level, pos.getX() >> 4, pos.getZ() >> 4);
    }
}
