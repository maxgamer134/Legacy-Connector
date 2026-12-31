package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/**
 * NEI's shaped crafting handler. Mods extend it for their own shaped recipes (adding to {@link #arecipes}); the vanilla
 * recipe list itself is the recipe viewer's: asked for {@code "crafting"} or for an item, this class alone lists nothing. Every lookup still goes
 * NEI's way ({@code "item"} to {@code loadCraftingRecipes(ItemStack)}), so a mod's handler that calls {@code super} gets it.
 */
public class ShapedRecipeHandler extends TemplateRecipeHandler {
    public class CachedShapedRecipe extends CachedRecipe {
        public ArrayList<PositionedStack> ingredients = new ArrayList<>();
        public PositionedStack result;

        public CachedShapedRecipe(int width, int height, Object[] items, ItemStack out) {
            result = new PositionedStack(out, 119, 24);
            setIngredients(width, height, items);
        }

        /** NEI 1.4.7 / 1.5.2: a vanilla shaped recipe. */
        public CachedShapedRecipe(legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes recipe) {
            this(recipe.recipeWidth, recipe.recipeHeight, recipe.recipeItems, recipe.getRecipeOutput());
        }

        public void setIngredients(int width, int height, Object[] items) {
            for (int x = 0; x < width; x++) {
                for (int y = 0; y < height; y++) {
                    int index = y * width + x;
                    if (index >= items.length || items[index] == null) continue;
                    PositionedStack stack = new PositionedStack(items[index], 25 + x * 18, 6 + y * 18, false);
                    stack.setMaxSize(1);
                    ingredients.add(stack);
                }
            }
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return getCycledIngredients(cycleticks / 20, ingredients);
        }

        @Override
        public PositionedStack getResult() {
            return result;
        }

        public void computeVisuals() {
            for (PositionedStack p : ingredients) p.generatePermutations();
            result.generatePermutations();
        }
    }

    /**
     * NEI's: a shaped ore recipe laid out in its grid; null when one of its ore slots has no stacks (a name nothing registered). Thermal
     * Expansion's upgrade handler skips a null, so with the method missing none of its recipes was listed.
     */
    public CachedShapedRecipe forgeShapedRecipe(legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe recipe) {
        Object[] items = recipe.getInput();
        for (Object item : items) if (item instanceof List<?> list && list.isEmpty()) return null;
        return new CachedShapedRecipe(recipe.mcc$width(), recipe.mcc$height(), items, recipe.getRecipeOutput());
    }

    @Override
    public String getRecipeName() {
        return "Shaped Crafting";
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/crafting_table.png";
    }

    @Override
    public String getOverlayIdentifier() {
        return "crafting";
    }

    @Override
    public Class<? extends GuiContainer> getGuiClass() {
        return null;
    }
}
