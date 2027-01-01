package legacyconnector.v1_12_2.baubles.api.inv;

import legacyconnector.v1_12_2.baubles.api.cap.IBaublesItemHandler;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;

/** Baubles 1.12's IInventory view of a Baubles handler (what the deprecated {@code BaublesApi.getBaubles} returns for a player's). */
public class BaublesInventoryWrapper implements IInventory {
    final IBaublesItemHandler handler;
    final EntityPlayer player;

    public BaublesInventoryWrapper(IBaublesItemHandler handler) {
        this(handler, null);
    }

    public BaublesInventoryWrapper(IBaublesItemHandler handler, EntityPlayer player) {
        this.handler = handler;
        this.player = player;
    }

    public String getName() { return "BaublesInventory"; }

    public boolean hasCustomName() { return false; }

    public ITextComponent getDisplayName() { return new TextComponentString(getName()); }

    public int getSizeInventory() { return handler.getSlots(); }

    /** As in Baubles, whatever it holds. */
    public boolean isEmpty() { return false; }

    public ItemStack getStackInSlot(int index) { return handler.getStackInSlot(index); }

    public ItemStack decrStackSize(int index, int count) { return handler.extractItem(index, count, false); }

    public ItemStack removeStackFromSlot(int index) {
        ItemStack out = getStackInSlot(index);
        handler.setStackInSlot(index, ItemStack.EMPTY);
        return out;
    }

    public void setInventorySlotContents(int index, ItemStack stack) { handler.setStackInSlot(index, stack); }

    public int getInventoryStackLimit() { return 64; }

    public void markDirty() { }

    public boolean isUsableByPlayer(EntityPlayer player) { return true; }

    public void openInventory(EntityPlayer player) { }

    public void closeInventory(EntityPlayer player) { }

    public boolean isItemValidForSlot(int index, ItemStack stack) { return handler.isItemValidForSlot(index, stack, player); }

    public int getField(int id) { return 0; }

    public void setField(int id, int value) { }

    public int getFieldCount() { return 0; }

    public void clear() { for (int i = 0; i < getSizeInventory(); i++) setInventorySlotContents(i, ItemStack.EMPTY); }
}
