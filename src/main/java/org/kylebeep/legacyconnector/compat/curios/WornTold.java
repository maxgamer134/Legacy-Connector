package org.kylebeep.legacyconnector.compat.curios;

import com.google.common.collect.MapMaker;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.item.ItemStack;

/**
 * Which worn stacks were already told that they were put on or taken off. Curios looks once a tick whether a slot's stack still equals the copy
 * it made the tick before, and calls "unequip" and "equip" for every difference: also when the worn stack only changed its own data, and for a
 * stack that code put into the slot. Baubles called a bauble only at the moment it was put on or taken off, and code that wrote a slot decided
 * itself whether to call. So the slot's stack is remembered as the object it is, and Curios' calls go through here.
 */
final class WornTold {
    /** By the wearer itself (a player's client and server entity are equal to each other). */
    private final Map<Object, Map<Object, ItemStack>> wearers = new MapMaker().weakKeys().makeMap();

    /** Code put {@code now} into the slot: whatever had to be called was called by it. */
    void settle(Object wearer, Object slot, ItemStack now) {
        wearers.computeIfAbsent(wearer, w -> new ConcurrentHashMap<>()).put(slot, some(now));
    }

    /** The slot's stack is another object now but still the same worn bauble (its changed data was written back). */
    void replaced(Object wearer, Object slot, ItemStack from, ItemStack to) {
        var slots = wearers.get(wearer);
        if (slots != null && slots.get(slot) == some(from)) slots.put(slot, some(to));
    }

    /** The stack the bauble in the slot was last told of; an empty one for none. */
    ItemStack told(Object wearer, Object slot) {
        var slots = wearers.get(wearer);
        return slots == null ? ItemStack.EMPTY : slots.getOrDefault(slot, ItemStack.EMPTY);
    }

    /** The wearer goes on as another object (a client makes a new player for every respawn and dimension). */
    void move(Object from, Object to) {
        var slots = wearers.remove(from);
        if (slots != null) wearers.putIfAbsent(to, slots);
    }

    /** Curios says {@code now} was put on. Whether the bauble has to be called for it. */
    boolean putOn(Object wearer, Object slot, ItemStack now) {
        return wearers.computeIfAbsent(wearer, w -> new ConcurrentHashMap<>()).put(slot, some(now)) != some(now);
    }

    /**
     * Curios says the stack it copied as {@code before} was taken off and {@code now} is in the slot. The stack to call, null for none: the very
     * object that was worn where it still exists, so that what the bauble changes on it stays.
     */
    ItemStack takenOff(Object wearer, Object slot, ItemStack now, ItemStack before) {
        var slots = wearers.get(wearer);
        ItemStack told = slots == null ? null : slots.get(slot);
        if (told == null) return before;
        if (told == some(now)) return null;
        slots.remove(slot);
        if (told == ItemStack.EMPTY) return null;
        return told.isEmpty() ? before : told;
    }

    private static ItemStack some(ItemStack stack) {
        return stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack;
    }
}
