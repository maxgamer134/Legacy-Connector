package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12.2 had two blocks for each liquid: {@code flowing_water} while it moves and {@code water} once it has settled. {@code BlockStaticLiquid.updateLiquid}
 * put the first in place of the second together with a scheduled update, and the update that finds nothing to do put the second back. The game has one block
 * today and the same scheduled update, so a liquid that waits for one reads as the moving block.
 */
public final class MovingLiquids1122 {
    private MovingLiquids1122() {}

    /**
     * A liquid legacy code is putting into the world. A moving one has no update scheduled yet while the game and the mods are told of the block; a still
     * one gets none: {@code BlockLiquid.onBlockAdded} only lets lava harden, and {@code BlockStaticLiquid} moves when a neighbour changes.
     */
    private record Placing(BlockPos pos, boolean still, Placing outer) {}

    private static final ThreadLocal<Placing> PLACING = new ThreadLocal<>();

    /** Whether {@code state} is such a liquid; a call of {@link #placed} has to follow then. */
    public static boolean placing(BlockPos pos, IBlockState state) {
        if (state == null) return false;
        var block = state.getBlock();
        boolean still = block == Blocks.WATER || block == Blocks.LAVA;
        if (!still && block != Blocks.FLOWING_WATER && block != Blocks.FLOWING_LAVA) return false;
        PLACING.set(new Placing(pos.immutable(), still, PLACING.get()));
        return true;
    }

    /** Whether the liquid that is being added at {@code pos} is still and stays so; asked where the game schedules a new liquid's first update. */
    public static boolean settled(BlockPos pos) {
        for (Placing p = PLACING.get(); p != null; p = p.outer()) if (p.pos().equals(pos)) return p.still();
        return false;
    }

    public static void placed() {
        Placing outer = PLACING.get().outer();
        if (outer == null) PLACING.remove();
        else PLACING.set(outer);
    }

    /** What legacy code reads for the liquid {@code read}, which is {@code still} when it has settled. */
    public static IBlockState at(LevelAccessor level, BlockPos pos, BlockState read, IBlockState still) {
        boolean water = still.getBlock() == Blocks.WATER;
        if (!water && still.getBlock() != Blocks.LAVA || !moves(level, pos, read)) return still;
        return (water ? Blocks.FLOWING_WATER : Blocks.FLOWING_LAVA).getDefaultState().withProperty(BlockLiquid.LEVEL, still.getValue(BlockLiquid.LEVEL));
    }

    private static boolean moves(LevelAccessor level, BlockPos pos, BlockState read) {
        for (Placing p = PLACING.get(); p != null; p = p.outer()) if (p.pos().equals(pos) && !p.still()) return true;
        // the updates belong to the server's thread
        if (!(level instanceof ServerLevel server) || server.getServer() == null || !server.getServer().isSameThread()) return false;
        var updates = server.getFluidTicks();
        return updates != null && updates.hasScheduledTick(pos, read.getFluidState().getType());
    }
}
