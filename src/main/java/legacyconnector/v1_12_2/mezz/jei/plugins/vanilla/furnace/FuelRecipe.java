package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.IGuiHelper;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IDrawableAnimated;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.config.Constants;
import legacyconnector.v1_12_2.mezz.jei.util.Translator;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** JEI 4's (1.12.2) fuel recipe: stacks that burn equally long, and how many items each smelts. */
public class FuelRecipe implements IRecipeWrapper {
    private final List<List<ItemStack>> inputs;
    private final String smeltCountString;
    private final IDrawableAnimated flame;

    public FuelRecipe(IGuiHelper guiHelper, Collection<ItemStack> input, int burnTime) {
        if (burnTime <= 0) throw new IllegalArgumentException("burn time must be greater than 0");
        this.inputs = List.of(new ArrayList<>(input));
        if (burnTime == 200) {
            this.smeltCountString = Translator.translateToLocal("gui.jei.category.fuel.smeltCount.single");
        } else {
            NumberFormat number = NumberFormat.getNumberInstance();
            number.setMaximumFractionDigits(2);
            this.smeltCountString = Translator.translateToLocalFormatted("gui.jei.category.fuel.smeltCount", number.format((double) (burnTime / 200.0F)));
        }
        this.flame = guiHelper.drawableBuilder(Constants.RECIPE_GUI_VANILLA, 82, 114, 14, 14).buildAnimated(burnTime, IDrawableAnimated.StartDirection.TOP, true);
    }

    @Override
    public void getIngredients(IIngredients ingredients) {
        ingredients.setInputLists(VanillaTypes.ITEM, inputs);
    }

    @Override
    public void drawInfo(Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
        flame.draw(minecraft, 1, 0);
        minecraft.fontRenderer.drawString(smeltCountString, 24, 13, java.awt.Color.gray.getRGB());
    }
}
