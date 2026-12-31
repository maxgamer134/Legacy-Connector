package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace;

import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** JEI 4's (1.12.2) smelting category. */
public class FurnaceSmeltingCategory extends FurnaceRecipeCategory<SmeltingRecipe> {
    private final IDrawable background;
    private final IDrawable icon;
    private final String localizedName;

    public FurnaceSmeltingCategory(IGuiHelper guiHelper) {
        super(guiHelper);
        this.background = guiHelper.createDrawable(Constants.RECIPE_GUI_VANILLA, 0, 114, 82, 54);
        this.icon = guiHelper.createDrawableIngredient(new ItemStack(Blocks.FURNACE));
        this.localizedName = Translator.translateToLocal("gui.jei.category.smelting");
    }

    @Override public String getUid() { return VanillaRecipeCategoryUid.SMELTING; }
    @Override public String getTitle() { return localizedName; }
    @Override public String getModName() { return "Minecraft"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void drawExtras(Minecraft minecraft) {
        animatedFlame.draw(minecraft, 1, 20);
        arrow.draw(minecraft, 24, 18);
    }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, SmeltingRecipe recipeWrapper, IIngredients ingredients) {
        var stacks = recipeLayout.getItemStacks();
        stacks.init(inputSlot, true, 0, 0);
        stacks.init(outputSlot, false, 60, 18);
        stacks.set(ingredients);
    }
}
