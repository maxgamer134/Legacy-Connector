package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity;

/**
 * The game's hopper in front of a tile entity that is an inventory and has an item handler as well. Forge of 1.11 and 1.12
 * ({@code VanillaInventoryCodeHooks.insertHook}) let the hopper go on to the inventory when the handler took nothing, as NeoForge does for a container of
 * the game; up to 1.10.2 the handler alone decided. Pulling items out, and droppers, went by the handler alone in all of them.
 */
public final class HopperPush1122 {
    private HopperPush1122() {}

    /** The handler in front of the hopper took nothing: one item into the inventory there. True when one went in. */
    public static boolean push(HopperBlockEntity hopper) {
        if (hopper.getLevel() == null) return false;
        Direction facing = hopper.getBlockState().getValue(HopperBlock.FACING);
        return hopper.getLevel().getBlockEntity(hopper.getBlockPos().relative(facing)) instanceof Legacy1122BlockEntity host
                && host.legacy() instanceof TileEntity tile && push(hopper, tile, facing.getOpposite(), LegacyCallers.sourceVersion(tile.getClass()));
    }

    static boolean push(Container hopper, TileEntity tile, Direction side, String source) {
        if (!(tile instanceof IInventory inventory) || handlerDecides(source)) return false;
        EnumFacing face = EnumFacing.mcc$of(side);
        // without a handler of its own the inventory was asked already (BuiltinAdapters.items1122)
        if (!tile.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face)) return false;
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            if (hopper.getItem(i).isEmpty()) continue;
            ItemStack before = hopper.getItem(i).copy();
            var one = Stacks1122.fromModern(before.copyWithCount(1));
            if (one.isEmpty()) continue; // an item 1.12.2 has no form of
            hopper.removeItem(i, 1);
            if (TileEntityHopper.putStackInInventoryAllSlots(null, inventory, one, face).isEmpty()) {
                inventory.markDirty();
                return true;
            }
            hopper.setItem(i, before);
        }
        return false;
    }

    /** Whether a mod of that version (empty: 1.12.2) knew a hopper that asks the item handler alone: 1.8 to 1.10.2. */
    public static boolean handlerDecides(String source) {
        return source.startsWith("1.8") || source.startsWith("1.9") || source.startsWith("1.10");
    }
}
