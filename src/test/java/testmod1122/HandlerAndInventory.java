package testmod1122;

import java.util.HashSet;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ISidedInventory;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryBasic;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityHopper;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_12_2.net.minecraftforge.items.CapabilityItemHandler;
import legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler;

/** An inventory whose top takes items, with an item handler beside it that takes them only when told to. */
public class HandlerAndInventory extends TileEntity implements ISidedInventory {
    public final InventoryBasic held = new InventoryBasic("both", false, 2);
    public final Set<EnumFacing> handled = new HashSet<>(Set.of(EnumFacing.values()));
    public boolean handlerTakes, inventoryTakes = true;
    public int marked;
    public final ItemStackHandler handler = new ItemStackHandler(1) {
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return handlerTakes ? super.insertItem(slot, stack, simulate) : stack;
        }
    };

    @Override
    public boolean hasCapability(Capability<?> capability, EnumFacing facing) {
        return capability == CapabilityItemHandler.ITEM_HANDLER_CAPABILITY ? handled.contains(facing) : super.hasCapability(capability, facing);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T getCapability(Capability<T> capability, EnumFacing facing) {
        if (capability != CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return super.getCapability(capability, facing);
        return handled.contains(facing) ? (T) handler : null;
    }

    @Override public int[] getSlotsForFace(EnumFacing side) { return side == EnumFacing.UP ? new int[] {1} : new int[0]; }
    @Override public boolean canInsertItem(int index, ItemStack stack, EnumFacing direction) { return inventoryTakes; }
    @Override public boolean canExtractItem(int index, ItemStack stack, EnumFacing direction) { return true; }
    @Override public int getSizeInventory() { return held.getSizeInventory(); }
    @Override public boolean isEmpty() { return held.isEmpty(); }
    @Override public ItemStack getStackInSlot(int index) { return held.getStackInSlot(index); }
    @Override public ItemStack decrStackSize(int index, int count) { return held.decrStackSize(index, count); }
    @Override public ItemStack removeStackFromSlot(int index) { return held.removeStackFromSlot(index); }
    @Override public void setInventorySlotContents(int index, ItemStack stack) { held.setInventorySlotContents(index, stack); }
    @Override public int getInventoryStackLimit() { return 64; }
    @Override public void markDirty() { marked++; }
    @Override public boolean isUsableByPlayer(EntityPlayer player) { return true; }
    @Override public void openInventory(EntityPlayer player) {}
    @Override public void closeInventory(EntityPlayer player) {}
    @Override public boolean isItemValidForSlot(int index, ItemStack stack) { return true; }
    @Override public int getField(int id) { return 0; }
    @Override public void setField(int id, int value) {}
    @Override public int getFieldCount() { return 0; }
    @Override public void clear() { held.clear(); }
    @Override public String getName() { return "both"; }
    @Override public boolean hasCustomName() { return false; }
    @Override public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() { return held.getDisplayName(); }

    /** A mod's own hopper that points down. */
    public static class Hopper extends TileEntityHopper {
        @Override
        public int getBlockMetadata() {
            return 0;
        }

        @Override
        public void markDirty() {}

        public boolean moveItems() {
            return updateHopper();
        }
    }
}
