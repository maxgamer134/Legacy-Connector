package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.Direction;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/**
 * The face answers of vanilla blocks for 1.12.2's {@code Block.isSideSolid} and {@code Block.getBlockFaceShape} (both real shim
 * methods now that {@code IBlockAccess} and {@code BlockFaceShape} are): a vanilla block answers from its modern state's sturdy
 * faces; a mod block gets Forge's defaults.
 */
public final class BlockFaces1122 {
    private BlockFaces1122() {}

    /** Kept for the platform's start-up call; the face queries are plain shim methods now. */
    public static void register() {
    }

    /** Forge's {@code World.isSideSolid} for a block of the game that 1.12.2 had; null for any other. */
    public static Boolean gameSideSolid(IBlockState state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, BlockPos pos, EnumFacing side) {
        return state != null && side != null && state.getBlock().mcc$vanilla != null && !(state.getBlock().mcc$modern instanceof Legacy1122Block)
                ? state.getBlock().isSideSolid(state, world, pos, side) : null;
    }

    /** Whether a vanilla block's face is a full sturdy face (in the world when it is a modern level's view), or null for a mod block. */
    public static Boolean vanillaSturdy(IBlockState state, Object world, BlockPos pos, EnumFacing side) {
        if (state == null || state.getBlock() == null) return null;
        Object modern = state.getBlock().mcc$modern;
        if (!(modern instanceof net.minecraft.world.level.block.Block) || modern instanceof Legacy1122Block) return null;
        try {
            var s = StatesBridge1122.toModern(state);
            var p = new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ());
            Direction d = Direction.byName(side.getName());
            if (d == null) return false;
            var there = WorldBridge1122.stateAt(world, pos);
            if (there != null && there.is((net.minecraft.world.level.block.Block) modern)) {
                // what the legacy state cannot say: all of a block newer than 1.12.2, the corner of a stair (Forge asked getActualState)
                if (state.getBlock().mcc$vanilla == null) s = there;
                else if (s.hasProperty(StairBlock.SHAPE)) s = s.setValue(StairBlock.SHAPE, there.getValue(StairBlock.SHAPE));
            }
            // a block 1.12.2 had: Forge 1.12's answer, which is narrower than a modern sturdy face (glass, ice, TNT, doors, shulker boxes
            // and carpets were not solid sides; mods placing things against a neighbour asked that)
            if (state.getBlock().mcc$vanilla != null) {
                Boolean forge = forgeSide(state, s, d);
                if (forge != null) return forge;
            }
            if (world instanceof World w && w.mcc$access() != null) return s.isFaceSturdy(w.mcc$access(), p, d);
            return s.isFaceSturdy(EmptyBlockGetter.INSTANCE, p, d);
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** Whether a vanilla block's top or bottom holds what stands in its middle (a torch, a lantern) in the modern game. */
    public static boolean holdsInTheMiddle(IBlockState state, Object world, BlockPos pos, EnumFacing side) {
        if (state == null || side == null || side.getAxis() != EnumFacing.Axis.Y || !(state.getBlock().mcc$modern instanceof net.minecraft.world.level.block.Block b)
                || b instanceof Legacy1122Block) {
            return false;
        }
        try {
            net.minecraft.world.level.BlockGetter level = world instanceof World w && w.mcc$access() != null ? w.mcc$access() : EmptyBlockGetter.INSTANCE;
            return StatesBridge1122.toModern(state).isFaceSturdy(level, new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()),
                    side == EnumFacing.UP ? Direction.UP : Direction.DOWN, net.minecraft.world.level.block.SupportType.CENTER);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /**
     * Forge 1.12.2's {@code Block.isSideSolid}: a solid top, then its cases for slabs, farmland, snow, hoppers and the redstone block, then a
     * normal cube.
     */
    private static Boolean forgeSide(IBlockState state, net.minecraft.world.level.block.state.BlockState modern, Direction d) {
        var b = modern.getBlock();
        if (d == Direction.UP && state.isTopSolid()) return true;
        if (b instanceof StairBlock) return stairSide(modern, d);
        if (b instanceof net.minecraft.world.level.block.SlabBlock) {
            var type = modern.getValue(net.minecraft.world.level.block.SlabBlock.TYPE);
            return type == net.minecraft.world.level.block.state.properties.SlabType.DOUBLE
                    || (type == net.minecraft.world.level.block.state.properties.SlabType.TOP && d == Direction.UP)
                    || (type == net.minecraft.world.level.block.state.properties.SlabType.BOTTOM && d == Direction.DOWN);
        }
        if (b instanceof net.minecraft.world.level.block.FarmBlock) return d.getAxis().isHorizontal();
        if (b instanceof net.minecraft.world.level.block.SnowLayerBlock) return modern.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS) >= 8;
        if (b instanceof net.minecraft.world.level.block.HopperBlock && d == Direction.UP) return true;
        if (b == net.minecraft.world.level.block.Blocks.REDSTONE_BLOCK) return true;
        return state.isNormalCube();
    }

    /**
     * Whether what hangs on a side of the block asked its {@code getBlockFaceShape}. The method came with 1.12: a mod of 1.8 to 1.11 never answered it, and
     * its game asked other questions. Leaves, trapdoors and shulker boxes are on 1.12's lists of blocks nothing is attached to and no fence, pane or wall
     * joins, whatever their faces say.
     */
    public static boolean holdsByFaceShape(legacyconnector.v1_12_2.net.minecraft.block.Block block, String sourceVersion) {
        return (sourceVersion.isEmpty() || sourceVersion.startsWith("1.12"))
                && !(block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves)
                && !(block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockTrapDoor)
                && !(block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox);
    }

    /**
     * Whether a side or the underside of a mod's block holds what hangs on it (torch, ladder, vine, fence, pane) in the version the mod was written for. 1.12 asks
     * {@code getBlockFaceShape}. Up to 1.11.2 the block's box is not looked at either, but the block must call itself a full cube of an opaque material: Forge's
     * {@code isSideSolid} says so for torches and ladders, fences and vines ask the two directly.
     */
    public static boolean holds(legacyconnector.v1_12_2.net.minecraft.block.Block block, String sourceVersion, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state,
            legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing face) {
        if (sourceVersion.isEmpty() || sourceVersion.startsWith("1.12")) {
            return holdsByFaceShape(block, sourceVersion)
                    && block.getBlockFaceShape(world, state, pos, face) == legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape.SOLID;
        }
        return block.isSideSolid(state, world, pos, face);
    }

    /** Forge's stair: the top or the bottom, the side it climbs to whatever its corner, and one more side of an inner corner (the other one than today's on the lower half). */
    private static boolean stairSide(net.minecraft.world.level.block.state.BlockState stair, Direction d) {
        boolean top = stair.getValue(StairBlock.HALF) == Half.TOP;
        if (d.getAxis() == Direction.Axis.Y) return (d == Direction.UP) == top;
        Direction facing = stair.getValue(StairBlock.FACING);
        if (d == facing) return true;
        return switch (stair.getValue(StairBlock.SHAPE)) {
            case INNER_LEFT -> d == (top ? facing.getCounterClockWise() : facing.getClockWise());
            case INNER_RIGHT -> d == (top ? facing.getClockWise() : facing.getCounterClockWise());
            default -> false;
        };
    }
}
