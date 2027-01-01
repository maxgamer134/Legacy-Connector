package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.level.LevelAccessor;

/**
 * The local difficulty of a place as the old games answered it. 1.7.10 ({@code World.func_147473_B}) and 1.12.2 ({@code World.getDifficultyForLocation}) ask
 * first whether the chunk is there, and without it leave out its time and the moon. A generation region of today throws for a chunk it does not hold,
 * and a generator may set up a mob before it gives it its place: it then stands at 0, 0, 0.
 */
public final class LocalDifficulty {
    private LocalDifficulty() {}

    public static DifficultyInstance at(LevelAccessor level, BlockPos pos) {
        if (level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4)) return level.getCurrentDifficultyAt(pos);
        return new DifficultyInstance(level.getDifficulty(), level.dayTime(), 0L, 0.0F);
    }
}
