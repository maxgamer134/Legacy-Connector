package legacyconnector.v1_12_2.net.minecraft.inventory;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * 1.12.2 container. Hosted by a modern menu ({@code LegacyMenu1122}) that performs clicking, dragging and slot syncing with modern code
 * and calls back here for {@link #transferStackInSlot}, {@link #canInteractWith}, {@link #onContainerClosed}, {@link #enchantItem} and
 * {@link #detectAndSendChanges} (progress bars through the listeners). {@link #mergeItemStack} is the verbatim 1.12.2 algorithm.
 */
public abstract class Container {
    public NonNullList<ItemStack> inventoryItemStacks = NonNullList.create();
    public List<Slot> inventorySlots = new ArrayList<>();
    public int windowId;
    private short transactionID;
    protected int dragMode = -1;
    protected int dragEvent;
    protected final Set<Slot> dragSlots = new HashSet<>();
    protected List<IContainerListener> listeners = new ArrayList<>();
    private final Set<EntityPlayer> playerList = new HashSet<>();
    // Failed deliveries stay pending only for that listener and slot; successful listeners are not called again.
    private final java.util.Map<IContainerListener, Set<Integer>> pendingSlots = new java.util.IdentityHashMap<>();
    private final Set<IContainerListener> pendingContents = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** The modern menu hosting this container (set by the bridge). */
    public Object mcc$menu;

    protected Slot addSlotToContainer(Slot slot) {
        slot.slotNumber = inventorySlots.size();
        inventorySlots.add(slot);
        inventoryItemStacks.add(ItemStack.EMPTY);
        return slot;
    }

    public void addListener(IContainerListener listener) {
        if (listeners.contains(listener)) throw new IllegalArgumentException("Listener already listening");
        listeners.add(listener);
        NonNullList<ItemStack> contents = getInventory();
        if (!ContainerCallbacks.run(listener, "sendAllContents", () -> listener.sendAllContents(this, contents)) && listeners.contains(listener)) {
            pendingContents.add(listener);
        }
        detectAndSendChanges();
    }

    public void removeListener(IContainerListener listener) {
        listeners.remove(listener);
        pendingSlots.remove(listener);
        pendingContents.remove(listener);
    }

    /** Used by the modern host when a mod has already added the player. */
    public boolean mcc$hasListener(IContainerListener listener) {
        return listeners.contains(listener);
    }

    public NonNullList<ItemStack> getInventory() {
        NonNullList<ItemStack> out = NonNullList.create();
        for (Slot s : inventorySlots) out.add(s.getStack());
        return out;
    }

    /**
     * Remembers slot contents and tells listeners about changed slots. The player's own slot syncing is done by the modern menu, so the
     * player listener is not sent slots twice; mods override this to send progress bars through {@code listeners}.
     */
    public void detectAndSendChanges() {
        List<IContainerListener> snapshot = List.copyOf(listeners);
        Set<IContainerListener> fullSynced = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (IContainerListener listener : snapshot) {
            if (listeners.contains(listener) && pendingContents.contains(listener)) {
                NonNullList<ItemStack> contents = getInventory();
                if (ContainerCallbacks.run(listener, "sendAllContents", () -> listener.sendAllContents(this, contents))) {
                    pendingContents.remove(listener);
                    fullSynced.add(listener);
                    pendingSlots.remove(listener); // the full snapshot supersedes older slot notifications
                }
            }
        }
        for (int i = 0; i < inventorySlots.size(); ++i) {
            ItemStack current = inventorySlots.get(i).getStack();
            ItemStack previous = inventoryItemStacks.get(i);
            boolean changed = !ItemStack.areItemStacksEqual(previous, current);
            if (changed) {
                ItemStack before = previous;
                previous = current.isEmpty() ? ItemStack.EMPTY : current.copy();
                inventoryItemStacks.set(i, previous);
                var site = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b.CONTAINER_CHANGE; // coremod hook site (no-op unless listed)
                if (site.listed() && site.active()) site.fire(this, i, before, previous);
            }
            int slotIndex = i;
            ItemStack sent = previous;
            for (IContainerListener listener : snapshot) {
                if (!listeners.contains(listener) || listener instanceof EntityPlayerMP || pendingContents.contains(listener) || fullSynced.contains(listener)) continue;
                Set<Integer> pending = pendingSlots.get(listener);
                if (!changed && (pending == null || !pending.contains(slotIndex))) continue;
                if (ContainerCallbacks.run(listener, "sendSlotContents", () -> listener.sendSlotContents(this, slotIndex, sent))) {
                    if (pending != null) {
                        pending.remove(slotIndex);
                        if (pending.isEmpty()) pendingSlots.remove(listener);
                    }
                } else if (listeners.contains(listener)) {
                    pendingSlots.computeIfAbsent(listener, ignored -> new HashSet<>()).add(slotIndex);
                }
            }
        }
    }

    /** Public form of {@code addSlotToContainer}, for the views of the game's menus. */
    public final Slot mcc$addSlot(Slot slot) {
        return addSlotToContainer(slot);
    }

    public boolean enchantItem(EntityPlayer player, int id) {
        return false;
    }

    public Slot getSlotFromInventory(IInventory inv, int index) {
        for (Slot s : inventorySlots) if (s.isHere(inv, index)) return s;
        return null;
    }

    public Slot getSlot(int index) {
        return inventorySlots.get(index);
    }

    /** Shift-click. 1.12.2 returned the slot's stack, which loops forever in the click code; nothing moves unless a mod overrides it. */
    public ItemStack transferStackInSlot(EntityPlayer player, int index) {
        return ItemStack.EMPTY;
    }

    /** Up to 1.11: the next shift click of the same slot while there is more to move; {@code clickAgain} was never read. */
    protected void retrySlotClick(int slotId, int clickedButton, boolean clickAgain, EntityPlayer player) {
        slotClick(slotId, clickedButton, ClickType.QUICK_MOVE, player);
    }

    /**
     * A click in the container. The behaviour is the modern menu's; containers that override this (ghost slots, filters) are called by
     * the hosting menu for every click and reach it through {@code super.slotClick}. Without a menu (no window shows it) it is 1.12.2's.
     */
    public ItemStack slotClick(int slotId, int dragType, ClickType clickType, EntityPlayer player) {
        if (mcc$menu == null) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesClicks.clickRefused(this, slotId, dragType, clickType, player) ? ItemStack.EMPTY
                    : mcc$click(slotId, dragType, clickType, player);
        }
        boolean left = (dragType == 0 || dragType == 1) && slotId >= 0 && slotId < inventorySlots.size();
        if (left && clickType == ClickType.QUICK_MOVE) {
            ItemStack outer = mcc$told;
            mcc$told = ItemStack.EMPTY;
            try {
                if (mcc$menu instanceof org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122 menu) menu.mcc$modernClick(slotId, dragType, clickType);
                return mcc$told;
            } finally {
                mcc$told = outer;
            }
        }
        boolean answers = left && clickType == ClickType.PICKUP;
        ItemStack before = answers ? inventorySlots.get(slotId).getStack().copy() : ItemStack.EMPTY;
        if (mcc$menu instanceof org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122 menu) menu.mcc$modernClick(slotId, dragType, clickType);
        return before;
    }

    /** 1.12.2's slotClick, for a container without a menu. */
    private ItemStack mcc$click(int slotId, int button, ClickType type, EntityPlayer player) {
        InventoryPlayer inv = EntityPlayer.mcc$get$inventory(player);
        if (type == ClickType.QUICK_CRAFT) {
            mcc$drag(slotId, button, player);
            return ItemStack.EMPTY;
        }
        if (dragEvent != 0) {
            resetDrag();
            return ItemStack.EMPTY;
        }
        if ((type == ClickType.PICKUP || type == ClickType.QUICK_MOVE) && (button == 0 || button == 1)) {
            if (slotId == -999) {
                ItemStack held = inv.getItemStack();
                if (held.isEmpty()) return ItemStack.EMPTY;
                if (button == 0) {
                    player.dropItem(held, true);
                    inv.setItemStack(ItemStack.EMPTY);
                } else {
                    player.dropItem(held.splitStack(1), true);
                }
                return ItemStack.EMPTY;
            }
            if (slotId < 0) return ItemStack.EMPTY;
            Slot slot = inventorySlots.get(slotId);
            if (slot == null) return ItemStack.EMPTY;
            return type == ClickType.QUICK_MOVE ? mcc$quickMove(slot, slotId, player) : mcc$pickup(slot, button, player);
        }
        if (type == ClickType.SWAP && button >= 0 && button < 9) {
            mcc$swap(inventorySlots.get(slotId), button, player);
        } else if (type == ClickType.CLONE && player.isCreative() && inv.getItemStack().isEmpty() && slotId >= 0) {
            Slot slot = inventorySlots.get(slotId);
            if (slot != null && slot.getHasStack()) {
                ItemStack copy = slot.getStack().copy();
                copy.setCount(copy.getMaxStackSize());
                inv.setItemStack(copy);
            }
        } else if (type == ClickType.THROW && inv.getItemStack().isEmpty() && slotId >= 0) {
            Slot slot = inventorySlots.get(slotId);
            if (slot != null && slot.getHasStack() && slot.canTakeStack(player)) {
                ItemStack taken = slot.decrStackSize(button == 0 ? 1 : slot.getStack().getCount());
                slot.onTake(player, taken);
                player.dropItem(taken, true);
            }
        } else if (type == ClickType.PICKUP_ALL && slotId >= 0) {
            mcc$pickupAll(inventorySlots.get(slotId), button, player);
        }
        return ItemStack.EMPTY;
    }

    private void mcc$drag(int slotId, int button, EntityPlayer player) {
        InventoryPlayer inv = EntityPlayer.mcc$get$inventory(player);
        int before = dragEvent;
        dragEvent = getDragEvent(button);
        ItemStack held = inv.getItemStack();
        if ((before != 1 || dragEvent != 2) && before != dragEvent || held.isEmpty()) {
            resetDrag();
        } else if (dragEvent == 0) {
            dragMode = extractDragMode(button);
            if (isValidDragMode(dragMode, player)) {
                dragEvent = 1;
                dragSlots.clear();
            } else {
                resetDrag();
            }
        } else if (dragEvent == 1) {
            Slot slot = inventorySlots.get(slotId);
            if (slot != null && canAddItemToSlot(slot, held, true) && slot.isItemValid(held) && (dragMode == 2 || held.getCount() > dragSlots.size()) && canDragIntoSlot(slot)) {
                dragSlots.add(slot);
            }
        } else {
            if (dragEvent == 2 && !dragSlots.isEmpty()) {
                ItemStack rest = held.copy();
                int left = held.getCount();
                for (Slot slot : dragSlots) {
                    if (slot == null || !canAddItemToSlot(slot, held, true) || !slot.isItemValid(held) || dragMode != 2 && held.getCount() < dragSlots.size()
                            || !canDragIntoSlot(slot)) continue;
                    ItemStack put = rest.copy();
                    int there = slot.getHasStack() ? slot.getStack().getCount() : 0;
                    computeStackSize(dragSlots, dragMode, put, there);
                    put.setCount(Math.min(put.getCount(), Math.min(put.getMaxStackSize(), slot.getItemStackLimit(put))));
                    left -= put.getCount() - there;
                    slot.putStack(put);
                }
                rest.setCount(left);
                inv.setItemStack(rest);
            }
            resetDrag();
        }
    }

    private ItemStack mcc$quickMove(Slot slot, int slotId, EntityPlayer player) {
        if (!slot.canTakeStack(player)) return ItemStack.EMPTY;
        ItemStack out = ItemStack.EMPTY;
        for (ItemStack moved = transferStackInSlot(player, slotId); !moved.isEmpty() && ItemStack.areItemsEqual(slot.getStack(), moved); moved = transferStackInSlot(player, slotId)) {
            out = moved.copy();
        }
        return out;
    }

    private ItemStack mcc$pickup(Slot slot, int button, EntityPlayer player) {
        InventoryPlayer inv = EntityPlayer.mcc$get$inventory(player);
        ItemStack there = slot.getStack();
        ItemStack held = inv.getItemStack();
        ItemStack out = there.isEmpty() ? ItemStack.EMPTY : there.copy();
        if (there.isEmpty()) {
            if (!held.isEmpty() && slot.isItemValid(held)) slot.putStack(held.splitStack(Math.min(button == 0 ? held.getCount() : 1, slot.getItemStackLimit(held))));
        } else if (slot.canTakeStack(player)) {
            if (held.isEmpty()) {
                inv.setItemStack(slot.decrStackSize(button == 0 ? there.getCount() : (there.getCount() + 1) / 2));
                if (there.isEmpty()) slot.putStack(ItemStack.EMPTY);
                slot.onTake(player, inv.getItemStack());
            } else if (slot.isItemValid(held)) {
                if (there.getItem() == held.getItem() && there.getMetadata() == held.getMetadata() && ItemStack.areItemStackTagsEqual(there, held)) {
                    // less than none when the slot holds more than it takes: the rest goes to the hand
                    int count = Math.min(button == 0 ? held.getCount() : 1, slot.getItemStackLimit(held) - there.getCount());
                    count = Math.min(count, held.getMaxStackSize() - there.getCount());
                    held.shrink(count);
                    there.grow(count);
                } else if (held.getCount() <= slot.getItemStackLimit(held)) {
                    slot.putStack(held);
                    inv.setItemStack(there);
                }
            } else if (there.getItem() == held.getItem() && held.getMaxStackSize() > 1 && (!there.getHasSubtypes() || there.getMetadata() == held.getMetadata())
                    && ItemStack.areItemStackTagsEqual(there, held)) {
                int count = there.getCount();
                if (count + held.getCount() <= held.getMaxStackSize()) {
                    held.grow(count);
                    if (slot.decrStackSize(count).isEmpty()) slot.putStack(ItemStack.EMPTY);
                    slot.onTake(player, inv.getItemStack());
                }
            }
        }
        slot.onSlotChanged();
        return out;
    }

    private void mcc$swap(Slot slot, int hotbar, EntityPlayer player) {
        InventoryPlayer inv = EntityPlayer.mcc$get$inventory(player);
        ItemStack key = inv.getStackInSlot(hotbar);
        ItemStack there = slot.getStack();
        if (key.isEmpty()) {
            if (there.isEmpty() || !slot.canTakeStack(player)) return;
            inv.setInventorySlotContents(hotbar, there);
            slot.onSwapCraft(there.getCount());
            slot.putStack(ItemStack.EMPTY);
            slot.onTake(player, there);
        } else if (there.isEmpty()) {
            if (!slot.isItemValid(key)) return;
            int limit = slot.getItemStackLimit(key);
            if (key.getCount() > limit) {
                slot.putStack(key.splitStack(limit));
            } else {
                slot.putStack(key);
                inv.setInventorySlotContents(hotbar, ItemStack.EMPTY);
            }
        } else if (slot.canTakeStack(player) && slot.isItemValid(key)) {
            int limit = slot.getItemStackLimit(key);
            if (key.getCount() > limit) {
                slot.putStack(key.splitStack(limit));
                slot.onTake(player, there);
                if (!inv.addItemStackToInventory(there)) player.dropItem(there, true);
            } else {
                slot.putStack(key);
                inv.setInventorySlotContents(hotbar, there);
                slot.onTake(player, there);
            }
        }
    }

    private void mcc$pickupAll(Slot clicked, int button, EntityPlayer player) {
        ItemStack held = EntityPlayer.mcc$get$inventory(player).getItemStack();
        if (!held.isEmpty() && (clicked == null || !clicked.getHasStack() || !clicked.canTakeStack(player))) {
            int step = button == 0 ? 1 : -1;
            for (int round = 0; round < 2; ++round) { // full stacks only when the others are not enough
                for (int i = button == 0 ? 0 : inventorySlots.size() - 1; i >= 0 && i < inventorySlots.size() && held.getCount() < held.getMaxStackSize(); i += step) {
                    Slot slot = inventorySlots.get(i);
                    if (!slot.getHasStack() || !canAddItemToSlot(slot, held, true) || !slot.canTakeStack(player) || !canMergeSlot(held, slot)) continue;
                    ItemStack there = slot.getStack();
                    if (round == 0 && there.getCount() == there.getMaxStackSize()) continue;
                    ItemStack taken = slot.decrStackSize(Math.min(held.getMaxStackSize() - held.getCount(), there.getCount()));
                    held.grow(taken.getCount());
                    if (taken.isEmpty()) slot.putStack(ItemStack.EMPTY);
                    slot.onTake(player, taken);
                }
            }
        }
        detectAndSendChanges();
    }

    /** What the running shift-click answers so far. */
    private ItemStack mcc$told = ItemStack.EMPTY;

    /** The menu asked {@link #transferStackInSlot} for a shift-click and got {@code answer}. */
    public final void mcc$transferred(int slotId, ItemStack answer) {
        if (answer == null || answer.isEmpty() || slotId < 0 || slotId >= inventorySlots.size()) return;
        mcc$told = mcc$shiftAnswer(mcc$told, answer, inventorySlots.get(slotId).getStack(), !org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(getClass()).isEmpty());
    }

    /**
     * 1.12.2 kept the stack a round answered only when the slot still held that item, before the next round: a shift-click that moved everything at once
     * answers nothing. Up to 1.11.2 the first round's stack was the answer, whatever was left.
     */
    public static ItemStack mcc$shiftAnswer(ItemStack told, ItemStack answer, ItemStack left, boolean before112) {
        if (before112) return told.isEmpty() ? answer.copy() : told;
        return ItemStack.areItemsEqual(left, answer) ? answer.copy() : told;
    }

    public boolean canMergeSlot(ItemStack stack, Slot slot) {
        return true;
    }

    /** The carried stack is dropped by the hosting modern menu when it closes. */
    public void onContainerClosed(EntityPlayer player) {
    }

    /** Gives an inventory's contents back to the player (or drops them when the player is gone), as crafting tables do on closing. */
    protected void clearContainer(EntityPlayer player, World world, IInventory inventory) {
        var modern = player == null ? null : player.mcc$entity instanceof net.minecraft.world.entity.player.Player p ? p : null;
        for (int i = 0; i < inventory.getSizeInventory(); ++i) {
            ItemStack legacy = inventory.removeStackFromSlot(i);
            if (legacy == null || legacy.isEmpty() || modern == null) continue;
            var stack = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(legacy);
            boolean gone = !modern.isAlive() || modern instanceof net.minecraft.server.level.ServerPlayer sp && sp.hasDisconnected();
            if (gone) modern.drop(stack, false);
            else modern.getInventory().placeItemBackInInventory(stack);
        }
    }

    public void onCraftMatrixChanged(IInventory inv) {
        detectAndSendChanges();
    }

    public void putStackInSlot(int slot, ItemStack stack) {
        getSlot(slot).putStack(stack);
    }

    public void setAll(List<ItemStack> stacks) {
        for (int i = 0; i < stacks.size() && i < inventorySlots.size(); ++i) getSlot(i).putStack(stacks.get(i));
    }

    /** Client side: receives the values sent through {@link IContainerListener#sendWindowProperty}. */
    public void updateProgressBar(int id, int data) {
    }

    public boolean getCanCraft(EntityPlayer player) {
        return !playerList.contains(player);
    }

    public void setCanCraft(EntityPlayer player, boolean canCraft) {
        if (canCraft) playerList.remove(player);
        else playerList.add(player);
    }

    public abstract boolean canInteractWith(EntityPlayer player);

    /** Verbatim 1.12.2 shift-click merge: first into matching stacks, then into the first empty valid slot. */
    protected boolean mergeItemStack(ItemStack stack, int startIndex, int endIndex, boolean reverseDirection) {
        boolean flag = false;
        int i = reverseDirection ? endIndex - 1 : startIndex;
        if (stack.isStackable()) {
            while (!stack.isEmpty()) {
                if (reverseDirection ? i < startIndex : i >= endIndex) break;
                Slot slot = inventorySlots.get(i);
                ItemStack target = slot.getStack();
                if (!target.isEmpty() && target.getItem() == stack.getItem() && (!stack.getHasSubtypes() || stack.mcc$rawDamage() == target.mcc$rawDamage())
                        && ItemStack.areItemStackTagsEqual(stack, target)) {
                    int j = target.getCount() + stack.getCount();
                    int maxSize = Math.min(slot.getSlotStackLimit(), stack.getMaxStackSize());
                    if (j <= maxSize) {
                        stack.setCount(0);
                        target.setCount(j);
                        slot.onSlotChanged();
                        flag = true;
                    } else if (target.getCount() < maxSize) {
                        stack.shrink(maxSize - target.getCount());
                        target.setCount(maxSize);
                        slot.onSlotChanged();
                        flag = true;
                    }
                }
                i += reverseDirection ? -1 : 1;
            }
        }
        if (!stack.isEmpty()) {
            i = reverseDirection ? endIndex - 1 : startIndex;
            while (true) {
                if (reverseDirection ? i < startIndex : i >= endIndex) break;
                Slot slot = inventorySlots.get(i);
                ItemStack target = slot.getStack();
                // a slot that takes 0 items is passed over: "merged" with nothing moved lets the shift-click start over for ever
                if (target.isEmpty() && slot.getSlotStackLimit() > 0 && slot.isItemValid(stack)) {
                    slot.putStack(stack.splitStack(Math.min(stack.getCount(), slot.getSlotStackLimit())));
                    slot.onSlotChanged();
                    flag = true;
                    break;
                }
                i += reverseDirection ? -1 : 1;
            }
        }
        return flag;
    }

    public static int extractDragMode(int eventButton) {
        return eventButton >> 2 & 3;
    }

    public static int getDragEvent(int clickedButton) {
        return clickedButton & 3;
    }

    public static int getQuickcraftMask(int event, int mode) {
        return event & 3 | (mode & 3) << 2;
    }

    public static boolean isValidDragMode(int dragMode, EntityPlayer player) {
        if (dragMode == 0 || dragMode == 1) return true;
        return dragMode == 2 && player != null && player.mcc$entity instanceof net.minecraft.world.entity.player.Player p && p.getAbilities().instabuild;
    }

    protected void resetDrag() {
        dragEvent = 0;
        dragSlots.clear();
    }

    public static boolean canAddItemToSlot(Slot slot, ItemStack stack, boolean stackSizeMatters) {
        boolean flag = slot == null || !slot.getHasStack();
        if (!flag && stack.isItemEqual(slot.getStack()) && ItemStack.areItemStackTagsEqual(slot.getStack(), stack)) {
            return slot.getStack().getCount() + (stackSizeMatters ? 0 : stack.getCount()) <= stack.getMaxStackSize();
        }
        return flag;
    }

    public static void computeStackSize(Set<Slot> dragSlots, int dragMode, ItemStack stack, int slotStackSize) {
        switch (dragMode) {
            case 0 -> stack.setCount((int) Math.floor((float) stack.getCount() / (float) dragSlots.size()));
            case 1 -> stack.setCount(1);
            case 2 -> stack.setCount(stack.getItem().getItemStackLimit(stack));
            default -> {
            }
        }
        stack.grow(slotStackSize);
    }

    public boolean canDragIntoSlot(Slot slot) {
        return true;
    }

    public static int calcRedstone(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te) {
        return te instanceof IInventory inv ? calcRedstoneFromInventory(inv) : 0;
    }

    public static int calcRedstoneFromInventory(IInventory inv) {
        if (inv == null) return 0;
        int filled = 0;
        float fraction = 0.0F;
        for (int j = 0; j < inv.getSizeInventory(); ++j) {
            ItemStack s = inv.getStackInSlot(j);
            if (s != null && !s.isEmpty()) {
                fraction += (float) s.getCount() / (float) Math.min(inv.getInventoryStackLimit(), s.getMaxStackSize());
                ++filled;
            }
        }
        fraction /= (float) inv.getSizeInventory();
        return (int) Math.floor(fraction * 14.0F) + (filled > 0 ? 1 : 0);
    }

    /** The next transaction number (1.12's window confirmations; the modern game confirms by state id). */
    public short mcc$nextTransactionID() {
        return ++transactionID;
    }

    public short getNextTransactionID(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inventory) {
        return mcc$nextTransactionID();
    }

    /**
     * Recomputes the result slot of a crafting grid (a legacy recipe, else a modern data pack recipe) and sends it to the player's
     * client.
     */
    protected void slotChangedCraftingGrid(World world, EntityPlayer player, InventoryCrafting inv, InventoryCraftResult result) {
        if (world == null || world.isRemote) return;
        ItemStack itemstack;
        legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe recipe = legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.findMatchingRecipe(inv, world);
        var server = org.kylebeep.legacyconnector.v1_12_2.bridge.Inventories1122.player(player) instanceof net.minecraft.server.level.ServerPlayer s ? s : null;
        boolean limited = server != null && server.level().getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_LIMITED_CRAFTING);
        if (recipe != null) {
            // only a recipe the game knows can be unlocked, so no other is held back
            boolean unlocked = limited && player instanceof EntityPlayerMP mp && (recipe.getRegistryName() == null
                    || org.kylebeep.legacyconnector.v1_12_2.bridge.RecipeViews1122.holder(server.server.getRecipeManager(), recipe) == null || mp.getRecipeBook().isUnlocked(recipe));
            boolean may = mcc$mayCraft(recipe.isDynamic(), limited, unlocked);
            result.setRecipeUsed(may ? recipe : null);
            itemstack = may ? recipe.getCraftingResult(inv) : ItemStack.EMPTY;
        } else {
            result.setRecipeUsed(null);
            itemstack = limited && org.kylebeep.legacyconnector.v1_12_2.bridge.Crafting1122.modernLocked(inv, world, server) ? ItemStack.EMPTY
                    : org.kylebeep.legacyconnector.v1_12_2.bridge.Crafting1122.modernResult(inv, world);
        }
        result.setInventorySlotContents(0, itemstack);
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.Inventories1122.player(player) instanceof net.minecraft.server.level.ServerPlayer sp) {
            sp.connection.send(new net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket(windowId, 0, 0,
                    org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(itemstack)));
        }
    }

    /** 1.12.2: a recipe crafts when it is dynamic, or doLimitedCrafting is off, or the player's book has it. */
    static boolean mcc$mayCraft(boolean dynamic, boolean limited, boolean unlocked) {
        return dynamic || !limited || unlocked;
    }
}
