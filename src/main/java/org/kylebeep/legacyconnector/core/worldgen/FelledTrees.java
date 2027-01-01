package org.kylebeep.legacyconnector.core.worldgen;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/**
 * An old log that went told every leaf within four blocks to look for another log ({@code BlockLog.breakBlock}: {@code isLeaves}, then
 * {@code beginLeavesDecay}), an old leaf those next to it ({@code BlockLeaves.breakBlock}). The game's own logs and leaves tell nobody, their leaves count
 * the distance; so the old mods' leaves around one are told here. A mod's own log or leaf does it in its own {@code breakBlock}.
 */
public final class FelledTrees {
    private FelledTrees() {}

    /** {@code before} went from {@code pos}, where {@code now} is asked for. */
    public static void gone(Level level, BlockPos pos, BlockState before, BlockState now) {
        if (level.isClientSide || before.getBlock() == now.getBlock() || before.getBlock() instanceof LegacyBlockAdapter || before.getBlock() instanceof Legacy1122Block) return;
        if (before.is(BlockTags.LOGS)) tell(level, pos, 4, 5);
        else if (before.is(BlockTags.LEAVES)) tell(level, pos, 1, 2);
    }

    private static void tell(Level level, BlockPos pos, int range, int loaded) {
        if (!level.hasChunksAt(pos.offset(-loaded, -loaded, -loaded), pos.offset(loaded, loaded, loaded))) return;
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-range, -range, -range), pos.offset(range, range, range))) {
            BlockState state = level.getBlockState(at);
            Consumer<BlockPos> told = state.getBlock() instanceof Legacy1122Block ? p -> tell1122(level, p, state)
                    : state.getBlock() instanceof LegacyBlockAdapter ? p -> tell1710(level, p, state) : null;
            if (told == null) continue;
            try {
                told.accept(at.immutable());
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("beginLeavesDecay", state.getBlock(), e, null);
            }
        }
    }

    private static void tell1122(Level level, BlockPos at, BlockState modern) {
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
        var pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(at.getX(), at.getY(), at.getZ());
        var state = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(modern);
        if (state != null && state.getBlock().isLeaves(state, world, pos)) state.getBlock().beginLeavesDecay(state, world, pos);
    }

    private static void tell1710(Level level, BlockPos at, BlockState modern) {
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var block = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(modern);
        if (block != null && block.isLeaves(world, at.getX(), at.getY(), at.getZ())) block.beginLeavesDecay(world, at.getX(), at.getY(), at.getZ());
    }
}
