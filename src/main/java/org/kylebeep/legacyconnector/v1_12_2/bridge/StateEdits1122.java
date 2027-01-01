package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.lang.reflect.Method;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockStateContainer.StateImplementation;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * What coremods put into 1.12.2's block state class ({@code BlockStateContainer.StateImplementation}): that a block is no opaque cube, hides no face beside
 * it, takes its neighbours' light or darkens no corner, because the mod draws it in another shape. The loader copies such code into the shim's class
 * ({@code CoremodMethodEnds}); the modern game, which draws the chunks, asks its own states. So a block whose state now answers otherwise than the block itself
 * is given that answer here, for drawing only. Every other block keeps the modern one, and without such a coremod nothing is asked.
 */
public final class StateEdits1122 {
    private StateEdits1122() {}

    /** Whether code of a coremod is in the method (fixed once the class is loaded). */
    private static final boolean OPAQUE = edited(StateImplementation.class, "func_185914_p"), SIDES = edited(StateImplementation.class, "doesSideBlockRendering"),
            NEIGHBOR_LIGHT = edited(StateImplementation.class, "func_185916_f"), CORNERS = edited(StateImplementation.class, "func_185892_j");

    /** The handlers {@code CoremodMethodEnds} makes are named after the place and the method; Mixin puts its own words in front. */
    static boolean edited(Class<?> type, String srg) {
        for (Method m : type.getDeclaredMethods()) {
            String name = m.getName();
            if (name.endsWith("$" + srg) && (name.contains("mcc$tail$") || name.contains("mcc$head$"))) return true;
        }
        return false;
    }

    /** The legacy state of a block 1.12.2 had, or null. */
    private static IBlockState legacy(BlockState state) {
        return state.getBlock() instanceof Legacy1122Block || Known.block(state) ? StatesBridge1122.toLegacy(state) : null;
    }

    /** Apart: the class is loaded for the client's drawing only. */
    private static final class Known {
        static boolean block(BlockState state) {
            return org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122.known(state.getBlock());
        }
    }

    /** Whether the block closes its place in the chunk's visibility graph. */
    public static boolean solid(boolean modern, BlockState state) {
        return OPAQUE ? solid(modern, legacy(state)) : modern;
    }

    static boolean solid(boolean modern, IBlockState legacy) {
        if (legacy == null) return modern;
        boolean now = legacy.isOpaqueCube();
        return now == legacy.getBlock().isOpaqueCube(legacy) ? modern : now;
    }

    /** Whether a hidden side can depend on such code. */
    public static boolean sides() {
        return OPAQUE || SIDES;
    }

    /** Whether the block at {@code pos} hides the face beside its side {@code side}, or null where its state says what the block says. */
    public static Boolean hides(BlockState state, BlockGetter level, BlockPos pos, Direction side) {
        IBlockState legacy = legacy(state);
        return legacy == null ? null : hides(legacy, WorldBridge1122.access(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), EnumFacing.mcc$of(side));
    }

    static Boolean hides(IBlockState legacy, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            EnumFacing side) {
        boolean now = legacy.doesSideBlockRendering(world, pos, side);
        // the block's own answer asks the state whether it is an opaque cube, and code may have been put there as well
        boolean same = now == legacy.getBlock().doesSideBlockRendering(legacy, world, pos, side) && legacy.isOpaqueCube() == legacy.getBlock().isOpaqueCube(legacy);
        return same ? null : now;
    }

    /** Whether the block is given its neighbours' light only because of such code. */
    public static boolean takesNeighborLight(BlockState state) {
        return NEIGHBOR_LIGHT && takesNeighborLight(legacy(state));
    }

    static boolean takesNeighborLight(IBlockState legacy) {
        return legacy != null && legacy.useNeighborBrightness() && !legacy.getBlock().getUseNeighborBrightness(legacy);
    }

    /** How light the corners beside the block are (1 for a block that darkens none). */
    public static float corners(float modern, BlockState state) {
        return CORNERS ? corners(modern, legacy(state)) : modern;
    }

    static float corners(float modern, IBlockState legacy) {
        if (legacy == null) return modern;
        float now = legacy.getAmbientOcclusionLightValue();
        return now == legacy.getBlock().getAmbientOcclusionLightValue(legacy) ? modern : now;
    }
}
