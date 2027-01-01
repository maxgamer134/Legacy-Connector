package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.SupportType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A hosted legacy block whose class answers Forge's {@code isSideSolid} or {@code canPlaceTorchOnTop} itself: a pipe with a facade, a frame, a thin
 * machine that carries a torch, a lever or a rail although its shape is no full face. The modern game reads the state's shape instead, cached without a world.
 */
public interface SolidFaces {
    /** The mod's own {@code isSideSolid} for the face, or null when its class has none (the shape decides). */
    Boolean mcc$sideSolid(BlockState state, BlockGetter getter, BlockPos pos, Direction face);

    /** What Forge's {@code isSideSolid} said for the block, its default included when the mod leaves it alone; null when the call failed. */
    default Boolean mcc$forgeSideSolid(BlockState state, BlockGetter getter, BlockPos pos, Direction face) {
        return mcc$sideSolid(state, getter, pos, face);
    }

    /** Whether a vine of the mod's version hung on the block though its shape has no full side; false when the shape decides. */
    default boolean mcc$holdsVine() {
        return false;
    }

    /** Whether the block keeps a chest under it shut: by its solid bottom, as old Forge asked; null when the game decides. */
    default Boolean mcc$shutsChest(BlockState state, BlockGetter getter, BlockPos pos) {
        return mcc$sideSolid(state, getter, pos, Direction.DOWN);
    }

    /** Whether the mod's own {@code canPlaceTorchOnTop} says yes; false when its class has none. */
    boolean mcc$torchOnTop(BlockState state, BlockGetter getter, BlockPos pos);

    /**
     * Forge's {@code World.isSideSolid} of a loaded position: what the block's method says for a mod's block, never the shape or what may hang on it; the
     * modern sturdy face for a block of the game (one the version had is asked by its own rule before this).
     */
    static boolean isSideSolid(BlockState state, BlockGetter getter, BlockPos pos, Direction face) {
        Boolean own = state.getBlock() instanceof SolidFaces f ? f.mcc$forgeSideSolid(state, getter, pos, face) : null;
        return own != null ? own : state.isFaceSturdy(getter, pos, face);
    }

    /** Blocks the old games had too, by what they ask the block they join, hang on or stand on. The old games asked a question of its own in each. */
    enum Asker {
        FENCE, WALL, PANE, TORCH, WALL_TORCH, BUTTON, LADDER, TRIPWIRE_HOOK, WIRE, /** a wire climbs the block to one on top */ WIRE_CLIMBS,
        /** and is drawn up its side */ WIRE_DRAWN_UP, DIODE, DOOR, RAIL, PLATE
    }

    /**
     * What this block answers one of these in the mod's own version, yes or no; null when today's game decides (a mod of a version whose question isn't
     * known here, or a call that failed). {@code who} is the asking block, {@code face} the side it is on.
     */
    default Boolean mcc$holds(Asker asker, net.minecraft.world.level.block.Block who, BlockState state, BlockGetter getter, BlockPos pos, Direction face) {
        return null;
    }

    /** The old answer of the block there, or null for any but a hosted one. */
    static Boolean old(Asker asker, net.minecraft.world.level.block.Block who, BlockState state, BlockGetter getter, BlockPos pos, Direction face) {
        return state.getBlock() instanceof SolidFaces f ? f.mcc$holds(asker, who, state, getter, pos, face) : null;
    }

    /**
     * Whether something may hold on to a face whose shape does not support it: only ever a yes, a face the shape supports stays one. The top also takes
     * what needs its middle alone when the mod lets a torch stand there.
     */
    default boolean mcc$supports(BlockState state, BlockGetter getter, BlockPos pos, Direction face, SupportType type) {
        return Boolean.TRUE.equals(mcc$sideSolid(state, getter, pos, face))
                || type == SupportType.CENTER && face == Direction.UP && mcc$torchOnTop(state, getter, pos);
    }
}
