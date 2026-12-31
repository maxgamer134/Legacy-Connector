package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** NEI's shapeless crafting handler (see {@link ShapedRecipeHandler}). */
public class ShapelessRecipeHandler extends TemplateRecipeHandler {
    /**
     * NEI's slot order for shapeless ingredients ({column, row} of the 3x3 grid): the first six fill the two left columns, the last three the
     * right one. Handlers that lay out their own shapeless recipes index it per ingredient.
     */
    public int[][] stackorder = new int[][] {{0, 0}, {1, 0}, {0, 1}, {1, 1}, {0, 2}, {1, 2}, {2, 0}, {2, 1}, {2, 2}};

    public class CachedShapelessRecipe extends CachedRecipe {
        public ArrayList<PositionedStack> ingredients = new ArrayList<>();
        public PositionedStack result;

        public CachedShapelessRecipe() {
        }

        public CachedShapelessRecipe(ItemStack output) {
            this();
            setResult(output);
        }

        public CachedShapelessRecipe(Object[] input, ItemStack output) {
            this(java.util.Arrays.asList(input), output);
        }

        public CachedShapelessRecipe(List<?> input, ItemStack output) {
            this(output);
            setIngredients(input);
        }

        public void setIngredients(List<?> items) {
            ingredients.clear();
            for (int ingred = 0; ingred < items.size(); ingred++) {
                if (items.get(ingred) == null) continue;
                // NEI's own order; past nine ingredients (not a crafting grid) row by row as before
                int column = ingred < stackorder.length ? stackorder[ingred][0] : ingred % 3;
                int row = ingred < stackorder.length ? stackorder[ingred][1] : ingred / 3;
                PositionedStack stack = new PositionedStack(items.get(ingred), 25 + column * 18, 6 + row * 18);
                stack.setMaxSize(1);
                ingredients.add(stack);
            }
        }

        public void setResult(ItemStack output) {
            result = new PositionedStack(output, 119, 24);
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return getCycledIngredients(cycleticks / 20, ingredients);
        }

        @Override
        public PositionedStack getResult() {
            return result;
        }
    }

    /** NEI's: a shapeless ore recipe; null when one of its ore slots has no stacks. */
    public CachedShapelessRecipe forgeShapelessRecipe(legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe recipe) {
        ArrayList<Object> items = recipe.getInput();
        for (Object item : items) if (item instanceof List<?> list && list.isEmpty()) return null;
        return new CachedShapelessRecipe(items, recipe.getRecipeOutput());
    }

    @Override
    public String getRecipeName() {
        return "Shapeless Crafting";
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

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
    }
}
