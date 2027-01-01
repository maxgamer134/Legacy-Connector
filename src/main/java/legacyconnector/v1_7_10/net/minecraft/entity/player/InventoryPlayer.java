package legacyconnector.v1_7_10.net.minecraft.entity.player;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import net.minecraft.world.entity.player.Inventory;

/**
 * View over the modern player {@link Inventory}. Slot layout is identical (36 main + 4 armor in 1.7.10; modern
 * adds the offhand as slot 40, which legacy code never addresses). {@code mainInventory}/{@code armorInventory}
 * are snapshot arrays of live stack views: element reads and stack mutations work; an element a mod assigns in the method that read
 * the array reaches the slot too, as do {@code System.arraycopy} into it and {@code Arrays.fill} (the loader's SlotArrayWrites,
 * {@link #mcc$storeSlot}, {@link #mcc$arraycopy}, {@link #mcc$fill}).
 */
public class InventoryPlayer implements IInventory {
    @Deprecated
    public ItemStack[] mainInventory;
    @Deprecated
    public ItemStack[] armorInventory;
    @Deprecated
    public int currentItem;
    public EntityPlayer player;
    /** Phantom field: the stack on the cursor ({@link #mcc$get$itemStack}; mods reach it by field position). */
    @Deprecated
    private ItemStack itemStack;
    public boolean inventoryChanged;

    private Inventory mcc$inv;

    /** The player's world was left: the slots stay as they are, without the game's player. */
    void mcc$left() {
        Inventory own = new Inventory(null);
        // into the lists themselves: a mod's hook on Inventory.setItem reads the inventory's player, which this one has none
        copy(mcc$inv.items, own.items);
        copy(mcc$inv.armor, own.armor);
        copy(mcc$inv.offhand, own.offhand);
        own.selected = mcc$inv.selected;
        mcc$inv = own;
    }

    private static <T> void copy(java.util.List<T> from, java.util.List<T> to) {
        for (int i = 0; i < Math.min(from.size(), to.size()); i++) to.set(i, from.get(i));
    }

    public InventoryPlayer(EntityPlayer player) {
        this.player = player;
        // vanilla accepts a null player (an AI proxy of a fake player builds a detached inventory before it has one)
        this.mcc$inv = player == null ? new Inventory(null) : player.mcc$player().getInventory();
    }

    /** The modern slot of a 1.7.10 one: the selected slot is the off hand while an item there runs its code ({@code ActingHand.offSlot}). */
    private int mcc$at(int slot) {
        return slot >= 0 && slot == org.kylebeep.legacyconnector.core.ActingHand.offSlot(mcc$inv.player) ? Inventory.SLOT_OFFHAND : slot;
    }

    public static ItemStack[] mcc$get$mainInventory(InventoryPlayer inv) {
        ItemStack[] out = new ItemStack[36];
        for (int i = 0; i < 36; i++) out[i] = ItemStack.mcc$wrap(inv.mcc$inv.items.get(i));
        int off = org.kylebeep.legacyconnector.core.ActingHand.offSlot(inv.mcc$inv.player);
        if (off >= 0 && off < 36) out[off] = ItemStack.mcc$wrap(inv.mcc$inv.getItem(Inventory.SLOT_OFFHAND));
        return out;
    }

    public static ItemStack[] mcc$get$armorInventory(InventoryPlayer inv) {
        ItemStack[] out = new ItemStack[4];
        for (int i = 0; i < 4; i++) out[i] = org.kylebeep.legacyconnector.v1_7_10.bridge.ModelHookArmor.seen(ItemStack.mcc$wrap(inv.mcc$inv.armor.get(i)), i);
        return out;
    }

    /** The main slots for a method that assigns elements of the array: {@link #mcc$storeSlot} finds this inventory by it. */
    public static ItemStack[] mcc$live$mainInventory(InventoryPlayer inv) {
        return org.kylebeep.legacyconnector.core.SnapshotArrays.remember(mcc$get$mainInventory(inv), inv);
    }

    public static ItemStack[] mcc$live$armorInventory(InventoryPlayer inv) {
        return org.kylebeep.legacyconnector.core.SnapshotArrays.remember(mcc$get$armorInventory(inv), inv);
    }

    /** {@code array[index] = stack} on a slot array: 1.7.10's arrays were the storage, so the inventory's slot takes the stack (null empties it). */
    public static void mcc$storeSlot(ItemStack[] array, int index, ItemStack stack) {
        array[index] = stack;
        if (org.kylebeep.legacyconnector.core.SnapshotArrays.owner(array) instanceof InventoryPlayer inv) {
            if (array.length != 4 && inv.mcc$at(index) != index) {
                inv.mcc$inv.offhand.set(0, ItemStack.mcc$toModern(stack));
                return;
            }
            var slots = array.length == 4 ? inv.mcc$inv.armor : inv.mcc$inv.items;
            slots.set(index, ItemStack.mcc$toModern(stack));
        }
    }

    /** {@code System.arraycopy} into a slot array: the slots copied over take their stacks. */
    public static void mcc$arraycopy(Object source, int from, Object target, int to, int length) {
        System.arraycopy(source, from, target, to, length);
        if (target instanceof ItemStack[] array) mcc$stored(array, to, to + length);
    }

    public static void mcc$fill(Object[] array, Object stack) {
        mcc$fill(array, 0, array.length, stack);
    }

    public static void mcc$fill(Object[] array, int from, int to, Object stack) {
        java.util.Arrays.fill(array, from, to, stack);
        if (array instanceof ItemStack[] slots) mcc$stored(slots, from, to);
    }

    private static void mcc$stored(ItemStack[] array, int from, int to) {
        if (org.kylebeep.legacyconnector.core.SnapshotArrays.owner(array) == null) return;
        for (int i = from; i < to; i++) mcc$storeSlot(array, i, array[i]);
    }

    public static ItemStack mcc$get$itemStack(InventoryPlayer inv) {
        return inv.player == null ? null : inv.getItemStack();
    }

    public static void mcc$set$itemStack(InventoryPlayer inv, ItemStack stack) {
        if (inv.player != null) inv.setItemStack(stack);
    }

    public static int mcc$get$currentItem(InventoryPlayer inv) {
        return inv.mcc$inv.selected;
    }

    public static void mcc$set$currentItem(InventoryPlayer inv, int slot) {
        inv.mcc$inv.selected = slot;
    }

    public ItemStack getCurrentItem() {
        ItemStack held = ItemStack.mcc$wrap(mcc$at(mcc$inv.selected) == Inventory.SLOT_OFFHAND ? mcc$inv.getItem(Inventory.SLOT_OFFHAND) : mcc$inv.getSelected());
        var site = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.CURRENT_ITEM; // coremod hook site (no-op unless listed)
        return site.listed() && site.active() ? (ItemStack) site.modify(0, held, this) : held;
    }

    public static int getHotbarSize() {
        return 9;
    }

    public int getFirstEmptyStack() {
        int off = org.kylebeep.legacyconnector.core.ActingHand.offSlot(mcc$inv.player);
        if (off < 0) return org.kylebeep.legacyconnector.core.UsedUpHand.keeping(mcc$inv, mcc$inv::getFreeSlot);
        for (int i = 0; i < 36; i++) { // what the off hand holds has the selected slot
            if (mcc$inv.getItem(mcc$at(i)).isEmpty() && !org.kylebeep.legacyconnector.core.UsedUpHand.holds(mcc$inv, mcc$at(i))) return i;
        }
        return -1;
    }

    public int getInventorySlotContainItem(Item item) {
        // the vanilla arrow stands for every arrow (tipped, spectral, modern mods'): 1.7.10 had only the one
        boolean arrow = org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710.isArrowQuery(item);
        for (int i = 0; i < 36; i++) if (mcc$holds(mcc$at(i), item, arrow)) return i;
        return -1;
    }

    private boolean mcc$holds(int modernSlot, Item item, boolean arrow) {
        var stack = mcc$inv.getItem(modernSlot);
        // an empty slot is null in 1.7.10; wrapping a stack just shrunk to 0 would give its live count-0 view
        if (stack.isEmpty()) return false;
        if (arrow) return org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710.isAmmo(stack);
        ItemStack s = ItemStack.mcc$wrap(stack);
        return s != null && s.getItem() == item;
    }

    /** The modern slot of {@link #getInventorySlotContainItem}, or the main hand's own while the off hand stands for it: what a player holds there is his too. */
    private int mcc$slotWith(Item item) {
        int slot = getInventorySlotContainItem(item);
        if (slot >= 0) return mcc$at(slot);
        int off = org.kylebeep.legacyconnector.core.ActingHand.offSlot(mcc$inv.player);
        return off >= 0 && mcc$holds(off, item, false) ? off : -1;
    }

    public boolean consumeInventoryItem(Item item) {
        // a bow using up "an arrow": any arrow, picked like a modern bow picks it; the arrow it spawns becomes that one (ArrowAmmo1710)
        if (org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710.isArrowQuery(item)) return org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710.consume(mcc$inv);
        int slot = mcc$slotWith(item);
        if (slot < 0) return false;
        // 1.7.10: if (--stackSize <= 0) mainInventory[slot] = null
        mcc$inv.getItem(slot).shrink(1);
        if (mcc$inv.getItem(slot).isEmpty()) mcc$inv.setItem(slot, net.minecraft.world.item.ItemStack.EMPTY);
        return true;
    }

    public boolean hasItem(Item item) {
        if (org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710.isArrowQuery(item)) return org.kylebeep.legacyconnector.v1_7_10.entity.ArrowAmmo1710.has(mcc$inv);
        return mcc$slotWith(item) >= 0;
    }

    public boolean hasItemStack(ItemStack stack) {
        if (stack == null) return false;
        // the item and its damage: a name or other data on it does not count
        for (int i = 0; i < 41; i++) { // the off hand too: what a player has there is with him
            ItemStack held = ItemStack.mcc$wrap(mcc$inv.getItem(i));
            if (held != null && held.isItemEqual(stack)) return true;
        }
        return false;
    }

    public boolean addItemStackToInventory(ItemStack stack) {
        if (stack == null) return false;
        var modern = stack.mcc$modern();
        return org.kylebeep.legacyconnector.core.UsedUpHand.giving(mcc$inv, modern, false, () -> mcc$inv.add(modern));
    }

    /** {@code canHarvestBlock}: a block that needs no tool, else what the held stack says (nothing with an empty hand). */
    public boolean func_146025_b(Block block) {
        if (block.getMaterial().isToolNotRequired()) return true;
        ItemStack held = getCurrentItem();
        return held != null && held.canItemHarvestBlock(block);
    }

    public ItemStack armorItemInSlot(int slot) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.ModelHookArmor.seen(ItemStack.mcc$wrap(mcc$inv.armor.get(slot)), slot);
    }

    public int getTotalArmorValue() {
        return org.kylebeep.legacyconnector.v1_7_10.entity.WornArmour1710.points(player.mcc$player());
    }

    public void dropAllItems() {
        mcc$inv.dropAll();
    }

    /** A tick of what the player carries: the main slots' stacks, then the armour's. The game's own tick does this too; a mod calls it for one more. */
    public void decrementAnimations() {
        if (player == null) return;
        var world = legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(player);
        ItemStack[] main = mcc$get$mainInventory(this);
        for (int i = 0; i < main.length; i++) if (main[i] != null) main[i].updateAnimation(world, player, i, mcc$get$currentItem(this) == i);
        for (ItemStack worn : mcc$get$armorInventory(this)) if (worn != null) worn.getItem().onArmorTick(world, player, worn);
    }

    public void changeCurrentItem(int direction) {
        mcc$inv.swapPaint(direction);
    }

    public ItemStack getItemStack() {
        return ItemStack.mcc$wrap(player.mcc$player().containerMenu.getCarried());
    }

    public void setItemStack(ItemStack stack) {
        player.mcc$player().containerMenu.setCarried(ItemStack.mcc$toModern(stack));
    }

    public NBTTagList writeToNBT(NBTTagList list) {
        if (player == null) {
            // detached (no player, so the modern save has no registry access): 1.7.10's own format, Slot 0-35 main, 100-103 armor
            for (int i = 0; i < 40; i++) {
                if (mcc$inv.getItem(i).isEmpty()) continue;
                legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
                tag.setByte("Slot", (byte) (i < 36 ? i : i - 36 + 100));
                ItemStack.mcc$wrap(mcc$inv.getItem(i)).writeToNBT(tag);
                list.appendTag(tag);
            }
            return list;
        }
        mcc$inv.save(list.mcc$modern());
        return list;
    }

    public void readFromNBT(NBTTagList list) {
        // each entry in the shape it has: 1.7.10's (a list a mod wrote or kept) or the present one (a player's list)
        for (int i = 0; i < mcc$inv.getContainerSize(); i++) mcc$inv.setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
        for (int i = 0; i < list.tagCount(); i++) {
            legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound tag = list.getCompoundTagAt(i);
            int slot = tag.getByte("Slot") & 255;
            var entry = org.kylebeep.legacyconnector.core.OldStackTags.handedOut(tag.mcc$modern(),
                    old -> ItemStack.mcc$toModern(ItemStack.loadItemStackFromNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(old))),
                    org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext::provider);
            if (entry == null) continue;
            ItemStack stack = ItemStack.loadItemStackFromNBT(entry == tag.mcc$modern() ? tag : new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(entry));
            if (stack == null) continue;
            if (slot < 36) mcc$inv.setItem(slot, stack.mcc$modern());
            else if (slot >= 100 && slot < 104) mcc$inv.setItem(slot - 100 + 36, stack.mcc$modern());
            else if (slot == 150) mcc$inv.setItem(Inventory.SLOT_OFFHAND, stack.mcc$modern());
        }
    }

    public void copyInventory(InventoryPlayer other) {
        // copies: the other inventory's stacks stay its own
        for (int i = 0; i < mcc$inv.getContainerSize(); i++) mcc$inv.setItem(i, other.mcc$inv.getItem(i).copy());
        mcc$inv.selected = other.mcc$inv.selected;
    }

    // ------------------------------------------------------------------ IInventory

    @Override
    public int getSizeInventory() {
        return 40;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return ItemStack.mcc$wrap(mcc$inv.getItem(mcc$at(slot)));
    }

    @Override
    public ItemStack decrStackSize(int slot, int amount) {
        return ItemStack.mcc$take(mcc$inv, mcc$at(slot), amount);
    }

    @Override
    public ItemStack getStackInSlotOnClosing(int slot) {
        return ItemStack.mcc$wrap(mcc$inv.removeItemNoUpdate(mcc$at(slot)));
    }

    @Override
    public void setInventorySlotContents(int slot, ItemStack stack) {
        mcc$inv.setItem(mcc$at(slot), ItemStack.mcc$toModern(stack));
    }

    @Override
    public String getInventoryName() {
        return "container.inventory";
    }

    @Override
    public boolean hasCustomInventoryName() {
        return false;
    }

    @Override
    public int getInventoryStackLimit() {
        // 64 as before 1.21: the modern player inventory answers 99, and a legacy container that asks only the inventory (Forestry's shift-click)
        // made stacks of 99
        return Math.min(64, mcc$inv.getMaxStackSize());
    }

    @Override
    public void markDirty() {
        mcc$inv.setChanged();
    }

    @Override
    public boolean isUseableByPlayer(EntityPlayer p) {
        return mcc$inv.stillValid(p.mcc$player());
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

    /** Removes up to {@code count} (all when negative) of an item, ignoring the metadata when {@code meta} is negative; returns how many went. */
    public int clearInventory(legacyconnector.v1_7_10.net.minecraft.item.Item item, int meta) {
        int removed = 0;
        for (int i = 0; i < getSizeInventory(); i++) {
            legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack = getStackInSlot(i);
            if (stack == null) continue;
            if (item != null && stack.getItem() != item) continue;
            if (meta > -1 && stack.getItemDamage() != meta) continue;
            removed += legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(stack);
            setInventorySlotContents(i, null);
        }
        // the stack on the cursor too
        ItemStack held = player == null ? null : getItemStack();
        if (held != null && (item == null || held.getItem() == item) && (meta <= -1 || held.getItemDamage() == meta)) {
            removed += ItemStack.mcc$get$stackSize(held);
            setItemStack(null);
        }
        return removed;
    }

    /** The slot of the first stack of the item with exactly that damage value (metadata), or -1. */
    public int getInventorySlotContainItemAndDamage(Item item, int meta) {
        for (int i = 0; i < 36; i++) {
            if (mcc$inv.getItem(mcc$at(i)).isEmpty()) continue;
            ItemStack s = ItemStack.mcc$wrap(mcc$inv.getItem(mcc$at(i)));
            if (s != null && s.getItem() == item && s.getItemDamage() == meta) return i;
        }
        return -1;
    }

    /**
     * Picks the item for the player's hand (pick block): selects its hotbar slot, and in creative puts a new stack of it into the first
     * empty hotbar slot (or the selected one) when none is there.
     */
    public void setCurrentItem(Item item, int meta, boolean useMeta, boolean creative) {
        currentItemStack = getCurrentItem();
        int slot = useMeta ? getInventorySlotContainItemAndDamage(item, meta) : getInventorySlotContainItem(item);
        if (slot >= 0 && slot < 9) {
            mcc$inv.selected = slot;
        } else if (creative && item != null) {
            int empty = getFirstEmptyStack();
            if (empty >= 0 && empty < 9) mcc$inv.selected = empty;
            func_70439_a(item, meta);
        }
    }

    /** Damages every worn piece of armour by a quarter of the damage taken (at least 1). */
    public void damageArmor(float damage) {
        damage /= 4.0F;
        if (damage < 1.0F) damage = 1.0F;
        for (int i = 0; i < 4; i++) {
            ItemStack piece = armorItemInSlot(i);
            if (piece != null && piece.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemArmor) {
                piece.damageItem((int) damage, player);
            }
        }
    }

    /** How fast the held item mines the block (1 with an empty hand). */
    public float getStrVsBlock(Block block) {
        ItemStack held = getCurrentItem();
        return held == null ? 1.0F : held.getStrVsBlock(block);
    }

    /** What was held when {@link #setCurrentItem} was called last. */
    private ItemStack currentItemStack;

    /**
     * Creative pick: the item goes to the selected slot as a new stack, traded with the slot that has it, else as one item. A tool or armour without enchantments
     * that was held at the last {@link #setCurrentItem} and is selected still stays.
     */
    public void func_70439_a(Item item, int meta) {
        if (item == null) return;
        int selected = mcc$get$currentItem(this);
        if (currentItemStack != null && currentItemStack.isItemEnchantable()
                && getInventorySlotContainItemAndDamage(currentItemStack.getItem(), currentItemStack.getItemDamageForDisplay()) == selected) return;
        int slot = getInventorySlotContainItemAndDamage(item, meta);
        int size = 1;
        if (slot >= 0) {
            size = ItemStack.mcc$get$stackSize(getStackInSlot(slot));
            setInventorySlotContents(slot, getStackInSlot(selected));
        }
        setInventorySlotContents(selected, new ItemStack(item, size, meta));
    }
}
