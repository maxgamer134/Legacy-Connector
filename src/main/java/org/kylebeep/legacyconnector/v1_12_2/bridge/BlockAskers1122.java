package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFence;
import legacyconnector.v1_12_2.net.minecraft.block.BlockFenceGate;
import legacyconnector.v1_12_2.net.minecraft.block.BlockLeaves;
import legacyconnector.v1_12_2.net.minecraft.block.BlockShulkerBox;
import legacyconnector.v1_12_2.net.minecraft.block.BlockTrapDoor;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.BlockFaceShape;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import net.minecraft.tags.BlockTags;
import org.kylebeep.legacyconnector.core.SolidFaces.Asker;

/**
 * What a mod's block answers the game's fences, torches, rails and redstone, asked as 1.12.2's own classes asked (their bytecode, Forge 14.23.5.2864). Each
 * of them had a question of its own, and today's game has one for all, the shape of the face. The lists of game blocks in the original (glass, pistons,
 * pumpkins and so on) are left out: only a mod's block is asked here.
 */
public final class BlockAskers1122 {
    private BlockAskers1122() {}

    /** {@code face} is the side of the block that {@code who} is on. */
    public static Boolean holds(Asker asker, net.minecraft.world.level.block.Block who, IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing face) {
        Block block = state.getBlock();
        return switch (asker) {
            // BlockFence.canFenceConnectTo, BlockWall.canWallConnectTo, BlockPane.canPaneConnectTo: Forge's own question first, then the shape
            case FENCE -> {
                if (block.canBeConnectedTo(world, pos, face)) yield true;
                BlockFaceShape shape = state.getBlockFaceShape(world, pos, face);
                yield shape == BlockFaceShape.SOLID && !hangsNothing(block)
                        || shape == BlockFaceShape.MIDDLE_POLE && (state.getMaterial() == materialOf(who) || block instanceof BlockFenceGate);
            }
            case WALL -> {
                if (block.canBeConnectedTo(world, pos, face)) yield true;
                BlockFaceShape shape = state.getBlockFaceShape(world, pos, face);
                yield shape == BlockFaceShape.SOLID && !hangsNothing(block) || shape == BlockFaceShape.MIDDLE_POLE_THICK
                        || shape == BlockFaceShape.MIDDLE_POLE && block instanceof BlockFenceGate;
            }
            case PANE -> {
                if (block.canBeConnectedTo(world, pos, face)) yield true;
                BlockFaceShape shape = state.getBlockFaceShape(world, pos, face);
                // the pane's own list has no trapdoors
                yield shape == BlockFaceShape.SOLID && !(block instanceof BlockShulkerBox) && !(block instanceof BlockLeaves)
                        || shape == BlockFaceShape.MIDDLE_POLE_THIN;
            }
            // BlockTorch.canPlaceOn and canPlaceAt
            case TORCH -> block.canPlaceTorchOnTop(state, world, pos);
            case WALL_TORCH -> solid(block, state, world, pos, face);
            // BlockButton.canPlaceBlock, the lever's too
            case BUTTON -> face == EnumFacing.UP && state.isTopSolid() || solid(block, state, world, pos, face);
            // BlockLadder.canAttachTo, BlockTripWireHook.canPlaceBlockOnSide
            case LADDER, TRIPWIRE_HOOK -> solid(block, state, world, pos, face) && !state.canProvidePower();
            // BlockRedstoneWire.canPlaceBlockAt, BlockRedstoneDiode.canBlockStay: without the list
            case WIRE, DIODE -> topHolds(state, world, pos);
            // BlockRedstoneWire.getAttachPosition
            case WIRE_CLIMBS -> state.isSideSolid(world, pos, EnumFacing.UP);
            case WIRE_DRAWN_UP -> state.isBlockNormalCube();
            // BlockDoor.canPlaceBlockAt, and neighborChanged at once, which drops the door again when the side isn't solid
            case DOOR -> topHolds(state, world, pos) && state.isSideSolid(world, pos, EnumFacing.UP);
            // BlockRailBase.canPlaceBlockAt and neighborChanged
            case RAIL -> state.isSideSolid(world, pos, EnumFacing.UP);
            // BlockBasePressurePlate.canBePlacedOn
            case PLATE -> state.isTopSolid() || block instanceof BlockFence;
        };
    }

    private static boolean topHolds(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.isTopSolid() || state.getBlockFaceShape(world, pos, EnumFacing.UP) == BlockFaceShape.SOLID;
    }

    private static boolean solid(Block block, IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing face) {
        return !hangsNothing(block) && state.getBlockFaceShape(world, pos, face) == BlockFaceShape.SOLID;
    }

    /** {@code Block.isExceptionBlockForAttaching}, as far as a mod's block can be on it. */
    private static boolean hangsNothing(Block block) {
        return block instanceof BlockShulkerBox || block instanceof BlockLeaves || block instanceof BlockTrapDoor;
    }

    /** What the asking fence is made of: 1.12.2 had wooden ones and the one of nether brick. */
    private static Material materialOf(net.minecraft.world.level.block.Block fence) {
        return fence.defaultBlockState().is(BlockTags.WOODEN_FENCES) ? Material.WOOD : Material.ROCK;
    }
}
