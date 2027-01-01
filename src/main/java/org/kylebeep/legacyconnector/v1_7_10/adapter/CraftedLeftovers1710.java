package org.kylebeep.legacyconnector.v1_7_10.adapter;

import legacyconnector.v1_7_10.net.minecraft.item.Item;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;

/**
 * What 1.7.10's {@code SlotCrafting.onPickupFromSlot} did with an ingredient's container item: Forge's {@code doesContainerItemLeaveCraftingGrid} (yes unless
 * the mod says no) sent it to the player's inventory, and only what found no room there stayed in the grid. The game now leaves every remainder in the grid.
 * Only the items of 1.7.10 (and older) mods are asked; the game's own buckets keep the game's rule.
 */
public final class CraftedLeftovers1710 {
    private CraftedLeftovers1710() {}

    /** Gives {@code player} what leaves the grid; the answer is what the game still has to put back, {@code left} itself when nothing left. */
    public static NonNullList<ItemStack> give(Player player, CraftingInput grid, NonNullList<ItemStack> left) {
        if (player == null) return left;
        NonNullList<ItemStack> stays = null;
        for (int i = 0; i < left.size() && i < grid.size(); i++) {
            ItemStack rest = left.get(i), used = grid.getItem(i);
            // without a recipe the game answers with the ingredients themselves
            if (rest.isEmpty() || rest == used || !leaves(used)) continue;
            if (stays == null) {
                stays = NonNullList.withSize(left.size(), ItemStack.EMPTY);
                for (int k = 0; k < left.size(); k++) stays.set(k, left.get(k));
            }
            ItemStack given = rest.copy();
            player.getInventory().add(given); // takes what it has room for out of the stack
            stays.set(i, given);
        }
        return stays == null ? left : stays;
    }

    private static boolean leaves(ItemStack used) {
        if (!(used.getItem() instanceof LegacyItemHolder holder) || !(holder.legacyItem() instanceof Item legacy)) return false;
        try {
            return ItemCallbacks.hasRemainder(legacy, used)
                    && legacy.doesContainerItemLeaveCraftingGrid(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(used));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("doesContainerItemLeaveCraftingGrid", legacy, e, null);
            return false;
        }
    }
}
