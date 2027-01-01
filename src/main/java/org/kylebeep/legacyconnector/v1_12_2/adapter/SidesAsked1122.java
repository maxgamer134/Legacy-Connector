package org.kylebeep.legacyconnector.v1_12_2.adapter;

import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StateEdits1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * Forge 1.12.2's {@code Block.doesSideBlockRendering}: {@code Block.shouldSideBeRendered} asked the block beside a face, at its place in the world, whether
 * it hides the face (a frame that shows a full block, a cube that opens). The game compares the two shapes and remembers the answer by state; for a
 * neighbour that overrides the method its own answer counts instead, both ways.
 */
public final class SidesAsked1122 {
    private static volatile boolean any;

    private SidesAsked1122() {}

    /** A block that overrides the method is registered: without one no face asks. */
    static void some() {
        any = true;
    }

    /** Whether the face of {@code state} towards {@code beside} is drawn, or null where that block leaves it to the game. */
    public static Boolean drawn(BlockState state, BlockGetter level, BlockPos pos, Direction face, BlockPos beside) {
        if (StateEdits1122.sides()) {
            Boolean edited = edited(state, level, pos, face, beside);
            if (edited != null) return edited;
        }
        if (!any) return null;
        BlockState neighbour = level.getBlockState(beside);
        if (!(neighbour.getBlock() instanceof Legacy1122Block asked) || asked.mcc$core() == null || !asked.mcc$core().hidesSides()) return null;
        try {
            var access = WorldBridge1122.access(level);
            // the drawn block's own rule comes first and asks the neighbour in the end
            if (state.getBlock() instanceof Legacy1122Block own && own.mcc$core() != null) {
                return own.legacy().shouldSideBeRendered(StatesBridge1122.toLegacy(state), access, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                        EnumFacing.mcc$of(face));
            }
            if (state.skipRendering(neighbour, face)) return false;
            if (!reaches(state, level, pos, face)) return true;
            return !asked.legacy().doesSideBlockRendering(StatesBridge1122.toLegacy(neighbour), access,
                    legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(beside), EnumFacing.mcc$of(face.getOpposite()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("doesSideBlockRendering", asked.legacy(), e, null);
            return null;
        }
    }

    /** The answer of a neighbour whose state a coremod changed, or null where it says what it always said. */
    private static Boolean edited(BlockState state, BlockGetter level, BlockPos pos, Direction face, BlockPos beside) {
        BlockState neighbour = level.getBlockState(beside);
        try {
            Boolean hides = neighbour.isAir() ? null : StateEdits1122.hides(neighbour, level, beside, face.getOpposite());
            if (hides == null) return null;
            if (state.skipRendering(neighbour, face)) return false;
            return !hides || !reaches(state, level, pos, face);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("doesSideBlockRendering", neighbour.getBlock(), e, null);
            return null;
        }
    }

    /** 1.12.2 asked the neighbour only when the block's box ends at that side of its place (the top of a lower slab is always drawn). */
    private static boolean reaches(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
        var shape = state.getShape(level, pos);
        if (shape.isEmpty()) return true;
        return face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? shape.max(face.getAxis()) >= 1.0 : shape.min(face.getAxis()) <= 0.0;
    }
}
