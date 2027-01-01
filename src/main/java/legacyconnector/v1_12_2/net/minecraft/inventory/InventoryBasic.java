package legacyconnector.v1_12_2.net.minecraft.inventory;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/** A plain inventory of a fixed number of slots with a title and change listeners. */
public class InventoryBasic implements IInventory {
    private String inventoryTitle;
    private final int slotsCount;
    private final NonNullList<ItemStack> inventoryContents;
    private List<IInventoryChangedListener> changeListeners;
    private boolean hasCustomName;

    public InventoryBasic(String title, boolean customName, int slotCount) {
        this.inventoryTitle = title;
        this.hasCustomName = customName;
        this.slotsCount = slotCount;
        this.inventoryContents = NonNullList.withSize(slotCount, ItemStack.EMPTY);
    }

    public InventoryBasic(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent title, int slotCount) {
        this(title.getUnformattedText(), true, slotCount);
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

    public void addInventoryChangeListener(IInventoryChangedListener listener) {
        if (changeListeners == null) changeListeners = new java.util.ArrayList<>();
        changeListeners.add(listener);
    }

    public void removeInventoryChangeListener(IInventoryChangedListener listener) {
        if (changeListeners != null) changeListeners.remove(listener);
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        var live = mcc$live();
        if (live != null) return index >= 0 && index < live.getContainerSize() ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(live.getItem(index)) : ItemStack.EMPTY;
        return index >= 0 && index < inventoryContents.size() ? inventoryContents.get(index) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        var live = mcc$live();
        ItemStack out = live != null ? org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(live.removeItem(index, count)) : ItemStackHelper.getAndSplit(inventoryContents, index, count);
        if (!out.isEmpty()) markDirty();
        return out;
    }

    /** Adds a stack, onto matching stacks first, then into empty slots; what did not fit is returned. */
    public ItemStack addItem(ItemStack stack) {
        ItemStack itemstack = stack.copy();
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack here = getStackInSlot(i);
            if (here.isEmpty()) {
                setInventorySlotContents(i, itemstack);
                markDirty();
                return ItemStack.EMPTY;
            }
            if (ItemStack.areItemsEqual(here, itemstack)) {
                int j = Math.min(getInventoryStackLimit(), here.getMaxStackSize());
                int k = Math.min(itemstack.getCount(), j - here.getCount());
                if (k > 0) {
                    here.grow(k);
                    itemstack.shrink(k);
                    if (itemstack.isEmpty()) {
                        markDirty();
                        return ItemStack.EMPTY;
                    }
                }
            }
        }
        if (itemstack.getCount() != stack.getCount()) markDirty();
        return itemstack;
    }

    @Override
    public ItemStack removeStackFromSlot(int index) {
        var live = mcc$live();
        if (live != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(live.removeItemNoUpdate(index));
        ItemStack s = getStackInSlot(index);
        if (s.isEmpty()) return ItemStack.EMPTY;
        inventoryContents.set(index, ItemStack.EMPTY);
        return s;
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        var live = mcc$live();
        if (live == null) inventoryContents.set(index, stack);
        else live.setItem(index, org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModernLive(stack));
        if (!stack.isEmpty() && stack.getCount() > getInventoryStackLimit()) {
            stack.setCount(getInventoryStackLimit());
            if (live != null) live.getItem(index).setCount(getInventoryStackLimit()); // it may hold a copy
        }
        markDirty();
    }

    @Override
    public int getSizeInventory() {
        var live = mcc$live();
        return live != null ? live.getContainerSize() : slotsCount;
    }

    @Override
    public boolean isEmpty() {
        var live = mcc$live();
        if (live != null) return live.isEmpty();
        for (ItemStack s : inventoryContents) if (!s.isEmpty()) return false;
        return true;
    }

    @Override
    public String getName() {
        String live = hasCustomName ? null : mcc$liveName();
        return live != null ? live : inventoryTitle;
    }

    @Override
    public boolean hasCustomName() {
        return hasCustomName || mcc$liveName() != null;
    }

    public void setCustomName(String name) {
        this.hasCustomName = true;
        this.inventoryTitle = name;
    }

    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        return hasCustomName() ? new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(getName())
                : new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation(getName());
    }

    @Override
    public int getInventoryStackLimit() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.stackLimit(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.LIMIT_BASIC, 64); // coremod hook site (no-op unless listed)
    }

    @Override
    public void markDirty() {
        var live = mcc$live();
        if (live != null) live.setChanged();
        if (changeListeners != null) for (IInventoryChangedListener l : changeListeners) l.onInventoryChanged(this);
    }

    @Override
    public boolean isUsableByPlayer(EntityPlayer player) {
        return true;
    }

    @Override
    public void openInventory(EntityPlayer player) {
    }

    @Override
    public void closeInventory(EntityPlayer player) {
    }

    @Override
    public boolean isItemValidForSlot(int index, ItemStack stack) {
        return true;
    }

    @Override
    public int getField(int id) {
        return 0;
    }

    @Override
    public void setField(int id, int value) {
    }

    @Override
    public int getFieldCount() {
        return 0;
    }

    @Override
    public void clear() {
        var live = mcc$live();
        if (live != null) live.clearContent();
        else inventoryContents.clear();
    }
}
