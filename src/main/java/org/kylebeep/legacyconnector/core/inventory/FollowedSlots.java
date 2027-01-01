package org.kylebeep.legacyconnector.core.inventory;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.core.NonNullList;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Keeps the slots of a menu in step with the slot list of the old container behind it. The old game had one list: it drew, clicked and sent whatever was in
 * {@code inventorySlots} at that moment, so a container could be given slots, or lose some, while its window was open (a list that arrives from the server).
 * A slot's number is its place in that list on both sides, as it was then; a slot that is only exchanged for another keeps its place and is asked through the list.
 */
public final class FollowedSlots {
    private final AbstractContainerMenu menu;
    private final IntSupplier wanted;
    private final IntConsumer add;
    private final Contents contents;
    /** What the server sent for slots that this side does not have yet. */
    private final Int2ObjectOpenHashMap<ItemStack> waiting = new Int2ObjectOpenHashMap<>();
    private int clicks;

    /** Puts a stack the server sent into a slot, as the old client did. */
    public interface Contents {
        void set(int slot, ItemStack stack);
    }

    /**
     * @param wanted how many slots the old container has now
     * @param add adds the old container's slot with that number to the menu
     */
    public FollowedSlots(AbstractContainerMenu menu, IntSupplier wanted, IntConsumer add, Contents contents) {
        this.menu = menu;
        this.wanted = wanted;
        this.add = add;
        this.contents = contents;
    }

    /** Takes up the slots the container was given or lost since the last look. */
    public void follow() {
        int size = wanted.getAsInt();
        // the game walks the slots it counted before a click once more after it: none goes away in between
        if (clicks == 0 && menu.slots.size() > size) {
            shorten(menu.slots, size);
            shorten(menu.lastSlots, size);
            shorten(menu.remoteSlots, size);
        }
        for (int i = menu.slots.size(); i < size; i++) {
            add.accept(i);
            ItemStack stack = waiting.remove(i);
            if (stack != null) contents.set(i, stack);
        }
    }

    private static void shorten(NonNullList<?> list, int size) {
        for (int i = list.size() - 1; i >= size; i--) list.remove(i);
    }

    /** The server sends all contents anew: what waited is out of date. */
    public void forget() {
        waiting.clear();
    }

    /** Keeps what the server sent for a slot that is not there yet. */
    public void keep(int slot, ItemStack stack) {
        if (slot >= menu.slots.size()) waiting.put(slot, stack);
    }

    /** The client's game mode has counted the slots by now and walks as many after the click: from here on they only grow, until the next look outside. */
    public void clickStarts() {
        clicks++;
        try {
            follow();
        } catch (RuntimeException | LinkageError e) {
            clicks--;
            throw e;
        }
    }

    public void clickEnds() {
        clicks--;
    }

    /** Whether the menu still has a slot that the old container has lost: it is not there for a click. */
    public boolean gone(int slot) {
        return slot >= wanted.getAsInt() && slot < menu.slots.size();
    }
}
