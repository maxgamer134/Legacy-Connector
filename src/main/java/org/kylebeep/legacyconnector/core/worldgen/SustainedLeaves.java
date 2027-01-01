package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * Up to 1.12.2 a leaf of the game asked the blocks around it {@code canSustainLeaves}, and a mod's block that is no log (a living trunk, a hive) could say
 * yes. The game's leaves count the distance to a block of the tag {@code logs} now; an old mod's block that says yes counts like one. Where the game itself
 * sees a log nothing is asked, and how far the leaves reach is the present game's.
 */
public final class SustainedLeaves {
    private SustainedLeaves() {}

    /** The distance from {@code state} at {@code pos} to the nearest log, when the game says {@code distance}. */
    public static int distance(LevelAccessor level, BlockPos pos, BlockState state, int distance) {
        if (distance == 0) return 0;
        var block = state.getBlock();
        if (!(block instanceof LegacyBlockAdapter) && !(block instanceof Legacy1122Block)) return distance;
        try {
            return (block instanceof Legacy1122Block ? sustains1122(level, pos, state) : sustains1710(level, pos, state)) ? 0 : distance;
        } catch (RuntimeException | LinkageError e) {
            return org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("canSustainLeaves", block, e, distance);
        }
    }

    private static boolean sustains1710(LevelAccessor level, BlockPos at, BlockState modern) {
        var block = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(modern);
        return block != null && block.canSustainLeaves(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level), at.getX(), at.getY(), at.getZ());
    }

    private static boolean sustains1122(LevelAccessor level, BlockPos at, BlockState modern) {
        var state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(modern);
        return state != null && state.getBlock().canSustainLeaves(state, org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level),
                new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ()));
    }
}
