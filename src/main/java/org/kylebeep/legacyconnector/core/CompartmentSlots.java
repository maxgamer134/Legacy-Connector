package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The slot number of an item's inventory tick up to 1.20.1: the game ticked the main inventory, the armour and the offhand as lists of their own and passed
 * the index inside the list (boots 0 to helmet 3, offhand 0), with "selected" when that index was the hotbar's selected one. 1.21.1 counts on through all
 * lists (36 to 39 and 40). Old mods compare the number with an armour slot's index, or set {@code armor[slot]} with it.
 */
public final class CompartmentSlots {
    private CompartmentSlots() {}

    /** The old number for the one 1.21.1 passes; a number that is not the stack's place in the player's inventory stays (also one already turned back). */
    public static int slot(ItemStack stack, Entity entity, int slot) {
        if (!(entity instanceof Player player)) return slot;
        Inventory inventory = player.getInventory();
        int main = inventory.items.size(), offhand = main + inventory.armor.size();
        if (slot < main || slot >= inventory.getContainerSize() || inventory.getItem(slot) != stack) return slot;
        return slot < offhand ? slot - main : slot - offhand;
    }

    /** The old "selected" that goes with {@link #slot}; {@code slot} is still 1.21.1's number. */
    public static boolean selected(ItemStack stack, Entity entity, int slot, boolean selected) {
        int old = slot(stack, entity, slot);
        return old == slot ? selected : ((Player) entity).getInventory().selected == old;
    }
}
