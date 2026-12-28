package org.kylebeep.legacyconnector.v1_7_10.adapter;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;

/**
 * {@code World.setBlock} of 1.7.10 with the block that stands there already and another metadata. {@code Chunk.func_150807_a} wrote the block and the
 * metadata, then called {@code breakBlock} with the old metadata, asked the tile entity whether it is to be replaced, and, when the block still stood there,
 * called {@code onBlockAdded}: it did not ask whether the block is another one. The game now does, as 1.12.2 did, and a {@code setBlockMetadataWithNotify}
 * looks the same to the block, so the write says here which of the two it is.
 * <p>
 * Only for mods written for 1.7.10. The older versions hosted on the same classes are left as they were: their whole method was not read.
 * <p>
 * Not while a chunk is generated, although 1.7.10 made no difference there: a generator writes into a region, not into the level, so {@link #begin} sees no
 * {@link ServerLevel}, and the block is neither broken nor added. On purpose: what a block does then reaches past the region.
 */
public final class SetAgain1710 {
    private static final ThreadLocal<SetAgain1710> NOW = new ThreadLocal<>();

    private final Level level;
    private final BlockPos pos;
    private final BlockState next;
    private final SetAgain1710 outer;
    private boolean broken, breaking, added;

    private SetAgain1710(Level level, BlockPos pos, BlockState next, SetAgain1710 outer) {
        this.level = level;
        this.pos = pos;
        this.next = next;
        this.outer = outer;
    }

    /** Before the write: the mark of a block set again, to be given to {@link #end}; null for every other write. */
    public static SetAgain1710 begin(LevelAccessor access, BlockPos pos, BlockState next) {
        if (!(access instanceof ServerLevel level) || !(next.getBlock() instanceof LegacyBlockAdapter host) || host.mcc$core() == null) return null;
        BlockState now = level.getBlockState(pos);
        if (now == next || !LegacyBlockCore.sameFamily(now.getBlock(), next.getBlock()) || LegacyBlockCore.metaOf(now) == LegacyBlockCore.metaOf(next)) return null;
        String version = LegacyCallers.writtenFor(host.legacy().getClass());
        if (!version.isEmpty() && !version.equals("1.7.10")) return null;
        var mark = new SetAgain1710(level, pos.immutable(), next, NOW.get());
        NOW.set(mark);
        return mark;
    }

    /** After the write. While block snapshots are captured the game does not call {@code onPlace}; 1.7.10 called {@code onBlockAdded} then, too. */
    public static void end(SetAgain1710 mark) {
        if (mark == null) return;
        try {
            if (mark.broken && !mark.added && mark.level.captureBlockSnapshots && mark.level.getBlockState(mark.pos) == mark.next) {
                mark.added = true;
                ((LegacyBlockAdapter) mark.next.getBlock()).mcc$core().setAgainAdded(mark.level, mark.pos);
            }
        } finally {
            if (mark.outer == null) NOW.remove();
            else NOW.set(mark.outer);
        }
    }

    private static SetAgain1710 at(Level level, BlockPos pos) {
        SetAgain1710 mark = NOW.get();
        return mark != null && mark.level == level && mark.pos.equals(pos) ? mark : null;
    }

    /** Whether the write about to happen is the block set again (not a metadata change made inside {@code breakBlock}). */
    static boolean due(Level level, BlockPos pos, BlockState next) {
        SetAgain1710 mark = at(level, pos);
        return mark != null && !mark.broken && next == mark.next;
    }

    /** From {@code onRemove}: runs {@code breaks} when this is the write's own change, not a metadata change made inside {@code breakBlock}. */
    static void removed(Level level, BlockPos pos, BlockState newState, Runnable breaks) {
        SetAgain1710 mark = at(level, pos);
        if (mark == null || mark.broken || newState != mark.next) return;
        mark.broken = mark.breaking = true;
        try {
            breaks.run();
            // a block that wrote to its own place while it broke: 1.7.10 wrote the new metadata once more when the block was still there
            BlockState left = level.getBlockState(pos);
            if (left != newState && LegacyBlockCore.sameFamily(left.getBlock(), newState.getBlock())) level.setBlock(pos, newState, Block.UPDATE_KNOWN_SHAPE);
        } finally {
            mark.breaking = false;
        }
    }

    /**
     * After the {@code breakBlock} of a block that another one replaces. It may have written metadata to its place, which is the new block's by then (a
     * redstone wire that works its power out again as it goes); {@code Chunk.func_150807_a} wrote the new block's own once more when that still stood there.
     */
    static void metadataAgain(Level level, BlockPos pos, BlockState newState, Class<?> broken) {
        if (level.isClientSide() || newState.isAir()) return;
        BlockState left = level.getBlockState(pos);
        if (left == newState || BlockBridge.legacyBlock(left) != BlockBridge.legacyBlock(newState) || BlockBridge.legacyMeta(left) == BlockBridge.legacyMeta(newState)) return;
        String version = LegacyCallers.writtenFor(broken);
        if (version.isEmpty() || version.equals("1.7.10")) level.setBlock(pos, newState, Block.UPDATE_KNOWN_SHAPE);
    }

    /** From {@code onPlace}: whether this is the write's own change, whose {@code onBlockAdded} is due. True once. */
    static boolean placed(Level level, BlockPos pos, BlockState state) {
        SetAgain1710 mark = at(level, pos);
        if (mark == null || !mark.broken || mark.breaking || mark.added || state != mark.next) return false;
        return mark.added = true;
    }
}
