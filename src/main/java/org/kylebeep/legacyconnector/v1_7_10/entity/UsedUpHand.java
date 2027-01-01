package org.kylebeep.legacyconnector.v1_7_10.entity;

import java.lang.ref.WeakReference;
import java.util.function.Supplier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The stack in the hand that a mod has just counted down to 0. In 1.7.10 it held its slot until the click was over, so what the mod gave the player went
 * beside it, and the mod then wrote the used-up stack back to the hand. Today the slot counts as free: the full vial went there and was written over.
 */
public final class UsedUpHand {
    private static final ThreadLocal<WeakReference<ItemStack>> LAST = new ThreadLocal<>();

    private UsedUpHand() {}

    /** A mod, not the game, used {@code stack} up. */
    public static void usedUp(ItemStack stack) {
        LAST.set(new WeakReference<>(stack));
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
