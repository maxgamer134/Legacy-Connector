package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Still water and lava a 1.7.10 mod places. {@code BlockDynamicLiquid.onBlockAdded} scheduled the liquid's first update; {@code BlockStaticLiquid} has none of
 * its own, {@code BlockLiquid.onBlockAdded} only lets lava harden, and the liquid moves when a neighbour changes. The game has one block for both and
 * schedules the update for each, so a still pool without a wall ran out.
 */
public final class StillLiquids1710 {
    private StillLiquids1710() {}

    /** The liquid this thread is writing; {@code outer}: the one whose write led to it. */
    private record Placing(BlockPos pos, boolean still, Placing outer) {}

    private static final ThreadLocal<Placing> PLACING = new ThreadLocal<>();

    /** Whether {@code block}, written as {@code state}, is a liquid; a call of {@link #placed} has to follow then. Null: a metadata change, which adds no block. */
    public static boolean placing(BlockPos pos, Block block, BlockState state) {
        if (!(state.getBlock() instanceof LiquidBlock)) return false;
        PLACING.set(new Placing(pos.immutable(), block == null || block == Blocks.water || block == Blocks.lava, PLACING.get()));
        return true;
    }

    public static void placed() {
        Placing outer = PLACING.get().outer();
        if (outer == null) PLACING.remove();
        else PLACING.set(outer);
    }

    /** Whether the liquid being added at {@code pos} is still and stays so; asked where the game schedules a new liquid's first update. */
    public static boolean settled(BlockPos pos) {
        for (Placing p = PLACING.get(); p != null; p = p.outer()) if (p.pos().equals(pos)) return p.still();
        return false;
    }
}
