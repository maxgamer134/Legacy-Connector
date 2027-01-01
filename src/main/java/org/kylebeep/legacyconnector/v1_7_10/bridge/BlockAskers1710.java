package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.BlockPane;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.core.SolidFaces.Asker;

/**
 * What a mod's block answers the game's fences, torches, rails and redstone, asked as 1.7.10's own classes asked (their bytecode, Forge 10.13.4.1614):
 * mostly Forge's {@code isSideSolid}, while fences, walls and wires that climb asked how the block is drawn.
 */
public final class BlockAskers1710 {
    private BlockAskers1710() {}

    /** {@code face} is the side of the block that the asking one is on. */
    public static Boolean holds(Asker asker, Block block, BlockGetter getter, BlockPos pos, Direction face) {
        return switch (asker) {
            // BlockFence.canConnectFenceTo, BlockWall.canConnectWallTo: no fence, wall or gate of a mod, those are no solid cubes
            case FENCE, WALL -> block.getMaterial().isOpaque() && block.renderAsNormalBlock() && block.getMaterial() != Material.gourd;
            // BlockPane.canPaneConnectTo
            case PANE -> block.isFullBlock() || block instanceof BlockPane || side(block, getter, pos, face);
            // BlockTorch.func_150107_m
            case TORCH -> side(block, getter, pos, Direction.UP)
                    || getter instanceof LevelAccessor level && block.canPlaceTorchOnTop(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
            // World.isSideSolid, and World.doesBlockHaveSolidTopSurface, which asks the same of the top (a plate also stood on the game's own fences)
            case WALL_TORCH, BUTTON, LADDER, TRIPWIRE_HOOK, WIRE, DIODE, DOOR, RAIL, PLATE -> side(block, getter, pos, face);
            // RenderBlocks.renderBlockRedstoneWire
            case WIRE_CLIMBS, WIRE_DRAWN_UP -> block.isBlockNormalCube();
        };
    }

    private static boolean side(Block block, BlockGetter getter, BlockPos pos, Direction face) {
        return block.isSideSolid(BlockAccessView.of(getter), pos.getX(), pos.getY(), pos.getZ(), ForgeDirection.mcc$of(face));
    }
}
