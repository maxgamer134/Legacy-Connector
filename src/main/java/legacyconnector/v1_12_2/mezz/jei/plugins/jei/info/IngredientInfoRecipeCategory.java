package legacyconnector.v1_12_2.mezz.jei.plugins.jei.info;

import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;

/** JEI 4's (1.12.2) information category: an ingredient and its text. */
@SuppressWarnings("rawtypes")
public class IngredientInfoRecipeCategory implements IRecipeCategory<IngredientInfoRecipe> {
    public static final int recipeWidth = 160;
    public static final int recipeHeight = 125;

    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawable slotBackground;
    private final String localizedName;

    public IngredientInfoRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(recipeWidth, recipeHeight);
        this.icon = guiHelper.createDrawable(Constants.RECIPE_GUI_VANILLA, 240, 0, 16, 16);
        this.slotBackground = guiHelper.getSlotDrawable();
        this.localizedName = Translator.translateToLocal("gui.jei.category.itemInformation");
    }

    @Override public String getUid() { return VanillaRecipeCategoryUid.INFORMATION; }
    @Override public String getTitle() { return localizedName; }
    @Override public String getModName() { return "Just Enough Items"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, IngredientInfoRecipe recipeWrapper, IIngredients ingredients) {
        var stacks = recipeLayout.getItemStacks();
        stacks.init(0, true, 71, 0);
        stacks.setBackground(0, slotBackground);
        stacks.set(ingredients);
        var fluids = recipeLayout.getFluidStacks();
        fluids.init(0, true, 72, 1);
        fluids.set(ingredients);
    }
}
