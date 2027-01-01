package legacyconnector.v1_7_10.net.minecraft.inventory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.PlayerCapabilities;
import legacyconnector.v1_7_10.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.MathHelper;

/**
 * 1.7.10 container. Hosted by a modern {@code LegacyMenu}, which syncs with modern code and calls back here for the clicks
 * ({@link #slotClick}), {@link #canInteractWith}, {@link #onContainerClosed} and {@link #detectAndSendChanges} (progress bars). {@link #mergeItemStack} is the verbatim 1.7.10 algorithm.
 */
public abstract class Container {
    public List inventoryItemStacks = new ArrayList();
    public List inventorySlots = new ArrayList();
    public int windowId;
    protected List crafters = new ArrayList();
    private final Set<EntityPlayer> playerList = new HashSet<>();
    private short transactionID;
    /** The drag (quick craft) in progress: its mode (0 split evenly, 1 one each, 2 full stacks), stage and slots. */
    private int dragMode = -1;
    private int dragEvent;
    private final Set dragSlots = new HashSet();

    /** Public form of {@link #addSlotToContainer} for call redirects of other versions (1.2.5's {@code a(slot)}). */
    public Slot mcc$addSlot(Slot slot) {
        return addSlotToContainer(slot);
    }

    protected Slot addSlotToContainer(Slot slot) {
        slot.slotNumber = inventorySlots.size();
        inventorySlots.add(slot);
        inventoryItemStacks.add(null);
        return slot;
    }

    public void addCraftingToCrafters(ICrafting crafter) {
        if (crafters.contains(crafter)) throw new IllegalArgumentException("Listener already listening");
        crafters.add(crafter);
        crafter.sendContainerAndContentsToPlayer(this, getInventory());
        detectAndSendChanges();
    }

    /** Whether any listener is registered: change detection with none would cache the values nobody was told (see the menu host). */
    public boolean mcc$hasCrafters() {
        return !crafters.isEmpty();
    }

    /** Whether {@code crafter} already listens (the layer's own menu host adds the player unless the container did it, as fake-player GUIs do). */
    public boolean mcc$hasCrafter(ICrafting crafter) {
        return crafters.contains(crafter);
    }

    public void removeCraftingFromCrafters(ICrafting crafter) {
        crafters.remove(crafter);
    }

    public List getInventory() {
        List<ItemStack> out = new ArrayList<>();
        for (Object o : inventorySlots) out.add(((Slot) o).getStack());
        return out;
    }

    /** Tracks slot changes; actual slot syncing is done by the modern menu. Mods override to send progress bars. */
    public void detectAndSendChanges() {
        mcc$notifyCrafters();
    }

    /** Tells the listeners about the slots that changed since the last call. */
    protected final void mcc$notifyCrafters() {
        for (int i = 0; i < inventorySlots.size(); ++i) {
            ItemStack current = ((Slot) inventorySlots.get(i)).getStack();
            ItemStack previous = (ItemStack) inventoryItemStacks.get(i);
            if (!ItemStack.areItemStacksEqual(previous, current)) {
                previous = current == null ? null : current.copy();
                inventoryItemStacks.set(i, previous);
                for (Object c : crafters) ((ICrafting) c).sendSlotContents(this, i, previous);
            }
        }
    }

    /**
     * A click in the container (mode: 0 pickup, 1 quick move, 2 swap, 3 clone, 4 throw, 5 quick craft, 6 pickup all).
     * What 1.7.10 did, asking the slots as often and in the order it did, in a window as in a container no window shows (a mod's machine clicks in one of its
     * own). The hosting menu answers the few clicks that stay the modern game's (see {@code LegacyMenu.mcc$modernClick}).
     */
    public ItemStack slotClick(int slotId, int mouseButton, int mode, EntityPlayer player) {
        if (!(mcc$menu instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu menu)) {
            // a window's click was put to the coremods' hooks by its menu
            if (player.mcc$player() != null
                    && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.slotClickCanceled(this, slotId, mouseButton, mode, player.mcc$player())) return null;
            return mcc$click(slotId, mouseButton, mode, player);
        }
        if (menu.mcc$runsOldClicks()) return menu.mcc$modernClick(slotId, mouseButton, mode, player) ? null : mcc$click(slotId, mouseButton, mode, player);
        // the modern game does the click; the answer is the old one
        boolean left = (mouseButton == 0 || mouseButton == 1) && slotId >= 0 && slotId < inventorySlots.size();
        if (left && mode == 1) {
            ItemStack outer = mcc$told;
            mcc$told = null;
            try {
                menu.mcc$modernClick(slotId, mouseButton, mode, player);
                return mcc$told;
            } finally {
                mcc$told = outer;
            }
        }
        boolean answers = left && mode == 0;
        ItemStack before = answers ? ((Slot) inventorySlots.get(slotId)).getStack() : null;
        if (before != null) before = before.copy();
        menu.mcc$modernClick(slotId, mouseButton, mode, player);
        return before;
    }

    /** What the running shift-click answers: the stack its first {@link #transferStackInSlot} answered (the answers of the repeats were dropped). */
    private ItemStack mcc$told;

    /** The menu asked {@link #transferStackInSlot} for a shift-click and got {@code answer}. */
    public final void mcc$transferred(ItemStack answer) {
        if (mcc$told == null && answer != null) mcc$told = answer.copy();
    }

    private static boolean mcc$mayTake(Slot slot, EntityPlayer player) {
        var modern = player.mcc$player();
        Boolean hooks = modern == null ? null : org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.slotTake(slot, modern);
        return hooks != null ? hooks : slot.canTakeStack(player);
    }

    /** 1.7.10's slotClick. */
    private ItemStack mcc$click(int slotId, int button, int mode, EntityPlayer player) {
        InventoryPlayer inv = player.inventory;
        if (mode == 5) {
            mcc$drag(slotId, button, inv);
            return null;
        }
        if (dragEvent != 0) {
            resetDrag();
            return null;
        }
        if ((mode == 0 || mode == 1) && (button == 0 || button == 1)) {
            if (slotId == -999) {
                ItemStack held = inv.getItemStack();
                if (held == null) return null;
                if (button == 0) {
                    player.dropPlayerItemWithRandomChoice(held, true);
                    inv.setItemStack(null);
                } else {
                    player.dropPlayerItemWithRandomChoice(held.splitStack(1), true);
                    if (held.mcc$count() == 0) inv.setItemStack(null);
                }
                return null;
            }
            if (slotId < 0) return null;
            Slot slot = (Slot) inventorySlots.get(slotId);
            if (slot == null) return null;
            return mode == 1 ? mcc$quickMove(slot, slotId, button, player) : mcc$pickup(slot, button, player);
        }
        if (mode == 2 && button >= 0 && button < 9) {
            mcc$swap((Slot) inventorySlots.get(slotId), button, player);
        } else if (mode == 3 && PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities) && inv.getItemStack() == null && slotId >= 0) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            if (slot != null && slot.getHasStack()) {
                ItemStack copy = slot.getStack().copy();
                copy.mcc$setCount(copy.getMaxStackSize());
                inv.setItemStack(copy);
            }
        } else if (mode == 4 && inv.getItemStack() == null && slotId >= 0) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            if (slot != null && slot.getHasStack() && mcc$mayTake(slot, player)) {
                ItemStack taken = slot.decrStackSize(button == 0 ? 1 : slot.getStack().mcc$count());
                slot.onPickupFromSlot(player, taken);
                player.dropPlayerItemWithRandomChoice(taken, true);
            }
        } else if (mode == 6 && slotId >= 0) {
            mcc$pickupAll((Slot) inventorySlots.get(slotId), button, player);
        }
        return null;
    }

    private void mcc$drag(int slotId, int button, InventoryPlayer inv) {
        int before = dragEvent;
        dragEvent = getDragEvent(button);
        ItemStack held = inv.getItemStack();
        if ((before != 1 || dragEvent != 2) && before != dragEvent || held == null) {
            resetDrag();
        } else if (dragEvent == 0) {
            dragMode = extractDragMode(button);
            if (func_94528_d(dragMode)) {
                dragEvent = 1;
                dragSlots.clear();
            } else {
                resetDrag();
            }
        } else if (dragEvent == 1) {
            Slot slot = (Slot) inventorySlots.get(slotId);
            if (slot != null && func_94527_a(slot, held, true) && slot.isItemValid(held) && held.mcc$count() > dragSlots.size() && canDragIntoSlot(slot)) {
                dragSlots.add(slot);
            }
        } else {
            if (dragEvent == 2 && !dragSlots.isEmpty()) {
                ItemStack rest = held.copy();
                int left = held.mcc$count();
                for (Object o : dragSlots) {
                    Slot slot = (Slot) o;
                    if (slot == null || !func_94527_a(slot, held, true) || !slot.isItemValid(held) || held.mcc$count() < dragSlots.size() || !canDragIntoSlot(slot)) continue;
                    ItemStack put = rest.copy();
                    int there = slot.getHasStack() ? slot.getStack().mcc$count() : 0;
                    func_94525_a(dragSlots, dragMode, put, there);
                    if (put.mcc$count() > put.getMaxStackSize()) put.mcc$setCount(put.getMaxStackSize());
                    if (put.mcc$count() > slot.getSlotStackLimit()) put.mcc$setCount(slot.getSlotStackLimit());
                    left -= put.mcc$count() - there;
                    slot.putStack(put);
                }
                rest.mcc$setCount(left);
                inv.setItemStack(left <= 0 ? null : rest);
            }
            resetDrag();
        }
    }

    private ItemStack mcc$quickMove(Slot slot, int slotId, int button, EntityPlayer player) {
        if (!mcc$mayTake(slot, player)) return null;
        List<ItemStack> before = new ArrayList<>();
        for (Object o : inventorySlots) {
            ItemStack stack = ((Slot) o).getStack();
            before.add(stack == null ? null : stack.copy());
        }
        ItemStack moved = transferStackInSlot(player, slotId);
        if (moved == null) return null;
        var item = moved.getItem();
        ItemStack out = moved.copy();
        if (slot.getStack() != null && slot.getStack().getItem() == item) {
            boolean outer = mcc$lastRound;
            mcc$lastRound = !mcc$changedSince(before);
            try {
                retrySlotClick(slotId, button, true, player);
            } finally {
                mcc$lastRound = outer;
            }
        }
        return out;
    }

    /** The round of a shift-click that just ended changed no slot: {@link #retrySlotClick} ends it, where 1.7.10 went on asking and never came back. */
    private boolean mcc$lastRound;

    private boolean mcc$changedSince(List<ItemStack> before) {
        if (inventorySlots.size() != before.size()) return true;
        for (int i = 0; i < before.size(); i++) if (!ItemStack.areItemStacksEqual(before.get(i), ((Slot) inventorySlots.get(i)).getStack())) return true;
        return false;
    }

    private ItemStack mcc$pickup(Slot slot, int button, EntityPlayer player) {
        InventoryPlayer inv = player.inventory;
        ItemStack there = slot.getStack();
        ItemStack held = inv.getItemStack();
        ItemStack out = there == null ? null : there.copy();
        if (there == null) {
            if (held != null && slot.isItemValid(held)) {
                int count = button == 0 ? held.mcc$count() : 1;
                if (count > slot.getSlotStackLimit()) count = slot.getSlotStackLimit();
                if (held.mcc$count() >= count) slot.putStack(held.splitStack(count));
                if (held.mcc$count() == 0) inv.setItemStack(null);
            }
        } else if (mcc$mayTake(slot, player)) {
            if (held == null) {
                ItemStack taken = slot.decrStackSize(button == 0 ? there.mcc$count() : (there.mcc$count() + 1) / 2);
                inv.setItemStack(taken);
                if (there.mcc$count() == 0) slot.putStack(null);
                slot.onPickupFromSlot(player, inv.getItemStack());
            } else if (slot.isItemValid(held)) {
                if (there.getItem() == held.getItem() && there.getItemDamage() == held.getItemDamage() && ItemStack.areItemStackTagsEqual(there, held)) {
                    int count = button == 0 ? held.mcc$count() : 1;
                    if (count > slot.getSlotStackLimit() - there.mcc$count()) count = slot.getSlotStackLimit() - there.mcc$count();
                    count = Math.min(count, held.getMaxStackSize() - there.mcc$count());
                    held.splitStack(count);
                    if (held.mcc$count() == 0) inv.setItemStack(null);
                    there.mcc$setCount(there.mcc$count() + count);
                } else if (held.mcc$count() <= slot.getSlotStackLimit()) {
                    slot.putStack(held);
                    inv.setItemStack(there);
                }
            } else if (there.getItem() == held.getItem() && held.getMaxStackSize() > 1
                    && (!there.getHasSubtypes() || there.getItemDamage() == held.getItemDamage()) && ItemStack.areItemStackTagsEqual(there, held)) {
                int count = there.mcc$count();
                if (count > 0 && count + held.mcc$count() <= held.getMaxStackSize()) {
                    held.mcc$setCount(held.mcc$count() + count);
                    ItemStack taken = slot.decrStackSize(count);
                    if (taken.mcc$count() == 0) slot.putStack(null);
                    slot.onPickupFromSlot(player, inv.getItemStack());
                }
            }
        }
        slot.onSlotChanged();
        return out;
    }

    private void mcc$swap(Slot slot, int hotbar, EntityPlayer player) {
        if (!mcc$mayTake(slot, player)) return;
        InventoryPlayer inv = player.inventory;
        ItemStack other = inv.getStackInSlot(hotbar);
        boolean direct = other == null || slot.inventory == inv && slot.isItemValid(other);
        int empty = direct ? -1 : inv.getFirstEmptyStack();
        if (slot.getHasStack() && (direct || empty > -1)) {
            ItemStack there = slot.getStack();
            int count = there.mcc$count();
            inv.setInventorySlotContents(hotbar, there.copy());
            // 1.7.10 asked the slot a second time here, for "nothing" too
            boolean swaps = slot.inventory == inv && slot.isItemValid(other) || other == null;
            if (!swaps && empty < 0) return;
            if (!swaps) inv.addItemStackToInventory(other);
            slot.decrStackSize(count);
            slot.putStack(swaps ? other : null);
            slot.onPickupFromSlot(player, there);
        } else if (!slot.getHasStack() && other != null && slot.isItemValid(other)) {
            inv.setInventorySlotContents(hotbar, null);
            slot.putStack(other);
        }
    }

    private void mcc$pickupAll(Slot clicked, int button, EntityPlayer player) {
        ItemStack held = player.inventory.getItemStack();
        if (held != null && (clicked == null || !clicked.getHasStack() || !mcc$mayTake(clicked, player))) {
            int step = button == 0 ? 1 : -1;
            for (int round = 0; round < 2; ++round) { // full stacks only when the others are not enough
                for (int i = button == 0 ? 0 : inventorySlots.size() - 1; i >= 0 && i < inventorySlots.size() && held.mcc$count() < held.getMaxStackSize(); i += step) {
                    Slot slot = (Slot) inventorySlots.get(i);
                    if (!slot.getHasStack() || !func_94527_a(slot, held, true) || !mcc$mayTake(slot, player) || !func_94530_a(held, slot)) continue;
                    if (round == 0 && slot.getStack().mcc$count() == slot.getStack().getMaxStackSize()) continue;
                    ItemStack taken = slot.decrStackSize(Math.min(held.getMaxStackSize() - held.mcc$count(), slot.getStack().mcc$count()));
                    held.mcc$setCount(held.mcc$count() + taken.mcc$count());
                    if (taken.mcc$count() <= 0) slot.putStack(null);
                    slot.onPickupFromSlot(player, taken);
                }
            }
        }
        detectAndSendChanges();
    }

    public void retrySlotClick(int slotId, int mouseButton, boolean mode, EntityPlayer player) {
        if (mcc$lastRound) return;
        slotClick(slotId, mouseButton, 1, player);
    }

    /** Vanilla's drag: the stack size each dragged-over slot receives for the mode. */
    public static void func_94525_a(Set slots, int mode, ItemStack stack, int slotStackSize) {
        computeStackSize(slots, mode, stack, slotStackSize);
    }

    /** Vanilla's drag: whether the stack may be added to the slot (empty or the same item with room). */
    public static boolean func_94527_a(Slot slot, ItemStack stack, boolean ignoreStackSize) {
        boolean ok = slot == null || !slot.getHasStack();
        if (slot != null && slot.getHasStack() && stack != null && stack.isItemEqual(slot.getStack())
                && ItemStack.areItemStackTagsEqual(slot.getStack(), stack)) {
            int size = ignoreStackSize ? 0 : ItemStack.mcc$get$stackSize(stack);
            ok |= ItemStack.mcc$get$stackSize(slot.getStack()) + size <= stack.getMaxStackSize();
        }
        return ok;
    }

    // Drag helpers legacy containers call or override.
    public static int extractDragMode(int mask) {
        return mask >> 2 & 3;
    }

    public static int getDragEvent(int mask) {
        return mask & 3;
    }

    public static boolean isValidDragMode(int mode, EntityPlayer player) {
        return mode == 0 || mode == 1 || mode == 2 && player != null && PlayerCapabilities.mcc$get$isCreativeMode(player.capabilities);
    }

    public static int func_94534_d(int event, int mode) {
        return event & 3 | (mode & 3) << 2;
    }

    public static void computeStackSize(java.util.Set slots, int mode, ItemStack stack, int existing) {
        int size = ItemStack.mcc$get$stackSize(stack);
        switch (mode) {
            case 0 -> size = (int) Math.floor((float) size / slots.size());
            case 1 -> size = 1;
            case 2 -> size = stack.getItem().getItemStackLimit();
            default -> {
            }
        }
        ItemStack.mcc$set$stackSize(stack, size + existing);
    }

    public void resetDrag() {
        dragEvent = 0;
        dragSlots.clear();
    }

    /** 1.6.4 names of the drag helpers: the drag mode in a drag mask (high bits). */
    public static int func_94529_b(int mask) {
        return extractDragMode(mask);
    }

    /** 1.6.4: the stage in a drag mask (low bits). */
    public static int func_94532_c(int mask) {
        return getDragEvent(mask);
    }

    /** 1.6.4: whether the drag mode is one a survival player may use (split evenly or one each). */
    public static boolean func_94528_d(int mode) {
        return mode == 0 || mode == 1;
    }

    /** 1.6.4: abandons the drag in progress. */
    public void func_94533_d() {
        resetDrag();
    }

    public boolean enchantItem(EntityPlayer player, int id) {
        return false;
    }

    public Slot getSlotFromInventory(IInventory inv, int index) {
        for (Object o : inventorySlots) {
            Slot s = (Slot) o;
            if (s.isSlotInInventory(inv, index)) return s;
        }
        return null;
    }

    public Slot getSlot(int index) {
        return (Slot) inventorySlots.get(index);
    }

    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        Slot slot = (Slot) inventorySlots.get(index);
        return slot != null ? slot.getStack() : null;
    }

    public void onContainerClosed(EntityPlayer player) {
        InventoryPlayer inv = player.inventory;
        if (inv.getItemStack() != null) {
            player.dropPlayerItemWithRandomChoice(inv.getItemStack(), false);
            inv.setItemStack(null);
        }
    }

    public void onCraftMatrixChanged(IInventory inv) {
        detectAndSendChanges();
    }

    public void putStackInSlot(int slot, ItemStack stack) {
        getSlot(slot).putStack(stack);
    }

    public void putStacksInSlots(ItemStack[] stacks) {
        for (int i = 0; i < stacks.length; ++i) getSlot(i).putStack(stacks[i]);
    }

    /** Client side: receives values sent through {@link ICrafting#sendProgressBarUpdate}. */
    public void updateProgressBar(int id, int value) {
    }

    public short getNextTransactionID(InventoryPlayer inv) {
        return ++transactionID;
    }

    public boolean isPlayerNotUsingContainer(EntityPlayer player) {
        return !playerList.contains(player);
    }

    public void setPlayerIsPresent(EntityPlayer player, boolean present) {
        if (present) playerList.remove(player);
        else playerList.add(player);
    }

    public abstract boolean canInteractWith(EntityPlayer player);

    /**
     * 1.7.10's shift-click merge (first into matching stacks, then into empty slots) with 1.21's slot rules: a slot takes no more than its own limit
     * ({@code getSlotStackLimit}), and an empty slot gets only as much as it holds, the rest going on to the next slot (1.7.10 put a whole stack into a
     * one-item slot).
     */
    protected boolean mergeItemStack(ItemStack stack, int start, int end, boolean reverse) {
        boolean flag = false;
        int k = reverse ? end - 1 : start;
        Slot slot;
        ItemStack target;
        if (stack.isStackable()) {
            while (stack.mcc$count() > 0 && (!reverse && k < end || reverse && k >= start)) {
                slot = (Slot) inventorySlots.get(k);
                target = slot.getStack();
                if (target != null && target.getItem() == stack.getItem() && (!stack.getHasSubtypes() || stack.getItemDamage() == target.getItemDamage())
                        && ItemStack.areItemStackTagsEqual(stack, target)) {
                    int max = Math.min(stack.getMaxStackSize(), slot.getSlotStackLimit());
                    int l = target.mcc$count() + stack.mcc$count();
                    if (l <= max) {
                        stack.mcc$setCount(0);
                        target.mcc$setCount(l);
                        slot.onSlotChanged();
                        flag = true;
                    } else if (target.mcc$count() < max) {
                        stack.mcc$setCount(stack.mcc$count() - (max - target.mcc$count()));
                        target.mcc$setCount(max);
                        slot.onSlotChanged();
                        flag = true;
                    }
                }
                k += reverse ? -1 : 1;
            }
        }
        if (stack.mcc$count() > 0) {
            k = reverse ? end - 1 : start;
            while (!reverse && k < end || reverse && k >= start) {
                slot = (Slot) inventorySlots.get(k);
                target = slot.getStack();
                if (target == null && slot.isItemValid(stack)) {
                    int max = Math.min(stack.getMaxStackSize(), slot.getSlotStackLimit());
                    int moved = Math.min(stack.mcc$count(), Math.max(1, max));
                    ItemStack put = stack.copy();
                    put.mcc$setCount(moved);
                    slot.putStack(put);
                    slot.onSlotChanged();
                    stack.mcc$setCount(stack.mcc$count() - moved);
                    flag = true;
                    if (stack.mcc$count() <= 0) break;
                }
                k += reverse ? -1 : 1;
            }
        }
        return flag;
    }

    public static boolean canAddItemToSlot(Slot slot, ItemStack stack, boolean ignoreSize) {
        boolean flag = slot == null || !slot.getHasStack();
        if (slot != null && slot.getHasStack() && stack != null && stack.isItemEqual(slot.getStack()) && ItemStack.areItemStackTagsEqual(slot.getStack(), stack)) {
            int i = ignoreSize ? 0 : stack.mcc$count();
            flag |= slot.getStack().mcc$count() + i <= stack.getMaxStackSize();
        }
        return flag;
    }

    public boolean canDragIntoSlot(Slot slot) {
        return true;
    }

    public boolean func_94530_a(ItemStack stack, Slot slot) {
        return true;
    }

    public static int calcRedstoneFromInventory(IInventory inv) {
        if (inv == null) return 0;
        int filled = 0;
        float fraction = 0.0F;
        for (int j = 0; j < inv.getSizeInventory(); ++j) {
            ItemStack s = inv.getStackInSlot(j);
            if (s != null) {
                fraction += (float) s.mcc$count() / (float) Math.min(inv.getInventoryStackLimit(), s.getMaxStackSize());
                ++filled;
            }
        }
        fraction /= inv.getSizeInventory();
        return MathHelper.floor_float(fraction * 14.0F) + (filled > 0 ? 1 : 0);
    }

    /** The modern menu hosting this container (set by the bridge). */
    public Object mcc$menu;

    public static boolean isValidDragMode(int mode) {
        return mode == 0 || mode == 1;
    }
}
