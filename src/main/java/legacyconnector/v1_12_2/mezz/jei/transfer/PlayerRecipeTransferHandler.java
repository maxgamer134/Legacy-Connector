package legacyconnector.v1_12_2.mezz.jei.transfer;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.Internal;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredient;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import legacyconnector.v1_12_2.mezz.jei.config.ServerInfo;
import legacyconnector.v1_12_2.mezz.jei.gui.ingredients.GuiItemStackGroup;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** JEI 4's (1.12.2) handler of the player's own grid: a recipe of three rows in one of two. */
public class PlayerRecipeTransferHandler implements IRecipeTransferHandler<ContainerPlayer> {
    private final IRecipeTransferHandlerHelper handlerHelper;
    private final IRecipeTransferInfo<ContainerPlayer> transferHelper = new BasicRecipeTransferInfo<>(ContainerPlayer.class, VanillaRecipeCategoryUid.CRAFTING, 1, 4, 9, 36);

    public PlayerRecipeTransferHandler(IRecipeTransferHandlerHelper handlerHelper) {
        this.handlerHelper = handlerHelper;
    }

    @Override
    public Class<ContainerPlayer> getContainerClass() {
        return transferHelper.getContainerClass();
    }

    @Override
    public String getRecipeCategoryUid() {
        return transferHelper.getRecipeCategoryUid();
    }

    @Override
    public IRecipeTransferError transferRecipe(ContainerPlayer container, IRecipeLayout recipeLayout, EntityPlayer player, boolean maxTransfer, boolean doTransfer) {
        if (!ServerInfo.isJeiOnServer()) return handlerHelper.createUserErrorWithTooltip(Translator.translateToLocal("jei.tooltip.error.recipe.transfer.no.server"));
        if (!transferHelper.canHandle(container)) return handlerHelper.createInternalError();
        var recipe = recipeLayout.getItemStacks().getGuiIngredients();
        List<IGuiIngredient<ItemStack>> inputs = new ArrayList<>();
        for (int slot : new java.util.TreeSet<>(recipe.keySet())) if (recipe.get(slot).isInput()) inputs.add(recipe.get(slot));
        for (int i = 0; i < inputs.size(); i++) {
            if ((i == 2 || i > 4) && i < 9 && !inputs.get(i).getAllIngredients().isEmpty()) {
                return handlerHelper.createUserErrorWithTooltip(Translator.translateToLocal("jei.tooltip.error.recipe.transfer.too.large.player.inventory"));
            }
        }
        var grid = new GuiItemStackGroup(null, 0);
        int[] corner = {0, 1, 3, 4};
        for (int i = 0; i < corner.length; i++) {
            if (corner[i] >= inputs.size()) continue;
            grid.init(i, true, 0, 0);
            grid.set(i, inputs.get(corner[i]).getAllIngredients());
        }
        return new BasicRecipeTransferHandler.Move<>(container, transferHelper, handlerHelper, Internal.getStackHelper())
                .run(grid.getGuiIngredients(), recipe, player, maxTransfer, doTransfer, false);
    }
}
