package org.kylebeep.legacyconnector.core;

import java.lang.ref.WeakReference;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The stack in the hand that a mod has just counted down to 0. Up to 1.10.2 it held its slot until the click was over, so what the mod gave the player went
 * beside it, and the mod then wrote the used-up stack back to the hand. Today the slot counts as free: the full vial went there and was written over.
 */
public final class UsedUpHand {
    private static final ThreadLocal<WeakReference<ItemStack>> LAST = new ThreadLocal<>();

    private UsedUpHand() {}

    /** A click or a bite ends with the tick it came in; the slot is free from then on. */
    public static void register(net.neoforged.bus.api.IEventBus game) {
        game.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, net.neoforged.neoforge.event.tick.LevelTickEvent.Pre.class, e -> LAST.remove());
    }

    /** A mod, not the game, used {@code stack} up. */
    public static void usedUp(ItemStack stack) {
        LAST.set(new WeakReference<>(stack));
    }

    /** Whether a used-up stack kept its slot in the version a mod was written for. */
    public static boolean keptSlot(String writtenFor) {
        return writtenFor.startsWith("1.7") || writtenFor.startsWith("1.8") || writtenFor.startsWith("1.9") || writtenFor.startsWith("1.10");
    }

    /** Runs something that looks for room in the inventory; such a stack in the hand keeps its slot. */
    public static <T> T keeping(Inventory inventory, Supplier<T> run) {
        int slot = inventory.selected;
        if (slot < 0 || slot >= inventory.items.size()) return run.get();
        ItemStack held = inventory.items.get(slot);
        var last = LAST.get();
        if (!held.isEmpty() || last == null || last.get() != held) return run.get();
        ItemStack taken = new ItemStack(Items.BARRIER, 64); // nothing is added to a full one; no event or sound: nothing changes for the player
        inventory.items.set(slot, taken);
        try {
            return run.get();
        } finally {
            if (inventory.items.get(slot) == taken) inventory.items.set(slot, held);
        }
    }
}
