package legacyconnector.v1_12_2.net.minecraft.entity.player;

import legacyconnector.v1_12_2.net.minecraft.inventory.IInventory;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import net.minecraft.world.entity.player.Inventory;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.entity.LiveStacks1122;

/**
 * A view of the modern player inventory. The slot layout is the same (0-35 main with 0-8 the hotbar, 36-39 armor from the boots up,
 * 40 the off hand). The stacks handed out are live ({@link LiveStacks1122}): changing one changes the slot, and the
 * {@code mainInventory}/{@code armorInventory}/{@code offHandInventory} lists read and write the slots.
 */
public class InventoryPlayer implements IInventory {
    @Deprecated
    public NonNullList<ItemStack> mainInventory;
    @Deprecated
    public NonNullList<ItemStack> armorInventory;
    @Deprecated
    public NonNullList<ItemStack> offHandInventory;
    @Deprecated
    public int currentItem;
    /** Phantom: redirected to {@link #mcc$get$allInventories}. */
    @Deprecated
    public java.util.List<NonNullList<ItemStack>> allInventories;
    public EntityPlayer player;
    private NonNullList<ItemStack> mcc$main;
    private NonNullList<ItemStack> mcc$armor;
    private NonNullList<ItemStack> mcc$offhand;

    /**
     * Detached mode ({@code new InventoryPlayer(null)}, as mods keep a second inventory for a bound item or a corpse): the 41 slots
     * live here (0-35 main, 36-39 armor, 40 off hand) and nothing reaches a player. The inventory of a player in a world without a level of the game is one too.
     */
    private ItemStack[] mcc$own;
    private int mcc$ownSelected;
    private int mcc$ownChanged;
    private ItemStack mcc$ownHeld = ItemStack.EMPTY;

    public InventoryPlayer(EntityPlayer player) {
        this.player = player;
        if (player == null) {
            mcc$own = new ItemStack[41];
            java.util.Arrays.fill(mcc$own, ItemStack.EMPTY);
        }
    }

    /** The slots of its own, or null when a player of the game has them. */
    private ItemStack[] own() {
        if (player == null || player.mcc$entity != null) return mcc$ownOfPlayer ? null : mcc$own;
        if (mcc$own == null) {
            mcc$own = new ItemStack[41];
            java.util.Arrays.fill(mcc$own, ItemStack.EMPTY);
            mcc$ownOfPlayer = true;
        }
        return mcc$own;
    }

    private boolean mcc$ownOfPlayer;

    /** The player's world was left: the slots stay as they are, without the game's player. */
    void mcc$left() {
        if (own() != null) return;
        ItemStack[] own = new ItemStack[41];
        for (int i = 0; i < own.length; i++) own[i] = view(i);
        mcc$ownSelected = inv().selected;
        mcc$slots = null;
        mcc$own = own;
    }

    private Inventory inv() {
        if (own() != null) throw new IllegalStateException("A detached InventoryPlayer (created without a player) has no player inventory behind it");
        return player.mcc$player().getInventory();
    }

    private LiveStacks1122.InventorySlot[] mcc$slots;

    private LiveStacks1122.Slot slot(int index) {
        Inventory inv = inv();
        if (index < 0 || index >= 41) return new LiveStacks1122.InventorySlot(inv, index);
        if (mcc$slots == null) mcc$slots = new LiveStacks1122.InventorySlot[41];
        var known = mcc$slots[index];
        return known != null && known.inventory() == inv ? known : (mcc$slots[index] = new LiveStacks1122.InventorySlot(inv, index));
    }

    private ItemStack view(int index) {
        if (own() != null) return mcc$own[index];
        return LiveStacks1122.view(player.mcc$entity, LiveStacks1122.InventorySlot.key(index), slot(index));
    }

    private void put(int index, ItemStack stack) {
        if (own() != null) {
            mcc$own[index] = stack == null ? ItemStack.EMPTY : stack;
            return;
        }
        LiveStacks1122.put(player.mcc$entity, LiveStacks1122.InventorySlot.key(index), slot(index), stack == null ? ItemStack.EMPTY : stack);
    }

    /** A list over a range of the inventory's slots. */
    private final class SlotList extends java.util.AbstractList<ItemStack> {
        private final int start;
        private final int size;

        SlotList(int start, int size) {
            this.start = start;
            this.size = size;
        }

        @Override
        public ItemStack get(int index) {
            if (index < 0 || index >= size) throw new IndexOutOfBoundsException(index);
            return view(start + index);
        }

        @Override
        public ItemStack set(int index, ItemStack element) {
            ItemStack old = get(index);
            put(start + index, element);
            return old;
        }

        @Override
        public int size() {
            return size;
        }
    }

    private static final class LiveList extends NonNullList<ItemStack> {
        LiveList(java.util.List<ItemStack> delegate) {
            super(delegate, ItemStack.EMPTY);
        }
    }

    public static NonNullList<ItemStack> mcc$get$mainInventory(InventoryPlayer inv) {
        if (inv.mcc$main == null) inv.mcc$main = new LiveList(inv.new SlotList(0, 36));
        return inv.mcc$main;
    }

    public static NonNullList<ItemStack> mcc$get$armorInventory(InventoryPlayer inv) {
        if (inv.mcc$armor == null) inv.mcc$armor = new LiveList(inv.new SlotList(36, 4));
        return inv.mcc$armor;
    }

    public static NonNullList<ItemStack> mcc$get$offHandInventory(InventoryPlayer inv) {
        if (inv.mcc$offhand == null) inv.mcc$offhand = new LiveList(inv.new SlotList(40, 1));
        return inv.mcc$offhand;
    }

    public static java.util.List<NonNullList<ItemStack>> mcc$get$allInventories(InventoryPlayer inv) {
        return java.util.List.of(mcc$get$mainInventory(inv), mcc$get$armorInventory(inv), mcc$get$offHandInventory(inv));
    }

    /** Counts the inventory's stacks (and the off hand's) for the recipe book. */
    public void fillStackedContents(legacyconnector.v1_12_2.net.minecraft.client.util.RecipeItemHelper helper, boolean offHand) {
        for (ItemStack stack : mcc$get$mainInventory(this)) helper.accountStack(stack);
        if (offHand) helper.accountStack(mcc$get$offHandInventory(this).get(0));
    }

    public void damageArmor(float damage) {
        var p = player == null ? null : player.mcc$player();
        if (p == null || damage <= 0) return;
        // as 1.12.2: a quarter of the damage, at least 1, to every damageable armour piece
        int amount = Math.max(1, (int) (damage / 4.0F));
        for (var slot : new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.HEAD}) {
            var stack = p.getItemBySlot(slot);
            if (stack.isDamageableItem()) stack.hurtAndBreak(org.kylebeep.legacyconnector.v1_12_2.adapter.OwnWear1122.hit(stack, amount), p, slot);
        }
    }

    /** Phantom field: how many times the inventory changed (the modern inventory's change counter, which the crafting views poll). */
    @Deprecated
    public int timesChanged;

    private static final java.lang.reflect.Field MCC$TIMES_CHANGED = mcc$timesChangedField();

    private static java.lang.reflect.Field mcc$timesChangedField() {
        try {
            return net.neoforged.fml.util.ObfuscationReflectionHelper.findField(Inventory.class, "timesChanged");
        } catch (RuntimeException e) {
            return null;
        }
    }

    public static int mcc$get$timesChanged(InventoryPlayer inv) {
        if (inv.own() != null) return inv.mcc$ownChanged;
        if (MCC$TIMES_CHANGED == null) return 0;
        try {
            return MCC$TIMES_CHANGED.getInt(inv.inv());
        } catch (IllegalAccessException e) {
            return 0;
        }
    }

    public static void mcc$set$timesChanged(InventoryPlayer inv, int v) {
        if (inv.own() != null) {
            inv.mcc$ownChanged = v;
            return;
        }
        if (MCC$TIMES_CHANGED == null) return;
        try {
            MCC$TIMES_CHANGED.setInt(inv.inv(), v);
        } catch (IllegalAccessException e) {
            // keeps the counter
        }
    }

    public static int mcc$get$currentItem(InventoryPlayer inv) {
        if (inv.own() != null) return inv.mcc$ownSelected;
        return inv.inv().selected;
    }

    public static void mcc$set$currentItem(InventoryPlayer inv, int slot) {
        if (inv.own() != null) {
            if (slot >= 0 && slot < 9) inv.mcc$ownSelected = slot;
            return;
        }
        if (Inventory.isHotbarSlot(slot)) inv.inv().selected = slot;
    }

    public ItemStack getCurrentItem() {
        int sel = own() != null ? mcc$ownSelected : inv().selected;
        return isHotbar(sel) ? view(sel) : ItemStack.EMPTY;
    }

    public static int getHotbarSize() {
        return 9;
    }

    public static boolean isHotbar(int index) {
        return index >= 0 && index < 9;
    }

    /** The first slot holding a stack the given one can merge into (selected slot and offhand first), or -1. */
    public int storeItemStack(ItemStack stack) {
        if (own() != null && stack != null) {
            if (canMergeStacks(getStackInSlot(mcc$ownSelected), stack)) return mcc$ownSelected;
            if (canMergeStacks(mcc$own[40], stack)) return 40;
            for (int i = 0; i < 36; i++) if (canMergeStacks(mcc$own[i], stack)) return i;
            return -1;
        }
        return stack == null || stack.isEmpty() ? -1 : inv().getSlotWithRemainingSpace(Stacks1122.toModern(stack));
    }

    /** Stores as much of the stack as fits in one slot (a mergeable one, else an empty one); returns the count left over. */
    public int storePartialItemStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return 0;
        if (own() != null) {
            int slot = storeItemStack(stack);
            if (slot == -1) slot = getFirstEmptyStack();
            return slot == -1 ? stack.getCount() : mcc$addResource(slot, stack);
        }
        Inventory inv = inv();
        return org.kylebeep.legacyconnector.v1_12_2.entity.LentHand.withHeld(inv, () -> mcc$storePartial(inv, stack));
    }

    /** Detached mode: what fits goes into the slot; the count that is left over. */
    private int mcc$addResource(int slot, ItemStack stack) {
        int count = stack.getCount();
        ItemStack there = getStackInSlot(slot);
        if (there.isEmpty()) {
            there = stack.copy();
            there.setCount(0);
            setInventorySlotContents(slot, there);
        }
        int moved = Math.min(count, Math.min(there.getMaxStackSize(), getInventoryStackLimit()) - there.getCount());
        if (moved == 0) return count;
        there.grow(moved);
        there.setAnimationsToGo(5);
        return count - moved;
    }

    private static boolean mcc$same(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && (!a.getHasSubtypes() || a.getMetadata() == b.getMetadata()) && ItemStack.areItemStackTagsEqual(a, b);
    }

    private static int mcc$storePartial(Inventory inv, ItemStack stack) {
        int count = stack.getCount();
        var modern = Stacks1122.toModern(stack);
        int slot = inv.getSlotWithRemainingSpace(modern);
        if (slot == -1) slot = inv.getFreeSlot();
        if (slot == -1) return count;
        var current = inv.getItem(slot);
        int limit = Math.min(modern.getMaxStackSize(), inv.getMaxStackSize());
        if (current.isEmpty()) {
            int moved = Math.min(count, limit);
            inv.setItem(slot, modern.copyWithCount(moved));
            inv.getItem(slot).setPopTime(5);
            return count - moved;
        }
        int moved = Math.min(count, Math.min(current.getMaxStackSize(), inv.getMaxStackSize()) - current.getCount());
        if (moved <= 0) return count;
        current.grow(moved);
        current.setPopTime(5);
        return count - moved;
    }

    /** Whether the selected item harvests the block (or the block needs no tool). */
    public boolean canHarvestBlock(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (own() != null && state != null) {
            ItemStack tool = getCurrentItem();
            return state.getMaterial().isToolNotRequired() || !tool.isEmpty() && tool.canHarvestBlock(state);
        }
        // the tool alone: the player's own method asks this one and then posts the event
        return state == null || player.mcc$player().hasCorrectToolForDrops(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state));
    }

    public int getFirstEmptyStack() {
        if (own() != null) {
            for (int i = 0; i < 36; i++) if (mcc$own[i].isEmpty()) return i;
            return -1;
        }
        return org.kylebeep.legacyconnector.v1_12_2.entity.LentHand.withHeld(inv(), inv()::getFreeSlot);
    }

    public int getSlotFor(ItemStack stack) {
        if (own() != null && stack != null) {
            for (int i = 0; i < 36; i++) if (!mcc$own[i].isEmpty() && mcc$same(stack, mcc$own[i])) return i;
            return -1;
        }
        return stack == null ? -1 : inv().findSlotMatchingItem(Stacks1122.toModern(stack));
    }

    public int findSlotMatchingUnusedItem(ItemStack stack) {
        if (own() != null && stack != null) {
            for (int i = 0; i < 36; i++) {
                ItemStack s = mcc$own[i];
                if (!s.isEmpty() && mcc$same(stack, s) && !s.isItemDamaged() && !s.isItemEnchanted() && !s.hasDisplayName()) return i;
            }
            return -1;
        }
        return stack == null ? -1 : inv().findSlotMatchingUnusedItem(Stacks1122.toModern(stack));
    }

    public int getBestHotbarSlot() {
        if (own() != null) {
            for (int i = 0; i < 9; i++) if (mcc$own[(mcc$ownSelected + i) % 9].isEmpty()) return (mcc$ownSelected + i) % 9;
            for (int i = 0; i < 9; i++) if (!mcc$own[(mcc$ownSelected + i) % 9].isItemEnchanted()) return (mcc$ownSelected + i) % 9;
            return mcc$ownSelected;
        }
        return inv().getSuitableHotbarSlot();
    }

    public void setPickedItemStack(ItemStack stack) {
        if (own() != null) {
            int slot = getSlotFor(stack);
            if (isHotbar(slot)) {
                mcc$ownSelected = slot;
            } else if (slot != -1) {
                pickItem(slot);
            } else {
                mcc$ownSelected = getBestHotbarSlot();
                int free = mcc$own[mcc$ownSelected].isEmpty() ? -1 : getFirstEmptyStack();
                if (free != -1) mcc$own[free] = mcc$own[mcc$ownSelected];
                put(mcc$ownSelected, stack);
            }
            return;
        }
        inv().setPickedItem(Stacks1122.toModern(stack));
    }

    public void pickItem(int index) {
        if (own() != null) {
            mcc$ownSelected = getBestHotbarSlot();
            ItemStack before = mcc$own[mcc$ownSelected];
            mcc$own[mcc$ownSelected] = mcc$own[index];
            mcc$own[index] = before;
            return;
        }
        inv().pickSlot(index);
    }

    public boolean canMergeStacks(ItemStack a, ItemStack b) {
        return !a.isEmpty() && ItemStack.areItemsEqual(a, b) && ItemStack.areItemStackTagsEqual(a, b) && a.isStackable() && a.getCount() < a.getMaxStackSize()
                && a.getCount() < getInventoryStackLimit();
    }

    /** 1.8: whether any slot holds the item. */
    public boolean hasItem(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack s = getStackInSlot(i);
            if (s != null && !s.isEmpty() && s.getItem() == item) return true;
        }
        return false;
    }

    /** 1.8: takes one of the item from the first slot that has it. */
    public boolean consumeInventoryItem(legacyconnector.v1_12_2.net.minecraft.item.Item item) {
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack s = getStackInSlot(i);
            if (s != null && !s.isEmpty() && s.getItem() == item) {
                decrStackSize(i, 1);
                return true;
            }
        }
        return false;
    }

    public boolean hasItemStack(ItemStack stack) {
        if (own() != null) {
            if (stack == null || stack.isEmpty()) return false;
            for (ItemStack s : mcc$own) if (!s.isEmpty() && s.isItemEqual(stack)) return true;
            return false;
        }
        if (stack == null || stack.isEmpty()) return false;
        // the item and its damage: a name or other data on it does not count
        for (int i = 0; i < 41; i++) {
            ItemStack held = getStackInSlot(i);
            if (!held.isEmpty() && held.isItemEqual(stack)) return true;
        }
        return false;
    }

    public boolean addItemStackToInventory(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (own() != null) return add(-1, stack);
        LiveStacks1122.flushAll(); // what a mod just took from a slot makes room there
        var modern = Stacks1122.toModern(stack);
        boolean added = org.kylebeep.legacyconnector.v1_12_2.entity.LentHand.withHeld(inv(), () -> inv().add(modern));
        // vanilla shrank the passed stack by what fitted
        stack.setCount(modern.getCount());
        return added;
    }

    /**
     * Detached mode, as 1.12.2's {@code add}: a damaged item takes a slot for itself, others join stacks first. Which slot is asked of
     * {@link #storeItemStack} and {@link #getFirstEmptyStack}, which a mod's inventory may answer itself.
     */
    private boolean mcc$addOwn(int slot, ItemStack stack) {
        boolean creative = player != null && PlayerCapabilities.mcc$get$isCreativeMode(EntityPlayer.mcc$get$capabilities(player));
        int before = stack.getCount();
        if (stack.isItemDamaged()) {
            if (slot == -1) slot = getFirstEmptyStack();
            if (slot >= 0) {
                ItemStack copy = stack.copy();
                copy.setAnimationsToGo(5);
                put(slot, copy);
            } else if (!creative) {
                return false;
            }
            stack.setCount(0);
            return true;
        }
        int last;
        do {
            last = stack.getCount();
            stack.setCount(slot == -1 ? storePartialItemStack(stack) : mcc$addResource(slot, stack));
        } while (!stack.isEmpty() && stack.getCount() < last);
        if (stack.getCount() == last && creative) {
            stack.setCount(0);
            return true;
        }
        return stack.getCount() < before;
    }

    /** Puts the stack into the given slot when it is empty (any free slot for -1); the stack is shrunk by what fitted. */
    public boolean add(int slot, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (own() != null) {
            return mcc$addOwn(slot, stack);
        }
        LiveStacks1122.flushAll();
        var modern = Stacks1122.toModern(stack);
        boolean added = slot < 0 ? org.kylebeep.legacyconnector.v1_12_2.entity.LentHand.withHeld(inv(), () -> inv().add(modern)) : inv().add(slot, modern);
        stack.setCount(modern.getCount());
        return added;
    }

    public void placeItemBackInInventory(legacyconnector.v1_12_2.net.minecraft.world.World world, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return;
        if (own() != null) {
            if (world.isRemote) return;
            while (!stack.isEmpty()) {
                int slot = storeItemStack(stack);
                if (slot == -1) slot = getFirstEmptyStack();
                if (slot == -1) {
                    if (player != null) player.dropItem(stack, false);
                    return;
                }
                if (!add(slot, stack.splitStack(stack.getMaxStackSize() - getStackInSlot(slot).getCount()))) return;
            }
            return;
        }
        LiveStacks1122.flushAll();
        inv().placeItemBackInInventory(Stacks1122.toModern(stack));
    }

    public void deleteStack(ItemStack stack) {
        if (stack == null) return;
        if (own() != null) {
            for (int i = 0; i < 41; i++) if (mcc$own[i] == stack) mcc$own[i] = ItemStack.EMPTY;
            return;
        }
        Inventory inv = inv();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = view(i);
            if (s == stack) {
                put(i, ItemStack.EMPTY);
                return;
            }
        }
        inv.removeItem(Stacks1122.toModern(stack));
    }

    public ItemStack armorItemInSlot(int slot) {
        return slot >= 0 && slot < 4 ? view(36 + slot) : ItemStack.EMPTY;
    }

    /** Takes matching items, the one on the cursor last; a count of 0 only counts them, a negative one takes all. The tag, if any, has to be part of the stack's. */
    public int clearMatchingItems(Item item, int meta, int removeCount, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        int removed = 0;
        for (int i = 0; i < getSizeInventory(); i++) {
            ItemStack s = view(i);
            if (!mcc$matches(s, item, meta, tag)) continue;
            int take = removeCount <= 0 ? s.getCount() : Math.min(removeCount - removed, s.getCount());
            removed += take;
            if (removeCount != 0) {
                s.shrink(take);
                put(i, s.isEmpty() ? ItemStack.EMPTY : s);
            }
            if (removeCount > 0 && removed >= removeCount) return removed;
        }
        ItemStack held = getItemStack();
        if (!mcc$matches(held, item, meta, tag)) return removed;
        int take = removeCount <= 0 ? held.getCount() : Math.min(removeCount - removed, held.getCount());
        if (removeCount != 0) {
            held.shrink(take);
            setItemStack(held.isEmpty() ? ItemStack.EMPTY : held);
        }
        return removed + take;
    }

    private static boolean mcc$matches(ItemStack stack, Item item, int meta, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        return !stack.isEmpty() && (item == null || stack.getItem() == item) && (meta <= -1 || stack.mcc$rawDamage() == meta)
                && (tag == null || legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil.areNBTEquals(tag, stack.getTagCompound(), true));
    }

    public void dropAllItems() {
        if (own() != null) {
            clear();
            return;
        }
        inv().dropAll();
    }

    /** A tick of what the player carries: every list's stacks, then the armour's. The game's own tick does this too; a mod calls it for one more. */
    public void decrementAnimations() {
        if (player == null) return;
        var world = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$world(player);
        for (var list : mcc$get$allInventories(this)) {
            for (int i = 0; i < list.size(); i++) {
                ItemStack stack = list.get(i);
                if (!stack.isEmpty()) stack.updateAnimation(world, player, i, mcc$get$currentItem(this) == i);
            }
        }
        for (ItemStack worn : mcc$get$armorInventory(this)) if (!worn.isEmpty()) worn.getItem().onArmorTick(world, player, worn);
    }

    public void changeCurrentItem(int direction) {
        if (own() != null) {
            mcc$ownSelected = Math.floorMod(mcc$ownSelected - Integer.signum(direction), 9);
            return;
        }
        inv().swapPaint(direction);
    }

    /** The stack on the mouse cursor in the open container. */
    public ItemStack getItemStack() {
        if (own() != null) return mcc$ownHeld;
        var menu = player.mcc$player().containerMenu;
        return LiveStacks1122.view(player.mcc$entity, "carried", new LiveStacks1122.Slot() {
            @Override
            public net.minecraft.world.item.ItemStack get() {
                return menu.getCarried();
            }

            @Override
            public void set(net.minecraft.world.item.ItemStack stack) {
                menu.setCarried(stack);
            }
        });
    }

    public void setItemStack(ItemStack stack) {
        if (own() != null) {
            mcc$ownHeld = stack == null ? ItemStack.EMPTY : stack;
            return;
        }
        var menu = player.mcc$player().containerMenu;
        LiveStacks1122.put(player.mcc$entity, "carried", new LiveStacks1122.Slot() {
            @Override
            public net.minecraft.world.item.ItemStack get() {
                return menu.getCarried();
            }

            @Override
            public void set(net.minecraft.world.item.ItemStack s) {
                menu.setCarried(s);
            }
        }, stack == null ? ItemStack.EMPTY : stack);
    }

    public NBTTagList writeToNBT(NBTTagList list) {
        if (own() != null) {
            for (int i = 0; i < 41; i++) {
                if (mcc$own[i].isEmpty()) continue;
                // the format a player's inventory list has (EntityPlayer NBT holds 1.21 stacks): mods move lists between both kinds (Sync)
                list.mcc$modern().add(mcc$saveStack(mcc$own[i], (byte) (i < 36 ? i : i < 40 ? i - 36 + 100 : 150)));
            }
            return list;
        }
        LiveStacks1122.flushAll();
        inv().save(list.mcc$modern());
        return list;
    }

    public void readFromNBT(NBTTagList list) {
        if (own() != null) {
            java.util.Arrays.fill(mcc$own, ItemStack.EMPTY);
            for (int i = 0; i < list.tagCount(); i++) {
                legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag = list.getCompoundTagAt(i);
                int slot = tag.getByte("Slot") & 255;
                ItemStack stack = mcc$readStack(tag);
                if (stack.isEmpty()) continue;
                if (slot < 36) mcc$own[slot] = stack;
                else if (slot >= 100 && slot < 104) mcc$own[slot - 100 + 36] = stack;
                else if (slot == 150) mcc$own[40] = stack;
            }
            return;
        }
        LiveStacks1122.flushAll();
        inv().load(mcc$modernList(list));
    }

    private static boolean mcc$legacyEntry(net.minecraft.nbt.CompoundTag entry) {
        return entry.contains("Count") || !entry.contains("count") && !entry.contains("components") && entry.contains("tag");
    }

    /** One saved slot in either format: 1.21 ({@code count}, {@code components}: a player's list, EntityPlayer NBT) or 1.12 ({@code Count}, {@code Damage}, {@code tag}). */
    public static ItemStack mcc$readStack(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag) {
        var entry = tag.mcc$modern();
        if (mcc$legacyEntry(entry)) return new ItemStack(tag);
        var modern = net.minecraft.world.item.ItemStack.parseOptional(Stacks1122.registries(), entry);
        return modern.isEmpty() ? ItemStack.EMPTY : Stacks1122.fromModern(modern);
    }

    /** A slot entry in the 1.21 format, as {@link Inventory#save} writes it (components kept, see Stacks1122.toModern). */
    private static net.minecraft.nbt.CompoundTag mcc$saveStack(ItemStack stack, byte slot) {
        var modern = Stacks1122.toModern(stack);
        var entry = modern.isEmpty() ? new net.minecraft.nbt.CompoundTag() : org.kylebeep.legacyconnector.core.OldPlayerTags.save(modern, Stacks1122.registries());
        entry.putByte("Slot", slot);
        return entry;
    }

    /** The list as {@link Inventory#load} reads it: 1.12 entries (written by a mod or another inventory) become 1.21 ones. */
    private static net.minecraft.nbt.ListTag mcc$modernList(NBTTagList list) {
        var modern = list.mcc$modern();
        net.minecraft.nbt.ListTag fixed = null;
        for (int i = 0; i < modern.size(); i++) {
            if (!mcc$legacyEntry(modern.getCompound(i))) continue;
            if (fixed == null) fixed = modern.copy();
            var legacy = list.getCompoundTagAt(i);
            fixed.set(i, mcc$saveStack(new ItemStack(legacy), legacy.getByte("Slot")));
        }
        return fixed != null ? fixed : modern;
    }

    public void copyInventory(InventoryPlayer other) {
        if (own() != null || other.own() != null) {
            for (int i = 0; i < 41; i++) {
                ItemStack s = other.getStackInSlot(i);
                setInventorySlotContents(i, s.isEmpty() ? ItemStack.EMPTY : s.copy());
            }
            return;
        }
        LiveStacks1122.flushAll();
        inv().replaceWith(other.inv());
    }

    public int getTimesChanged() {
        if (own() != null) return mcc$ownChanged;
        return inv().getTimesChanged();
    }

    public float getDestroySpeed(legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state) {
        if (own() != null) {
            ItemStack tool = getCurrentItem();
            return tool.isEmpty() ? 1.0F : tool.getDestroySpeed(state);
        }
        return inv().getDestroySpeed(org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state));
    }

    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getDisplayName() {
        return new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation(getName());
    }

    /** The player's inventory as a Forge item handler (PlayerInvWrapper: 41 slots). */
    public legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandlerModifiable mcc$itemHandler(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        InventoryPlayer self = this;
        return new legacyconnector.v1_12_2.net.minecraftforge.items.IItemHandlerModifiable() {
            @Override
            public int getSlots() {
                return self.getSizeInventory();
            }

            @Override
            public ItemStack getStackInSlot(int slot) {
                return self.getStackInSlot(slot);
            }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (stack == null || stack.isEmpty()) return ItemStack.EMPTY;
                ItemStack existing = self.getStackInSlot(slot);
                int limit = Math.min(getSlotLimit(slot), stack.getMaxStackSize());
                if (!existing.isEmpty()) {
                    if (!ItemStack.areItemsEqual(existing, stack) || !ItemStack.areItemStackTagsEqual(existing, stack)) return stack;
                    limit -= existing.getCount();
                }
                if (limit <= 0) return stack;
                boolean reachedLimit = stack.getCount() > limit;
                if (!simulate) {
                    if (existing.isEmpty()) {
                        ItemStack put = stack.copy();
                        put.setCount(reachedLimit ? limit : stack.getCount());
                        self.setInventorySlotContents(slot, put);
                    } else {
                        existing.grow(reachedLimit ? limit : stack.getCount());
                        self.setInventorySlotContents(slot, existing);
                    }
                }
                if (!reachedLimit) return ItemStack.EMPTY;
                ItemStack rest = stack.copy();
                rest.setCount(stack.getCount() - limit);
                return rest;
            }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean simulate) {
                if (amount <= 0) return ItemStack.EMPTY;
                ItemStack existing = self.getStackInSlot(slot);
                if (existing.isEmpty()) return ItemStack.EMPTY;
                int take = Math.min(amount, existing.getMaxStackSize());
                if (simulate) {
                    ItemStack out = existing.copy();
                    out.setCount(Math.min(take, existing.getCount()));
                    return out;
                }
                return self.decrStackSize(slot, take);
            }

            @Override
            public int getSlotLimit(int slot) {
                return self.getInventoryStackLimit();
            }

            @Override
            public void setStackInSlot(int slot, ItemStack stack) {
                self.setInventorySlotContents(slot, stack);
            }
        };
    }

    // ------------------------------------------------------------------ IInventory

    @Override
    public int getSizeInventory() {
        if (own() != null) return 41;
        return inv().getContainerSize();
    }

    @Override
    public boolean isEmpty() {
        if (own() != null) {
            for (ItemStack s : mcc$own) if (!s.isEmpty()) return false;
            return true;
        }
        return inv().isEmpty();
    }

    @Override
    public ItemStack getStackInSlot(int index) {
        return index < 0 || index >= getSizeInventory() ? ItemStack.EMPTY : view(index);
    }

    @Override
    public ItemStack decrStackSize(int index, int count) {
        if (own() != null) {
            if (index < 0 || index >= 41 || mcc$own[index].isEmpty() || count <= 0) return ItemStack.EMPTY;
            ItemStack s = mcc$own[index];
            ItemStack out = s.copy();
            int n = Math.min(count, s.getCount());
            out.setCount(n);
            s.shrink(n);
            if (s.isEmpty()) mcc$own[index] = ItemStack.EMPTY;
            return out;
        }
        LiveStacks1122.flushAll();
        return Stacks1122.fromModern(inv().removeItem(index, count));
    }

    @Override
    public ItemStack removeStackFromSlot(int index) {
        if (own() != null) {
            if (index < 0 || index >= 41) return ItemStack.EMPTY;
            ItemStack s = mcc$own[index];
            mcc$own[index] = ItemStack.EMPTY;
            return s;
        }
        LiveStacks1122.flushAll();
        return Stacks1122.fromModern(inv().removeItemNoUpdate(index));
    }

    @Override
    public void setInventorySlotContents(int index, ItemStack stack) {
        if (index >= 0 && index < getSizeInventory()) put(index, stack);
    }

    @Override
    public int getInventoryStackLimit() {
        if (own() != null) return 64;
        return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.stackLimit(org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.LIMIT_PLAYER, inv().getMaxStackSize()); // coremod hook site (no-op unless listed)
    }

    @Override
    public void markDirty() {
        if (own() != null) {
            ++mcc$ownChanged;
            return;
        }
        inv().setChanged();
    }

    @Override
    public boolean isUsableByPlayer(EntityPlayer p) {
        if (own() != null) return false;
        return p != null && inv().stillValid(p.mcc$player());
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
        if (own() != null) {
            java.util.Arrays.fill(mcc$own, ItemStack.EMPTY);
            return;
        }
        inv().clearContent();
    }

    @Override
    public String getName() {
        return "container.inventory";
    }

    @Override
    public boolean hasCustomName() {
        return false;
    }
}
