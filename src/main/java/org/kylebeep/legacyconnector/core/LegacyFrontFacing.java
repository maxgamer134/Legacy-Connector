package org.kylebeep.legacyconnector.core;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Direction.Axis;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Which way the front of a furnace, dispenser, dropper or chest points after code wrote the block ({@code onBlockAdded} of those blocks; a player's
 * placement turns it afterwards).
 *
 * <ul>
 * <li>Beta to 1.7.10: the written metadata is overwritten. The front points south, or away from a solid block when the opposite side is open
 * (the last matching side of north, south, west, east wins). Code that wants another facing writes the metadata again after the block.
 * <li>1.8 to 1.12.2: the written facing stays, except that a front pointing into a solid block turns round when the opposite side is open.
 * Chests are left as written there.
 * </ul>
 * Solid is the old {@code isOpaqueCube}. Only the game's own blocks: a mod's block runs the {@code onBlockAdded} it inherits from the shim.
 */
public final class LegacyFrontFacing {
    private LegacyFrontFacing() {}

    private static boolean machine(BlockState state) {
        return state.is(Blocks.FURNACE) || state.is(Blocks.DISPENSER) || state.is(Blocks.DROPPER);
    }

    /** Beta to 1.7.10: the facing taken from the walls alone. */
    public static Direction fromWalls(Predicate<Direction> solid) {
        boolean north = solid.test(Direction.NORTH), south = solid.test(Direction.SOUTH);
        boolean west = solid.test(Direction.WEST), east = solid.test(Direction.EAST);
        if (east && !west) return Direction.WEST;
        if (west && !east) return Direction.EAST;
        return south && !north ? Direction.NORTH : Direction.SOUTH;
    }

    /**
     * Beta to 1.12.2: the facing of a double chest. South (or east when it lies along z) unless the other half already faces the opposite way or a wall stands
     * behind either half with both front sides open.
     *
     * @param join from one half to the other
     * @param neighbour the facing of the half that stood there before
     * @param solid whether a solid block stands beside either half on the side
     */
    public static Direction ofPair(Direction join, Direction neighbour, Predicate<Direction> solid) {
        Direction usual = join.getAxis() == Axis.X ? Direction.SOUTH : Direction.EAST, other = usual.getOpposite();
        boolean behind = solid.test(other), before = solid.test(usual);
        if (behind && !before) return usual;
        if (before && !behind) return other;
        return neighbour == other ? other : usual;
    }

    /** 1.8 to 1.12.2: the written facing, turned round when it points into a wall and the other side is open. */
    public static Direction outOfWall(Direction facing, Predicate<Direction> solid) {
        return facing.getAxis() != Axis.Y && solid.test(facing) && !solid.test(facing.getOpposite()) ? facing.getOpposite() : facing;
    }

    /** The block as Beta to 1.7.10 left it; any other block is returned as it is. */
    public static BlockState ignoringWritten(BlockState state, Predicate<Direction> solid) {
        if (!state.hasBlockEntity()) return state;
        if (machine(state)) return turned(state, fromWalls(solid));
        boolean chest = state.is(Blocks.CHEST) || state.is(Blocks.TRAPPED_CHEST);
        return chest && state.getValue(BlockStateProperties.CHEST_TYPE) == ChestType.SINGLE
                ? state.setValue(BlockStateProperties.HORIZONTAL_FACING, fromWalls(solid)) : state;
    }

    /** The block as 1.8 to 1.12.2 left it; any other block is returned as it is. */
    public static BlockState keepingWritten(BlockState state, Predicate<Direction> solid) {
        if (!state.hasBlockEntity() || !machine(state)) return state;
        Direction written = state.getValue(state.is(Blocks.FURNACE) ? BlockStateProperties.HORIZONTAL_FACING : BlockStateProperties.FACING);
        return turned(state, outOfWall(written, solid));
    }

    /** A write that waited for its chunk, with the walls that stand there now. */
    public static BlockState settle(LevelReader level, BlockPos pos, BlockState state, boolean ignoreWritten) {
        if (!state.hasBlockEntity()) return state;
        Predicate<Direction> solid = side -> solidAt(level, pos.relative(side));
        if (ignoreWritten) return ignoringWritten(state, solid);
        return level.getBlockState(pos).is(state.getBlock()) ? state : keepingWritten(state, solid);
    }

    /** Whether a block the front turns away from stands there; false where it cannot be read. */
    public static boolean solidAt(LevelReader level, BlockPos at) {
        return LegacyChunkRead.asked(level, at, () -> {
            LevelReader land = level instanceof net.minecraft.world.level.LevelAccessor live ? org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(live, at) : level;
            return land.hasChunkAt(at) && land.getBlockState(at).isSolidRender(land, at);
        }, false);
    }

    private static BlockState turned(BlockState state, Direction facing) {
        if (state.is(Blocks.FURNACE)) return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        return state.setValue(BlockStateProperties.FACING, facing).setValue(BlockStateProperties.TRIGGERED, false);
    }
}
