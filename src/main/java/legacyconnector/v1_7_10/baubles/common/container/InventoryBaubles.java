package legacyconnector.v1_7_10.baubles.common.container;

import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Baubles' internal inventory class, which mods such as Botania reach through PlayerHandler; backed by the Curios bridge. */
public class InventoryBaubles implements IInventory {
    public legacyconnector.v1_7_10.net.minecraft.inventory.Container eventHandler;
    public EntityPlayer player;
    /** Baubles raised its change events through this; Curios has its own, so it only has to exist. */
    public boolean blockEvents;
    private final IInventory backing;
    /**
     * Baubles' slot array, which mods read directly (Tinkers' bows search it for ammo): the Curios slots when this inventory was made
     * ({@code PlayerHandler} makes one per call). A mod that writes an entry and then calls {@link #markDirty} or {@link #syncSlotToClients}
     * has it written back to the slot.
     */
    public ItemStack[] stackList;
    private ItemStack[] mcc$seen;

    public InventoryBaubles(EntityPlayer player) {
        this.player = player;
        this.backing = legacyconnector.v1_7_10.baubles.api.BaublesApi.getBaubles(player);
        mcc$mirror();
    }

    private void mcc$mirror() {
        int size = getSizeInventory();
        stackList = new ItemStack[size];
        for (int i = 0; i < size; i++) {
            try {
                stackList[i] = backing == null ? null : backing.getStackInSlot(i);
            } catch (RuntimeException ex) {
                stackList[i] = null;
            }
        }
        mcc$seen = stackList.clone();
    }

    /** Entries of {@link #stackList} a mod replaced go to their slots. */
    private void mcc$writeBack() {
        if (backing == null || stackList == null || mcc$seen == null) return;
        for (int i = 0; i < Math.min(stackList.length, mcc$seen.length); i++) {
            if (stackList[i] != mcc$seen[i]) {
                backing.setInventorySlotContents(i, stackList[i]);
                mcc$seen[i] = stackList[i];
            }
        }
    }

    public void setEventHandler(legacyconnector.v1_7_10.net.minecraft.inventory.Container handler) {
        this.eventHandler = handler;
    }

    public void syncSlotToClients(int slot) {
        mcc$writeBack();
    }

    /** Persistence is Curios'; the legacy NBT form is neither read nor written. */
    public void readNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
    }

    public void saveNBT(legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag) {
    }

    public void dropItems(java.util.ArrayList<?> drops) {
    }

    @Override
    public int getSizeInventory() {
        return backing == null ? 8 : backing.getSizeInventory();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return backing == null ? null : backing.getStackInSlot(slot);
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        return backing == null ? null : backing.decrStackSize(slot, amount);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return backing == null ? null : backing.getStackInSlotOnClosing(slot);
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        if (backing != null) backing.setInventorySlotContents(slot, stack);
        if (stackList != null && slot >= 0 && slot < stackList.length) stackList[slot] = mcc$seen[slot] = stack;
    }

    @Override
    public String getInventoryName() {
        return "baubles";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        return 1;
    }

    @Override
    public void markDirty() {
        mcc$writeBack();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer p) {
        return true;
    }

    @Override
    public void openInventory() {
    }

    @Override
    public void closeInventory() {
    }

    @Override
    public boolean isItemValidForSlot(int slot, ItemStack stack) {
        return backing == null || backing.isItemValidForSlot(slot, stack);
    }
}
