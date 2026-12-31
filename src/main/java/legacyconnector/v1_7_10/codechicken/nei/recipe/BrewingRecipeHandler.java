package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_7_10.codechicken.nei.ItemList;
import legacyconnector.v1_7_10.codechicken.nei.ItemStackSet;
import legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiBrewingStand;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemPotion;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper;

/**
 * NEI's brewing recipes, found by brewing: every ingredient tried on every potion reached so far. The recipe viewer shows the game's own brewing,
 * so the layer does not register this handler; mods read {@link #apotions}, extend it, or search again after adding ingredients.
 */
public class BrewingRecipeHandler extends TemplateRecipeHandler {
    public static final ItemStackSet ingredients = new ItemStackSet();
    public static final HashSet<BrewingRecipe> apotions = new HashSet<>();

    public static class BrewingRecipe {
        public PositionedStack precursorPotion;
        public PositionedStack result;
        public PositionedStack ingredient;

        public BrewingRecipe(ItemStack ingred, int basePotionID, int resultDamage) {
            precursorPotion = new PositionedStack(new ItemStack(Items.potionitem, 1, basePotionID), 51, 35);
            ingredient = new PositionedStack(ingred, 74, 6);
            result = new PositionedStack(new ItemStack(Items.potionitem, 1, resultDamage), 97, 35);
        }
    }

    public class CachedBrewingRecipe extends CachedRecipe {
        public BrewingRecipe recipe;

        public CachedBrewingRecipe(BrewingRecipe recipe) {
            this.recipe = recipe;
        }

        @Override
        public PositionedStack getResult() {
            return recipe.result;
        }

        @Override
        public ArrayList<PositionedStack> getIngredients() {
            return new ArrayList<>(List.of(recipe.ingredient, recipe.precursorPotion));
        }
    }

    @Override
    public void loadTransferRects() {
        transferRects.add(new RecipeTransferRect(new Rectangle(58, 3, 14, 30), "brewing"));
        transferRects.add(new RecipeTransferRect(new Rectangle(92, 3, 14, 30), "brewing"));
        transferRects.add(new RecipeTransferRect(new Rectangle(68, 23, 28, 18), "brewing"));
    }

    @Override
    public Class<? extends GuiContainer> getGuiClass() {
        return GuiBrewingStand.class;
    }

    @Override
    public String getRecipeName() {
        return "Brewing";
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if ("brewing".equals(outputId) && getClass() == BrewingRecipeHandler.class) {
            for (BrewingRecipe recipe : apotions) arecipes.add(new CachedBrewingRecipe(recipe));
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        if (result.getItem() != Items.potionitem) return;
        for (BrewingRecipe recipe : apotions) {
            if (recipe.result.item.getItemDamage() == result.getItemDamage()) arecipes.add(new CachedBrewingRecipe(recipe));
        }
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        if (ingredient.getItem() != Items.potionitem && !ingredients.contains(ingredient)) return;
        for (BrewingRecipe recipe : apotions) {
            if (NEIServerUtils.areStacksSameType(recipe.ingredient.item, ingredient)
                    || NEIServerUtils.areStacksSameType(recipe.precursorPotion.item, ingredient)) arecipes.add(new CachedBrewingRecipe(recipe));
        }
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/brewing_stand.png";
    }

    @Override
    public void drawExtras(int recipe) {
        drawProgressBar(92, 5, 176, 0, 8, 30, 120, 1);
        drawProgressBar(60, 1, 185, -2, 12, 30, 35, 3);
    }

    @Override
    public String getOverlayIdentifier() {
        return "brewing";
    }

    /**
     * Fills {@link #apotions}, starting from the water bottle (0). NEI collected the ingredients while it listed the items; here that happens when
     * a search finds none. NEI also listed exactly the potions found and made subsets of them: the viewer lists the game's modern potions,
     * which those would replace, and has no subsets, so neither is done.
     */
    public static void searchPotions() {
        if (ingredients.isEmpty()) {
            for (ItemStack stack : ItemList.items) {
                try {
                    if (stack.getItem().isPotionIngredient(stack)) ingredients.add(stack);
                } catch (RuntimeException | LinkageError e) {
                    // an item that cannot tell
                }
            }
        }
        Set<Integer> known = new TreeSet<>(Set.of(0));
        Set<Integer> search = Set.of(0);
        while (!search.isEmpty()) {
            Set<Integer> found = new HashSet<>();
            for (int base : search) {
                if (ItemPotion.isSplash(base)) continue;
                for (ItemStack ingred : ingredients.values()) {
                    int result = PotionHelper.applyIngredient(base, ingred.getItem().getPotionEffect(ingred));
                    if (!ItemPotion.isSplash(result) && !brews(base, result)) continue;
                    apotions.add(new BrewingRecipe(ingred, base, result));
                    if (known.add(result)) found.add(result);
                }
            }
            search = found;
        }
    }

    /** The brewing stand's rule: a different potion, not the same effects again, and no change of a level or length already chosen. */
    private static boolean brews(int base, int result) {
        List<?> before = Items.potionitem.getEffects(base), after = Items.potionitem.getEffects(result);
        if (base > 0 && before == after) return false;
        if (before != null && (before.equals(after) || after == null)) return false;
        int level = base & 224;
        return base != result && (level == 0 || level == (result & 224));
    }
}
