package org.kylebeep.legacyconnector.core;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.mixin.LevelChunkTickerAccess;

/**
 * Block entities whose ticking an old mod stopped by taking them off the old games' list of ticked ones. They stay in their chunk, and placing one again, or a
 * reload of the chunk, ends it. 1.21.1 ticks through the chunk's tickers: the chunk drops the ticker at the position, and {@link #allowed} keeps a block
 * state change from giving it a new one, which 1.21.1 does ({@code LevelChunk.setBlockState} calls {@code updateBlockEntityTicker}) and the old games did not.
 */
public final class StoppedTickers {
    private StoppedTickers() {}

    private static final Set<BlockEntity> STOPPED = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private static boolean stands(Level level, BlockEntity be) {
        BlockPos pos = be.getBlockPos();
        return level != null && !be.isRemoved() && level.isLoaded(pos) && level.getBlockEntity(pos) == be;
    }

    public static void stop(BlockEntity be) {
        Level level = be.getLevel();
        if (!stands(level, be)) return;
        STOPPED.add(be);
        if (level.getChunkAt(be.getBlockPos()) instanceof LevelChunkTickerAccess chunk) chunk.legacyconnector$removeBlockEntityTicker(be.getBlockPos());
    }

    /** It ticks again; false when it was not stopped, or does not stand in the level. */
    public static boolean resume(Level level, BlockEntity be) {
        if (!STOPPED.remove(be) || !stands(level, be)) return false;
        level.getChunkAt(be.getBlockPos()).updateBlockEntityTicker(be);
        return true;
    }

    /** It was placed in a chunk. */
    public static void placed(BlockEntity be) {
        if (!STOPPED.isEmpty()) STOPPED.remove(be);
    }

    /** Whether the chunk may give it a ticker. */
    public static boolean allowed(BlockEntity be) {
        return STOPPED.isEmpty() || !STOPPED.contains(be);
    }
}
