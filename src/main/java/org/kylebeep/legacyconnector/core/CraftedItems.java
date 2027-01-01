package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.HeldStackSwap;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemHolder;

/** Results of the game's crafting grids that hosted items hear about. */
public final class CraftedItems {
    private CraftedItems() {}

    public static boolean hosted(Item item) {
        return item instanceof LegacyItemHolder || item instanceof HeldStackSwap.Hosted;
    }

    /** The result is about to be moved out of the grid as a whole. */
    public static void beforeMove(ItemStack stack, Player player) {
        if (!stack.isEmpty() && hosted(stack.getItem())) stack.getItem().onCraftedBy(stack, player.level(), player);
    }
}
