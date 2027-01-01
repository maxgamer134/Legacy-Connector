package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil;

import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** JEI 4's (1.12.2) anvil category. */
public class AnvilRecipeCategory implements IRecipeCategory<AnvilRecipeWrapper> {
    private final IDrawable background;
    private final IDrawable icon;

    public AnvilRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.drawableBuilder(Constants.RECIPE_GUI_VANILLA, 0, 168, 125, 18).addPadding(0, 20, 0, 0).build();
        this.icon = guiHelper.createDrawableIngredient(new ItemStack(Blocks.ANVIL));
    }

    @Override public String getUid() { return VanillaRecipeCategoryUid.ANVIL; }
    @Override public String getTitle() { return Blocks.ANVIL.getLocalizedName(); }
    @Override public String getModName() { return "Minecraft"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, AnvilRecipeWrapper recipeWrapper, IIngredients ingredients) {
        var stacks = recipeLayout.getItemStacks();
        stacks.init(0, true, 0, 0);
        stacks.init(1, true, 49, 0);
        stacks.init(2, false, 107, 0);
        stacks.set(ingredients);
        recipeWrapper.mcc$shown(stacks.getGuiIngredients());
    }
}
