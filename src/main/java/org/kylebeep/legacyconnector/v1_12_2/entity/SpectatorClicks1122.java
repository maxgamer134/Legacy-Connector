package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.block.BlockChest;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.ILockableContainer;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * A spectator's right click on a mod's block: {@code PlayerInteractionManager.processRightClickBlock} looked into the inventory of its tile entity and never
 * asked the block. Today the block is asked for its window, which a mod's has none of.
 */
public final class SpectatorClicks1122 {
    private SpectatorClicks1122() {}

    /** Whether the click was for an inventory, opened or refused. */
    public static boolean open(ServerPlayer player, Level level, net.minecraft.core.BlockPos pos) {
        if (!(level.getBlockState(pos).getBlock() instanceof Legacy1122Block)) return false;
        IInventory inventory = inventory(WorldBridge1122.wrap(level), new BlockPos(pos.getX(), pos.getY(), pos.getZ()));
        if (inventory == null || !(EntityBridge1122.wrap(player) instanceof EntityPlayer legacy)) return false;
        legacy.displayGUIChest(inventory);
        return true;
    }

    static IInventory inventory(World world, BlockPos pos) {
        var tile = world.getTileEntity(pos);
        if (tile instanceof TileEntityChest && world.getBlockState(pos).getBlock() instanceof BlockChest chest) {
            ILockableContainer whole = chest.getLockableContainer(world, pos); // null when something sits on it
            return whole;
        }
        return tile instanceof IInventory inventory ? inventory : null;
    }
}
