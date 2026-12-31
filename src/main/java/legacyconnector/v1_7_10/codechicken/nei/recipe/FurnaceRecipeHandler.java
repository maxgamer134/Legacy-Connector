package legacyconnector.v1_7_10.codechicken.nei.recipe;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import legacyconnector.v1_7_10.codechicken.nei.ItemList;
import legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiFurnace;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityFurnace;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;

/**
 * NEI's smelting handler. Mods subclass it for furnace-like machines (Traincraft's distillation tower and open hearth furnace) and
 * fill {@link #arecipes} themselves; one that leaves the item lookups to this class shows the furnace's recipes, as in NEI. The layer does not
 * register this handler: the vanilla smelting category is the recipe viewer's own.
 */
public class FurnaceRecipeHandler extends TemplateRecipeHandler {
    /** A fuel of the furnace: its stack (at the fuel slot of the furnace recipe) and the ticks it burns. */
    public static class FuelPair {
        public PositionedStack stack;
        public int burnTime;

        public FuelPair(ItemStack ingred, int burnTime) {
            this.stack = new PositionedStack(ingred, 51, 42, false);
            this.burnTime = burnTime;
        }
    }

    /** A smelting recipe at the furnace's slots, with the fuels in turn (one each 48 ticks). */
    public class SmeltingPair extends CachedRecipe {
        PositionedStack ingred;
        PositionedStack result;

        public SmeltingPair(ItemStack ingred, ItemStack result) {
            ItemStack.mcc$set$stackSize(ingred, 1);
            this.ingred = new PositionedStack(ingred, 51, 6);
            this.result = new PositionedStack(result, 111, 24);
        }

        @Override
        public List<PositionedStack> getIngredients() {
            return getCycledIngredients(cycleticks / 48, Arrays.asList(ingred));
        }

        @Override
        public PositionedStack getResult() {
            return result;
        }

        /** No fuel at all only happens here before the item list is there; NEI divided by zero then. */
        @Override
        public PositionedStack getOtherStack() {
            return afuels.isEmpty() ? null : afuels.get(cycleticks / 48 % afuels.size()).stack;
        }
    }

    /** NEI: every fuel of the item list (handlers of furnace-like machines list them as their fuel choices); filled when the NEI plugins load. */
    public static ArrayList<FuelPair> afuels = new ArrayList<>();
    /** NEI: item ids a plugin excludes from {@link #afuels}. */
    public static TreeSet<Integer> efuels = new TreeSet<>();

    /** Fuels NEI left out of {@link #afuels}. */
    private static Set<Item> excludedFuels() {
        Set<Item> out = new HashSet<>();
        for (Block block : new Block[] {Blocks.brown_mushroom, Blocks.red_mushroom, Blocks.standing_sign, Blocks.wall_sign, Blocks.wooden_door, Blocks.trapped_chest}) {
            Item item = Item.getItemFromBlock(block);
            if (item != null) out.add(item);
        }
        return out;
    }

    /** Fills {@link #afuels} from the item list: each stack the furnace burns. */
    public static void mcc$findFuels() {
        ArrayList<FuelPair> found = new ArrayList<>();
        Set<Item> excluded = excludedFuels();
        for (ItemStack stack : ItemList.items) {
            try {
                if (excluded.contains(stack.getItem())) continue;
                int burn = TileEntityFurnace.getItemBurnTime(stack);
                if (burn > 0) found.add(new FuelPair(stack.copy(), burn));
            } catch (RuntimeException | LinkageError e) {
                // an item whose fuel value cannot be asked
            }
        }
        afuels.clear();
        afuels.addAll(found);
    }

    @Override
    public void loadTransferRects() {
        transferRects.add(new RecipeTransferRect(new Rectangle(50, 23, 18, 18), "fuel"));
        transferRects.add(new RecipeTransferRect(new Rectangle(74, 23, 24, 18), "smelting"));
    }

    @Override
    public Class<? extends GuiContainer> getGuiClass() {
        return GuiFurnace.class;
    }

    @Override
    public TemplateRecipeHandler newInstance() {
        if (afuels.isEmpty()) mcc$findFuels();
        return super.newInstance();
    }

    /** Every smelting recipe is only listed by this class itself: a machine's handler that extends it lists its own. */
    @Override
    public void loadCraftingRecipes(String outputId, Object... results) {
        if ("smelting".equals(outputId) && getClass() == FurnaceRecipeHandler.class) {
            for (Map.Entry<ItemStack, ItemStack> r : smelting()) arecipes.add(new SmeltingPair(r.getKey(), r.getValue()));
        } else {
            super.loadCraftingRecipes(outputId, results);
        }
    }

    @Override
    public void loadCraftingRecipes(ItemStack result) {
        for (Map.Entry<ItemStack, ItemStack> r : smelting()) {
            if (NEIServerUtils.areStacksSameType(r.getValue(), result)) arecipes.add(new SmeltingPair(r.getKey(), r.getValue()));
        }
    }

    @Override
    public void loadUsageRecipes(String inputId, Object... ingredients) {
        if ("fuel".equals(inputId) && getClass() == FurnaceRecipeHandler.class) loadCraftingRecipes("smelting");
        else super.loadUsageRecipes(inputId, ingredients);
    }

    @Override
    public void loadUsageRecipes(ItemStack ingredient) {
        for (Map.Entry<ItemStack, ItemStack> r : smelting()) {
            if (!NEIServerUtils.areStacksSameTypeCrafting(r.getKey(), ingredient)) continue;
            SmeltingPair pair = new SmeltingPair(r.getKey(), r.getValue());
            pair.setIngredientPermutation(Arrays.asList(pair.ingred), ingredient);
            arecipes.add(pair);
        }
    }

    /** The smelting list as it is now (a copy: another thread may still add to it). */
    @SuppressWarnings("unchecked")
    private static List<Map.Entry<ItemStack, ItemStack>> smelting() {
        return new ArrayList<>(((Map<ItemStack, ItemStack>) FurnaceRecipes.smelting().getSmeltingList()).entrySet());
    }

    /** The flame burning down and the arrow filling, 48 ticks each. */
    @Override
    public void drawExtras(int recipe) {
        drawProgressBar(51, 25, 176, 0, 14, 14, 48, 7);
        drawProgressBar(74, 23, 176, 14, 24, 16, 48, 0);
    }

    @Override
    public String getRecipeName() {
        return "Smelting";
    }

    @Override
    public String getGuiTexture() {
        return "textures/gui/container/furnace.png";
    }

    @Override
    public String getOverlayIdentifier() {
        return "smelting";
    }
}
