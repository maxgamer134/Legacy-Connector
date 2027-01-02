package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/**
 * An old mod's write of air where air stands, which changed nothing and answered false up to 1.12 at once ({@code Chunk.func_150807_a}), whatever its
 * flags; no neighbour was told. The write's way here asks a dozen rules first, and a mod that clears a volume writes mostly that: a meteorite's crater
 * is cleared up to the build limit.
 */
public final class AirOverAir {
    private AirOverAir() {}

    /**
     * What such a write answers, or null where it goes its usual way: another block, a chunk that is not ready, another thread, or a block entity or the
     * note of one at the place. A block that still waits to be placed there stood there in the old game, so the air takes it away and answers true.
     */
    public static Boolean answer(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.getServer().isSameThread()) return null;
        var chunk = ReadyChunks.now(level, pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !chunk.getBlockState(pos).isAir()) return null;
        if (chunk.getBlockEntities().containsKey(pos) || chunk.getBlockEntityNbt(pos) != null) return null;
        if (!DeferredGenWrites.waitsFor(level, pos.getX() >> 4, pos.getZ() >> 4)) return Boolean.FALSE;
        BlockState held = DeferredGenWrites.pendingState(level, pos);
        DeferredGenWrites.overwritten(level, pos);
        return held != null && !held.isAir();
    }
}
