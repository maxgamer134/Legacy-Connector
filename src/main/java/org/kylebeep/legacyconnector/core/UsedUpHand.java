package org.kylebeep.legacyconnector.core;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Stacks a mod has just counted down to 0. Up to 1.10.2 such a stack held its slot until somebody cleared it: the inventory looked for a slot without a stack
 * (read in 1.7.10, 1.8.9 and 1.10.2), so what the mod gave the player went beside it, and more of the same item went onto it. The mod then wrote the used-up
 * stack back to the hand. Today the slot counts as free: the full vial went there and was written over.
 */
public final class UsedUpHand {
    /** The last few of this tick: a mod may use up a second stack (a bottle beside the tool in the hand) before it gives anything. */
    private static final ThreadLocal<ArrayDeque<WeakReference<ItemStack>>> LAST = ThreadLocal.withInitial(ArrayDeque::new);
    private static final int KNOWN = 16;

    private UsedUpHand() {}

    /** A click or a bite ends with the tick it came in; the slot is free from then on. */
    public static void register(net.neoforged.bus.api.IEventBus game) {
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, net.neoforged.neoforge.event.tick.LevelTickEvent.Pre.class, e -> LAST.remove());
    }

    /** A mod, not the game, used {@code stack} up. */
    public static void usedUp(ItemStack stack) {
        var last = LAST.get();
        if (last.size() >= KNOWN) last.pollFirst();
        last.addLast(new WeakReference<>(stack));
    }

    /** Whether {@code stack} is used up and still has its slot. */
    static boolean keeps(ItemStack stack) {
        if (stack == ItemStack.EMPTY || !stack.isEmpty()) return false;
        for (var used : LAST.get()) if (used.get() == stack) return true;
        return false;
    }

    /** Whether a used-up stack kept its slot in the version a mod was written for. */
    public static boolean keptSlot(String writtenFor) {
        return writtenFor.startsWith("1.7") || writtenFor.startsWith("1.8") || writtenFor.startsWith("1.9") || writtenFor.startsWith("1.10");
    }

    /** Runs something that looks for room in the inventory; the used-up stacks in it keep their slots. */
    public static <T> T keeping(Inventory inventory, Supplier<T> run) {
        if (LAST.get().isEmpty()) return run.get();
        var items = inventory.items;
        ItemStack[] kept = null;
        ItemStack taken = null;
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            if (!keeps(stack)) continue;
            if (kept == null) {
                kept = new ItemStack[items.size()];
                taken = new ItemStack(Items.BARRIER, 64); // nothing is added to a full one; no event or sound: nothing changes for the player
            }
            kept[slot] = stack;
            items.set(slot, taken);
        }
        if (kept == null) return run.get();
        try {
            return run.get();
        } finally {
            for (int slot = 0; slot < kept.length; slot++) if (kept[slot] != null && items.get(slot) == taken) items.set(slot, kept[slot]);
        }
    }

    /**
     * Adds {@code given} to the inventory with {@code add}, which shrinks it by what fitted. A used-up stack of the same item takes it up first.
     *
     * @param handFirst since 1.9 the stack in the hand and the one in the off hand are filled before the others; before, the first from the left
     */
    public static boolean giving(Inventory inventory, ItemStack given, boolean handFirst, Supplier<Boolean> add) {
        boolean some = refill(inventory, given, handFirst);
        if (some && given.isEmpty()) return true;
        return keeping(inventory, add) | some;
    }

    /** Whether a used-up stack has {@code slot}. */
    public static boolean holds(Inventory inventory, int slot) {
        return slot >= 0 && (slot < inventory.items.size() || slot == Inventory.SLOT_OFFHAND) && keeps(inventory.getItem(slot));
    }

    /**
     * A mod puts {@code given} into one slot of the player's item handler. Forge up to 1.10.2 met the used-up stack there: another item was refused, more of the
     * same went onto it. How many did not fit, or -1 when no used-up stack has the slot.
     */
    public static int insert(Inventory inventory, int slot, ItemStack given, boolean simulate) {
        if (!holds(inventory, slot)) return -1;
        ItemStack stack = inventory.getItem(slot);
        if (!like(stack, given)) return given.getCount();
        int room = Math.min(given.getCount(), inventory.getMaxStackSize(given));
        if (!simulate) {
            stack.setCount(room);
            stack.setPopTime(5);
        }
        return given.getCount() - room;
    }

    /** Fills the stacks like {@code given} in the order of the old game, where a used-up one is among them; does nothing otherwise. */
    public static boolean refill(Inventory inventory, ItemStack given, boolean handFirst) {
        if (LAST.get().isEmpty() || !given.isStackable()) return false;
        int size = inventory.items.size(), offHand = size + inventory.armor.size();
        int[] order = new int[handFirst ? size + 2 : size];
        int n = 0;
        if (handFirst) {
            order[n++] = Math.max(0, inventory.selected);
            order[n++] = offHand;
        }
        for (int slot = 0; slot < size; slot++) order[n++] = slot;
        boolean used = false;
        for (int slot : order) used |= keeps(inventory.getItem(slot)) && like(inventory.getItem(slot), given);
        if (!used) return false;
        int before = given.getCount();
        for (int slot : order) {
            ItemStack stack = inventory.getItem(slot);
            if (given.isEmpty()) break;
            if (stack == given || stack.isEmpty() && !keeps(stack) || !like(stack, given)) continue;
            int room = Math.min(given.getCount(), inventory.getMaxStackSize(given) - Math.max(stack.getCount(), 0));
            if (room <= 0) continue;
            stack.setCount(Math.max(stack.getCount(), 0) + room);
            stack.setPopTime(5);
            given.shrink(room);
        }
        return given.getCount() < before;
    }

    /** The same item with the same data, also where {@code stack} is used up: an empty stack says air and no data. */
    private static boolean like(ItemStack stack, ItemStack given) {
        if (stack == ItemStack.EMPTY) return false;
        int count = stack.getCount();
        if (count > 0) return ItemStack.isSameItemSameComponents(stack, given);
        stack.setCount(1);
        try {
            return ItemStack.isSameItemSameComponents(stack, given);
        } finally {
            stack.setCount(count);
        }
    }
}
