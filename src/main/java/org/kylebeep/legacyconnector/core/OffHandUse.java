package org.kylebeep.legacyconnector.core;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * An old item used from the off hand. Before 1.9 there was one hand: an item's code reads, changes and replaces the selected hotbar slot, whatever stack it was
 * handed. While its code runs, the two hands therefore change places, so that the slot it knows holds the item in use; then they change back. A window the
 * code asks for is not opened, since it would work on that slot after the item left it (OffHandNoWindowMixin: nothing is sent, and a window already open,
 * the main hand's of the same click included, stays). A use it starts ({@code setItemInUse}) is started in the off hand afterwards.
 */
public final class OffHandUse {
    private static final class Running {
        final Player player;
        int ticks;

        Running(Player player) {
            this.player = player;
        }
    }

    private static final ThreadLocal<Running> RUNNING = new ThreadLocal<>();

    private OffHandUse() {}

    /** Runs {@code use}, the old code of an item in {@code hand}. */
    public static <T> T run(Player player, InteractionHand hand, Supplier<T> use) {
        if (player == null || hand != InteractionHand.OFF_HAND || RUNNING.get() != null) return use.get();
        Inventory inventory = player.getInventory();
        int slot = inventory.selected;
        Running running = new Running(player);
        swap(inventory.items, slot, inventory.offhand);
        RUNNING.set(running);
        try {
            return use.get();
        } finally {
            RUNNING.remove();
            swap(inventory.items, slot, inventory.offhand);
            if (running.ticks > 0) ItemUse.start(player, InteractionHand.OFF_HAND, running.ticks);
        }
    }

    /** Whether the code of an item in {@code player}'s off hand is running. */
    public static boolean running(Player player) {
        Running running = RUNNING.get();
        return running != null && running.player == player;
    }

    /** Whether a use that {@code player} starts now is kept back until the hands are as they were. */
    public static boolean defer(Player player, int ticks) {
        Running running = RUNNING.get();
        if (running == null || running.player != player) return false;
        running.ticks = ticks;
        return true;
    }

    static <E> void swap(List<E> items, int slot, List<E> offhand) {
        E main = items.get(slot);
        items.set(slot, offhand.get(0));
        offhand.set(0, main);
    }
}
