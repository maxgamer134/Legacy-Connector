package legacyconnector.v1_7_10.net.minecraft.inventory;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** A plain inventory with a fixed number of slots. */
public class InventoryBasic implements IInventory {
    private String inventoryTitle;
    private final int slotsCount;
    private final ItemStack[] inventoryContents;
    private List<IInvBasic> field_70480_d;
    private boolean hasCustomName;

    public InventoryBasic(String title, boolean customName, int slots) {
        this.inventoryTitle = title;
        this.hasCustomName = customName;
        this.slotsCount = slots;
        this.inventoryContents = new ItemStack[slots];
    }

    /**
     * The game's own container behind this inventory, for an entity of the game whose class held one: what is read is what the entity has now, what is
     * written is the entity's. Null: this inventory holds its stacks itself.
     */
    protected net.minecraft.world.Container mcc$live() {
        return null;
    }

    /** The title such an inventory has while no mod gave it another. */
    protected String mcc$liveName() {
        return null;
    }

    public void func_110134_a(IInvBasic listener) {
        if (field_70480_d == null) field_70480_d = new ArrayList<>();
        field_70480_d.add(listener);
    }

    public void func_110132_b(IInvBasic listener) {
        if (field_70480_d != null) field_70480_d.remove(listener);
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        var live = mcc$live();
        if (live != null) return slot >= 0 && slot < live.getContainerSize() ? ItemStack.mcc$wrap(live.getItem(slot)) : null;
        return slot >= 0 && slot < inventoryContents.length ? inventoryContents[slot] : null;
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        var live = mcc$live();
        if (live != null) {
            var taken = live.removeItem(slot, amount);
            if (taken.isEmpty()) return null;
            markDirty();
            return ItemStack.mcc$wrap(taken);
        }
        if (inventoryContents[slot] == null) return null;
        ItemStack out;
        if (inventoryContents[slot].mcc$count() <= amount) {
            out = inventoryContents[slot];
            inventoryContents[slot] = null;
        } else {
            out = inventoryContents[slot].splitStack(amount);
            if (inventoryContents[slot].mcc$count() == 0) inventoryContents[slot] = null;
        }
        markDirty();
        return out;
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        var live = mcc$live();
        if (live != null) {
            var taken = live.removeItemNoUpdate(slot);
            return taken.isEmpty() ? null : ItemStack.mcc$wrap(taken);
        }
        if (inventoryContents[slot] == null) return null;
        ItemStack out = inventoryContents[slot];
        inventoryContents[slot] = null;
        return out;
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        var live = mcc$live();
        if (live == null) inventoryContents[slot] = stack;
        else live.setItem(slot, stack == null ? net.minecraft.world.item.ItemStack.EMPTY : ItemStack.mcc$toModern(stack));
        if (stack != null && stack.mcc$count() > getInventoryStackLimit()) {
            stack.mcc$setCount(getInventoryStackLimit());
            if (live != null) live.getItem(slot).setCount(getInventoryStackLimit()); // it may hold a copy
        }
        markDirty();
    }

    @Override
    public int getSizeInventory() {
        var live = mcc$live();
        return live != null ? live.getContainerSize() : slotsCount;
    }

    @Override
    public String getInventoryName() {
        String live = hasCustomName ? null : mcc$liveName();
        return live != null ? live : inventoryTitle;
    }

    @Override
    public boolean hasCustomInventoryName() {
        return hasCustomName || mcc$liveName() != null;
    }

    public void func_110133_a(String title) {
        this.hasCustomName = true;
        this.inventoryTitle = title;
    }

    @Override
    public int getInventoryStackLimit() {
        return 64;
    }

    @Override
    public void markDirty() {
        var live = mcc$live();
        if (live != null) live.setChanged();
        if (field_70480_d != null) for (IInvBasic l : new ArrayList<>(field_70480_d)) l.onInventoryChanged(this);
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer player) {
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
        return true;
    }
}
