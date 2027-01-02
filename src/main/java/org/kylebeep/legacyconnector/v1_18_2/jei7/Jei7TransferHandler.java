package org.kylebeep.legacyconnector.v1_18_2.jei7;

import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Added to an old {@code IRecipeTransferHandler}, whose transfer took the recipe layout; either of JEI 7's two forms. */
public interface Jei7TransferHandler {
    default IRecipeTransferError transferRecipe(AbstractContainerMenu menu, Object recipe, IRecipeLayout7 layout, Player player, boolean max, boolean transfer) {
        return transferRecipe(menu, layout, player, max, transfer);
    }

    default IRecipeTransferError transferRecipe(AbstractContainerMenu menu, IRecipeLayout7 layout, Player player, boolean max, boolean transfer) {
        return null;
    }
}
