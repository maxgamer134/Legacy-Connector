package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing;

import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableAnimated;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableStatic;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayout;
import legacyconnector.v1_12_2.mezz.jei.api.gui.ITickTimer;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** JEI 4's (1.12.2) brewing category: three times the potion (slots 0 to 2), the ingredient (3) and the result (4). */
public class BrewingRecipeCategory implements IRecipeCategory<BrewingRecipeWrapper> {
    private static final int[] BUBBLES = {29, 23, 18, 13, 9, 5, 0};

    private final IDrawable background;
    private final IDrawable icon;
    private final IDrawable slotDrawable;
    private final String localizedName;
    private final IDrawableAnimated arrow;
    private final IDrawableAnimated bubbles;
    private final IDrawableStatic blazeHeat;

    public BrewingRecipeCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.drawableBuilder(Constants.RECIPE_GUI_VANILLA, 0, 0, 64, 60).addPadding(1, 0, 0, 50).build();
        this.icon = guiHelper.createDrawableIngredient(new ItemStack(Items.BREWING_STAND));
        this.localizedName = Translator.translateToLocal("gui.jei.category.brewing");
        this.arrow = guiHelper.drawableBuilder(Constants.RECIPE_GUI_VANILLA, 64, 0, 9, 28).buildAnimated(400, IDrawableAnimated.StartDirection.TOP, false);
        ITickTimer steps = guiHelper.createTickTimer(14, BUBBLES.length - 1, false);
        this.bubbles = guiHelper.drawableBuilder(Constants.RECIPE_GUI_VANILLA, 73, 0, 12, 29).buildAnimated(new ITickTimer() {
            @Override
            public int getValue() {
                return BUBBLES[steps.getValue()];
            }

            @Override
            public int getMaxValue() {
                return BUBBLES[0];
            }
        }, IDrawableAnimated.StartDirection.BOTTOM);
        this.blazeHeat = guiHelper.createDrawable(Constants.RECIPE_GUI_VANILLA, 64, 29, 18, 4);
        this.slotDrawable = guiHelper.getSlotDrawable();
    }

    @Override public String getUid() { return VanillaRecipeCategoryUid.BREWING; }
    @Override public String getTitle() { return localizedName; }
    @Override public String getModName() { return "Minecraft"; }
    @Override public IDrawable getBackground() { return background; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public void drawExtras(Minecraft minecraft) {
        blazeHeat.draw(minecraft, 5, 30);
        bubbles.draw(minecraft, 8, 0);
        arrow.draw(minecraft, 42, 2);
    }

    @Override
    public void setRecipe(IRecipeLayout recipeLayout, BrewingRecipeWrapper recipeWrapper, IIngredients ingredients) {
        var stacks = recipeLayout.getItemStacks();
        stacks.init(0, true, 0, 36);
        stacks.init(1, true, 23, 43);
        stacks.init(2, true, 46, 36);
        stacks.init(3, true, 23, 2);
        stacks.init(4, false, 80, 2);
        stacks.setBackground(4, slotDrawable);
        stacks.set(ingredients);
    }
}
