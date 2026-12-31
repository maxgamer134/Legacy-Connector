package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.RecipeFireworks;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;

/**
 * NEI's sample firework recipes (charges, fading charges and rockets, with one more dye or charge at a time). The recipe viewer has pages of its own
 * for fireworks; this one is for mods that ask NEI's.
 */
public class FireworkRecipeHandler extends ShapelessRecipeHandler {
    private final InventoryCrafting inventoryCrafting = new InventoryCrafting(new Container() {
        @Override
        public boolean canInteractWith(EntityPlayer player) {
            return true;
        }
    }, 3, 3);
    private final RecipeFireworks recipeFireworks = new RecipeFireworks();
    public ArrayList<CachedFireworkRecipe> mfireworks = new ArrayList<>();

    public FireworkRecipeHandler() {
        stackorder = new int[][] {{0, 0}, {1, 0}, {2, 0}, {0, 1}, {1, 1}, {2, 1}, {0, 2}, {1, 2}, {2, 2}};
        loadAllFireworks();
    }

    private void loadAllFireworks() {
        for (Item shape : new Item[] {null, Items.fire_charge, Items.gold_nugget, Items.feather, Items.coal}) {
            for (Item effect : new Item[] {null, Items.diamond, Items.glowstone_dust}) add(0, Items.dye, Items.gunpowder, shape, effect, Items.dye);
        }
        add(2, Items.firework_charge, Items.gunpowder, Items.paper);
        add(2, Items.firework_charge, Items.gunpowder, Items.gunpowder, Items.paper);
        add(2, Items.firework_charge, Items.gunpowder, Items.gunpowder, Items.gunpowder, Items.paper);
        ItemStack charge = craft(List.of(new ItemStack(Items.gunpowder), new ItemStack(Items.dye)));
        add(1, Items.dye, charge == null ? new ItemStack(Items.firework_charge) : charge, Items.dye);
    }

    /** One recipe: what it takes, and the item of which it can take more. */
    private void add(int type, Item extra, Object... base) {
        List<Object> items = new ArrayList<>();
        for (Object o : base) if (o != null) items.add(o instanceof Item item ? any(item) : o);
        mfireworks.add(new CachedFireworkRecipe(items.toArray(), any(extra), type));
    }

    private static ItemStack any(Item item) {
        return new ItemStack(item, 1, OreDictionary.WILDCARD_VALUE);
    }

    private ItemStack craft(List<ItemStack> grid) {
        for (int i = 0; i < 9; i++) inventoryCrafting.setInventorySlotContents(i, i < grid.size() ? grid.get(i) : null);
        return recipeFireworks.matches(inventoryCrafting, null) ? recipeFireworks.getCraftingResult(null) : null;
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (CachedFireworkRecipe recipe : mfireworks) {
            if (recipe.result.item.getItem() != result.getItem()) continue;
            recipe.cycle();
            arecipes.add(recipe);
        }
    }

    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if (outputId.equals("crafting") && getClass() == FireworkRecipeHandler.class) arecipes.addAll(mfireworks);
        else super.loadCraftingRecipes(outputId, results);
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (CachedFireworkRecipe recipe : mfireworks) {
            if (!recipe.contains(recipe.ingredients, ingredient)) continue;
            recipe.cycle();
            arecipes.add(recipe);
        }
    }

    @Override
    public void onUpdate() {
        cycleticks++;
        if (cycleticks % 20 == 0) for (CachedRecipe recipe : arecipes) ((CachedFireworkRecipe) recipe).cycle();
    }

    @Override
    public String getRecipeName() {
        return "Fireworks";
    }

    public class CachedFireworkRecipe extends CachedShapelessRecipe {
        public Object[] baseIngredients;
        public Object extraIngred;
        public int recipeType;

        public CachedFireworkRecipe(Object[] base, Object extra, int type) {
            super(new ItemStack(type == 2 ? Items.fireworks : Items.firework_charge));
            baseIngredients = base;
            extraIngred = extra;
            recipeType = type;
            cycle();
        }

        /** The next number of further items. A grid the game does not craft (NEI gave up on the whole handler then) keeps the result it had. */
        public void cycle() {
            List<Object> items = new ArrayList<>(Arrays.asList(baseIngredients));
            for (int extras = cycleticks / 40 % (10 - items.size()); extras > 0; extras--) items.add(extraIngred);
            setIngredients(items);
            List<ItemStack> grid = new ArrayList<>();
            for (PositionedStack stack : getIngredients()) grid.add(stack.item);
            ItemStack made = craft(grid);
            if (made != null) setResult(made);
        }
    }
}
