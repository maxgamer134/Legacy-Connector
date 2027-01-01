package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.flatten.VanillaFlattening;
import org.kylebeep.legacyconnector.core.perf.LegacyStateSlot;

/**
 * Two questions asked at every block old code writes or that goes, answered from a field of the state: mods write thousands of blocks in one tick, and for
 * nearly all of them both answers are no.
 */
final class WrittenKinds {
    private WrittenKinds() {}

    private static final int JOINS_KNOWN = 1, JOINS = 2, STANDS_IN_KNOWN = 4, STANDS_IN = 8;

    /** Whether the state keeps what the old games drew from the blocks beside it ({@link NeighbourUpdates#drawn}). */
    static boolean joins(BlockState state) {
        if (!((Object) state instanceof LegacyStateSlot slot)) return joins(state.getBlock());
        int kinds = slot.legacyconnector$writtenKinds();
        if ((kinds & JOINS_KNOWN) == 0) slot.legacyconnector$setWrittenKinds(kinds |= JOINS_KNOWN | (joins(state.getBlock()) ? JOINS : 0));
        return (kinds & JOINS) != 0;
    }

    private static boolean joins(Block block) {
        return block instanceof net.minecraft.world.level.block.CrossCollisionBlock || block instanceof net.minecraft.world.level.block.WallBlock
                || block instanceof net.minecraft.world.level.block.StairBlock || block instanceof net.minecraft.world.level.block.FenceGateBlock
                || block instanceof net.minecraft.world.level.block.RedStoneWireBlock || block instanceof net.minecraft.world.level.block.TripWireBlock
                || block instanceof net.minecraft.world.level.block.ChorusPlantBlock || block instanceof net.minecraft.world.level.block.SnowyDirtBlock;
    }

    /** Whether old code reads the block as another one of today ({@link VanillaFlattening#standIn}). No while nothing old has read a block yet. */
    static boolean standsIn(BlockState state) {
        if (!((Object) state instanceof LegacyStateSlot slot)) return VanillaFlattening.built() && VanillaFlattening.standIn(state.getBlock()) != null;
        int kinds = slot.legacyconnector$writtenKinds();
        if ((kinds & STANDS_IN_KNOWN) == 0) {
            if (!VanillaFlattening.built()) return false;
            slot.legacyconnector$setWrittenKinds(kinds |= STANDS_IN_KNOWN | (VanillaFlattening.standIn(state.getBlock()) != null ? STANDS_IN : 0));
        }
        return (kinds & STANDS_IN) != 0;
    }
}
