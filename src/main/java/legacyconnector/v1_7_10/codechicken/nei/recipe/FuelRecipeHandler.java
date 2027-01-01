package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;

/** NEI's page of furnace fuels: each fuel with the smelting recipes in turn. The recipe viewer shows its own; this one is for mods that ask NEI's. */
public class FuelRecipeHandler extends FurnaceRecipeHandler {
    private final ArrayList<SmeltingPair> mfurnace = new ArrayList<>();

    public FuelRecipeHandler() {
        loadAllSmelting();
    }

    @SuppressWarnings("unchecked")
    private void loadAllSmelting() {
        for (Map.Entry<ItemStack, ItemStack> recipe : new ArrayList<>(((Map<ItemStack, ItemStack>) FurnaceRecipes.smelting().getSmeltingList()).entrySet()))
            mfurnace.add(new SmeltingPair(recipe.getKey(), recipe.getValue()));
    }

    @Override
    public String getRecipeName() {
        return "Fuel";
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals("fuel") && getClass() == FuelRecipeHandler.class) for (FuelPair fuel : afuels) arecipes.add(new CachedFuelRecipe(fuel));
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (FuelPair fuel : afuels) if (fuel.stack.contains(ingredient)) arecipes.add(new CachedFuelRecipe(fuel));
    }

    @Override
    public String getOverlayIdentifier() {
        return "fuel";
    }

    @Override
    public List<String> handleItemTooltip(GuiRecipe gui, ItemStack stack, List<String> tip, int recipe) {
        CachedFuelRecipe shown = (CachedFuelRecipe) arecipes.get(recipe);
        float items = shown.fuel.burnTime / 200.0F;
        if (gui.isMouseOver(shown.fuel.stack, recipe) && items < 1.0F) {
            tip.add(number(1.0F / items) + " required");
        } else if (items > 1.0F && (gui.isMouseOver(shown.getResult(), recipe) || gui.isMouseOver(shown.getIngredient(), recipe))) {
            tip.add(number(items) + (gui.isMouseOver(shown.getResult(), recipe) ? " produced" : " processed"));
        }
        return tip;
    }

    private static String number(float n) {
        return n == Math.round(n) ? Integer.toString((int) n) : Float.toString(n);
    }

    public class CachedFuelRecipe extends CachedRecipe {
        public FuelPair fuel;

        public CachedFuelRecipe(FuelPair fuel) {
            this.fuel = fuel;
        }

        private SmeltingPair smelting() {
            return mfurnace.isEmpty() ? null : mfurnace.get(cycleticks / 48 % mfurnace.size());
        }

        @Override
        public PositionedStack getIngredient() {
            SmeltingPair now = smelting();
            return now == null ? null : now.ingred;
        }

        @Override
        public PositionedStack getResult() {
            SmeltingPair now = smelting();
            return now == null ? null : now.result;
        }

        @Override
        public PositionedStack getOtherStack() {
            return fuel.stack;
        }
    }
}
