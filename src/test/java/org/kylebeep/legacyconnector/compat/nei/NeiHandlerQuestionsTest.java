package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.ItemPanel;
import legacyconnector.v1_7_10.codechicken.nei.LayoutManager;
import legacyconnector.v1_7_10.codechicken.nei.NEIClientConfig;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ShapedRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ShapelessRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What a recipe handler asks NEI and is asked by it: tooltips of the items on its page, the slot under the mouse, lookups through super, the item list. */
class NeiHandlerQuestionsTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void noViewer() {
        NeiBridge.viewer = null;
        ItemPanel.items.clear();
    }

    /** Coal to iron, with a chance told at the iron, a note at coal and a gauge that answers where no item is. */
    private static final class Page extends TemplateRecipeHandler {
        final PositionedStack coal = new PositionedStack(new ItemStack(Items.coal), 10, 10), iron = new PositionedStack(new ItemStack(Items.iron_ingot), 28, 10);

        @Override
        public String getRecipeName() {
            return "page";
        }

        @Override
        public String getGuiTexture() {
            return "page";
        }

        @Override
        public List<PositionedStack> getIngredientStacks(int recipe) {
            return List.of(coal);
        }

        @Override
        public PositionedStack getResultStack(int recipe) {
            return iron;
        }

        @Override
        public List<PositionedStack> getOtherStacks(int recipe) {
            return List.of();
        }

        @Override
        public List<String> handleItemTooltip(GuiRecipe gui, ItemStack stack, List<String> tip, int recipe) {
            if (stack == null) tip.add("gauge");
            else if (gui.isMouseOver(iron, recipe)) tip.add(1, "chance of " + (stack.getItem() == Items.iron_ingot));
            return tip;
        }
    }

    private static final class Silent extends TemplateRecipeHandler {
        @Override
        public String getRecipeName() {
            return "silent";
        }

        @Override
        public String getGuiTexture() {
            return "silent";
        }
    }

    @Test
    void theHandlerSpeaksInTheTooltipOfItsItems() {
        for (int index : new int[] {0, 1}) { // the second recipe of a page sits lower
            Page page = new Page();
            var coal = new NeiBridge.Slot(10, 10, List.of(), List.of(), SlotExtras.from(SlotExtras.INGREDIENT, 0));
            var iron = new NeiBridge.Slot(28, 10, List.of(), List.of(), SlotExtras.from(SlotExtras.RESULT, 0));
            var recipe = new NeiBridge.Recipe(List.of(coal), List.of(iron), List.of(), page, index, null);
            var shown = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
            assertEquals(List.of("chance of true"), SlotExtras.tooltip(recipe, iron, shown));
            assertEquals(List.of("chance of true"), SlotExtras.tooltip(recipe, iron, null), "a viewer that does not say what it shows");
            assertEquals(List.of(), SlotExtras.tooltip(recipe, coal, null));
            assertEquals(List.of("gauge"), SlotExtras.pageTooltip(recipe, 80, 40));
        }
    }

    @Test
    void onlyHandlersWithAnAnswerAreAsked() {
        assertTrue(RecipeScreen.tellsOfItems(new Page()));
        assertFalse(RecipeScreen.tellsOfItems(new Silent()));
    }

    @Test
    void newLinesAreFoundWhereverTheyStand() {
        assertEquals(List.of("b", "a"), SlotExtras.added(List.of("a", "c"), List.of("b", "a", "a", "c")));
        assertEquals(List.of(), SlotExtras.added(List.of("a", "c"), List.of("c")));
    }

    @Test
    void theMouseIsOverTheSlotAndThePixelAroundIt() {
        Page page = new Page();
        for (int recipe : new int[] {0, 1}) {
            assertTrue(new RecipeScreen(page, recipe, 18, 18).isMouseOver(page.coal, recipe));
            assertFalse(new RecipeScreen(page, recipe, 18, 18).isMouseOver(page.iron, recipe));
            assertTrue(new RecipeScreen(page, recipe, 9, 26).isMouseOver(page.coal, recipe));
            assertFalse(new RecipeScreen(page, recipe, 8, 18).isMouseOver(page.coal, recipe));
            assertFalse(new RecipeScreen(page, recipe, 18, 27).isMouseOver(page.coal, recipe));
        }
    }

    private static final class Shaped extends ShapedRecipeHandler {
        final List<Object> asked = new ArrayList<>();

        @Override
        public void loadCraftingRecipes(String outputId, Object... results) {
            if (outputId.equals("mine")) asked.add("mine");
            else super.loadCraftingRecipes(outputId, results);
        }

        @Override
        public void loadCraftingRecipes(ItemStack result) {
            asked.add(result.getItem());
        }
    }

    private static final class Shapeless extends ShapelessRecipeHandler {
        final List<Object> asked = new ArrayList<>();

        @Override
        public void loadCraftingRecipes(ItemStack result) {
            asked.add(result.getItem());
        }
    }

    @Test
    void aLookupReachesTheItemFormOfAModsCraftingHandler() {
        Shaped shaped = new Shaped();
        shaped.loadCraftingRecipes("mine");
        shaped.loadCraftingRecipes("item", new ItemStack(Items.coal));
        assertEquals(List.of("mine", Items.coal), shaped.asked);
        Shapeless shapeless = new Shapeless();
        shapeless.loadCraftingRecipes("item", new ItemStack(Items.coal));
        assertEquals(List.of(Items.coal), shapeless.asked);
    }

    @Test
    void theGamesOwnRecipesStayTheViewers() {
        ShapedRecipeHandler shaped = new ShapedRecipeHandler();
        shaped.loadCraftingRecipes("crafting");
        shaped.loadCraftingRecipes("item", new ItemStack(Items.stick));
        assertEquals(0, shaped.numRecipes());
    }

    /** A viewer with one item in its list, at 100, 50. */
    private static final class Viewer implements NeiViewer {
        boolean on = true;

        @Override
        public String searchText() {
            return "";
        }

        @Override
        public void searchText(String text) {
        }

        @Override
        public boolean searchFocused() {
            return false;
        }

        @Override
        public boolean overList(int x, int y) {
            return x >= 100;
        }

        @Override
        public net.minecraft.world.item.ItemStack listItem(int x, int y) {
            return x == 100 && y == 50 ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL) : null;
        }

        @Override
        public boolean listOn() {
            return on;
        }

        @Override
        public boolean open(List<TemplateRecipeHandler> handlers, String vanilla, boolean probe) {
            return false;
        }

        @Override
        public void refreshHidden() {
        }
    }

    @Test
    void neiIsThereWithTheViewer() {
        assertTrue(NEIClientConfig.isHidden());
        assertFalse(NEIClientConfig.isEnabled());
        Viewer viewer = new Viewer();
        NeiBridge.viewer = viewer;
        assertFalse(NEIClientConfig.isHidden());
        assertFalse(LayoutManager.isHidden());
        assertTrue(NEIClientConfig.isEnabled());
        viewer.on = false;
        assertTrue(NEIClientConfig.isHidden());
        assertTrue(LayoutManager.isHidden());
        assertTrue(NEIClientConfig.isEnabled());
    }

    @Test
    void theItemUnderTheMouseIsTheViewers() {
        assertNull(LayoutManager.itemPanel.getSlotMouseOver(100, 50));
        Viewer viewer = new Viewer();
        NeiBridge.viewer = viewer;
        ItemPanel.items.add(new ItemStack(Items.stick));
        ItemPanel.items.add(new ItemStack(Items.coal));
        var slot = LayoutManager.itemPanel.getSlotMouseOver(100, 50);
        assertNotNull(slot);
        assertEquals(Items.coal, slot.item.getItem());
        assertEquals(1, slot.slotIndex);
        assertNull(LayoutManager.itemPanel.getSlotMouseOver(101, 50));
        assertEquals(Items.coal, LayoutManager.instance().getStackUnderMouse(null, 100, 50).getItem());
        viewer.on = false;
        assertNull(LayoutManager.instance().getStackUnderMouse(null, 100, 50));
    }
}
