package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace;

import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;

/** JEI 4's (1.12.2) fuel category. */
public class FurnaceFuelCategory extends FurnaceRecipeCategory<FuelRecipe> {
    private final IDrawable background;
    private final String localizedName;

    public FurnaceFuelCategory(IGuiHelper guiHelper) {
        super(guiHelper);
        this.background = guiHelper.drawableBuilder(Constants.RECIPE_GUI_VANILLA, 0, 134, 18, 34).addPadding(0, 0, 0, 88).build();
        this.localizedName = Translator.translateToLocal("gui.jei.category.fuel");
    }

    @Override public String getUid() { return VanillaRecipeCategoryUid.FUEL; }
    @Override public String getTitle() { return localizedName; }
    @Override public String getModName() { return "Minecraft"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return staticFlame; }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, FuelRecipe recipeWrapper, IIngredients ingredients) {
        var stacks = recipeLayout.getItemStacks();
        stacks.init(fuelSlot, true, 0, 16);
        stacks.set(ingredients);
    }
}
