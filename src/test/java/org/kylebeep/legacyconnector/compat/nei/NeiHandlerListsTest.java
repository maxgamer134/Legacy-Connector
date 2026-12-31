package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.api.API;
import legacyconnector.v1_7_10.codechicken.nei.api.IOverlayHandler;
import legacyconnector.v1_7_10.codechicken.nei.api.IRecipeOverlayRenderer;
import legacyconnector.v1_7_10.codechicken.nei.recipe.FireworkRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.FuelRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.FurnaceRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiCraftingRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiUsageRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ICraftingHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IUsageHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.RecipeInfo;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** NEI's public handler lists are what the recipe viewer shows; what a lookup answers; a click is told once. */
class NeiHandlerListsTest {
    private final List<ICraftingHandler> crafting = new ArrayList<>();
    private final List<IUsageHandler> usage = new ArrayList<>();

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void emptyLists() {
        crafting.addAll(GuiCraftingRecipe.craftinghandlers);
        usage.addAll(GuiUsageRecipe.usagehandlers);
        GuiCraftingRecipe.craftinghandlers.clear();
        GuiUsageRecipe.usagehandlers.clear();
    }

    @AfterEach
    void theListsAsTheyWere() {
        GuiCraftingRecipe.craftinghandlers.clear();
        GuiUsageRecipe.usagehandlers.clear();
        GuiCraftingRecipe.craftinghandlers.addAll(crafting);
        GuiUsageRecipe.usagehandlers.addAll(usage);
        NeiBridge.viewer = null;
        NeiBridge.lookupOpener = null;
        NeiBridge.followHandlers();
        NeiBridge.takeWanted();
    }

    private static class Machine extends TemplateRecipeHandler {
        final String id;

        Machine(String id) {
            this.id = id;
        }

        @Override
        public String getRecipeName() {
            return id;
        }

        @Override
        public String getGuiTexture() {
            return id;
        }

        @Override
        public String getOverlayIdentifier() {
            return id;
        }
    }

    /** Implements the interfaces itself: coal is made from sticks, and only the handler a lookup gives knows it. */
    private static final class Own implements ICraftingHandler, IUsageHandler {
        final int recipes;
        int ticks;

        Own(int recipes) {
            this.recipes = recipes;
        }

        @Override public String getRecipeName() { return "own"; }
        @Override public int numRecipes() { return recipes; }
        @Override public void drawBackground(int recipe) { }
        @Override public void drawForeground(int recipe) { }
        @Override public List<PositionedStack> getIngredientStacks(int recipe) { return List.of(new PositionedStack(new ItemStack(Items.stick), 1, 2)); }
        @Override public List<PositionedStack> getOtherStacks(int recipe) { return List.of(); }
        @Override public PositionedStack getResultStack(int recipe) { return new PositionedStack(new ItemStack(Items.coal), 3, 4); }
        @Override public void onUpdate() { ticks++; }
        @Override public boolean hasOverlay(GuiContainer gui, Container container, int recipe) { return false; }
        @Override public IRecipeOverlayRenderer getOverlayRenderer(GuiContainer gui, int recipe) { return null; }
        @Override public IOverlayHandler getOverlayHandler(GuiContainer gui, int recipe) { return null; }
        @Override public int recipiesPerPage() { return 3; }
        @Override public List<String> handleTooltip(GuiRecipe gui, List<String> tip, int recipe) { return tip; }
        @Override public List<String> handleItemTooltip(GuiRecipe gui, ItemStack stack, List<String> tip, int recipe) { return tip; }
        @Override public boolean keyTyped(GuiRecipe gui, char c, int key, int recipe) { return false; }
        @Override public boolean mouseClicked(GuiRecipe gui, int button, int recipe) { return false; }
        @Override public ICraftingHandler getRecipeHandler(String id, Object... results) { return new Own(id.equals("item") && ((ItemStack) results[0]).getItem() == Items.coal ? 1 : 0); }
        @Override public IUsageHandler getUsageHandler(String id, Object... in) { return new Own(id.equals("item") && ((ItemStack) in[0]).getItem() == Items.stick ? 1 : 0); }
    }

    private static final class Viewer implements NeiViewer {
        int told;

        @Override public String searchText() { return ""; }
        @Override public void searchText(String text) { }
        @Override public boolean searchFocused() { return false; }
        @Override public boolean overList(int x, int y) { return false; }
        @Override public boolean open(List<TemplateRecipeHandler> handlers, String vanilla, boolean probe) { return false; }
        @Override public void refreshHidden() { }
        @Override public void refreshHandlers() { told++; }
    }

    @Test
    void theApiPutsHandlersIntoThePublicLists() {
        Machine first = new Machine("a");
        API.registerRecipeHandler(first);
        API.registerRecipeHandler(new Machine("a"));
        API.registerUsageHandler(first);
        assertEquals(List.of(first), GuiCraftingRecipe.craftinghandlers);
        assertEquals(List.of(first), GuiUsageRecipe.usagehandlers);
        assertEquals(List.of(first), NeiBridge.templateHandlers());
    }

    @Test
    void aHandlerTakenOutOfTheListLeavesTheViewer() {
        Machine machine = new Machine("a");
        API.registerRecipeHandler(machine);
        API.registerUsageHandler(machine);
        Viewer viewer = new Viewer();
        NeiBridge.viewer = viewer;
        NeiBridge.followHandlers();
        assertEquals(1, viewer.told);
        NeiBridge.followHandlers();
        assertEquals(1, viewer.told, "nothing changed");
        assertEquals(Set.of(NeiBridge.keyName(machine)), NeiBridge.handlerKeys());
        GuiCraftingRecipe.craftinghandlers.remove(machine);
        GuiUsageRecipe.usagehandlers.remove(machine);
        NeiBridge.followHandlers();
        assertEquals(2, viewer.told);
        assertEquals(Set.of(), NeiBridge.handlerKeys());
        GuiCraftingRecipe.craftinghandlers = new ArrayList<>(List.of(machine)); // a mod may put its own list there
        NeiBridge.followHandlers();
        assertEquals(3, viewer.told);
        assertEquals(1, NeiBridge.handlerKeys().size());
    }

    @Test
    void handlersOfOneClassWithDifferentRecipesAreAllShown() {
        GuiCraftingRecipe.craftinghandlers.add(new Machine("a"));
        GuiCraftingRecipe.craftinghandlers.add(new Machine("b"));
        GuiCraftingRecipe.craftinghandlers.add(new Machine("b"));
        assertEquals(2, NeiBridge.templateHandlers().size());
        assertEquals(2, NeiBridge.handlerKeys().size());
    }

    @Test
    void aHandlerThatIsNoTemplateIsShownToo() {
        Own own = new Own(0);
        API.registerRecipeHandler(own);
        API.registerUsageHandler(own);
        List<TemplateRecipeHandler> shown = NeiBridge.templateHandlers();
        assertEquals(1, shown.size());
        assertEquals("own", shown.get(0).getRecipeName());
        assertEquals(Own.class.getName(), NeiBridge.keyName(shown.get(0)));
        assertSame(shown.get(0), NeiBridge.templateHandlers().get(0));
        var made = assertInstanceOf(TemplateRecipeHandler.class, shown.get(0).getRecipeHandler("item", new ItemStack(Items.coal)));
        assertEquals(1, made.numRecipes());
        assertSame(Items.coal, made.getResultStack(0).item.getItem());
        assertSame(Items.stick, made.getIngredientStacks(0).get(0).item.getItem());
        assertEquals(3, made.recipiesPerPage());
        assertEquals(0, shown.get(0).getRecipeHandler("item", new ItemStack(Items.stick)).numRecipes());
        assertEquals(1, shown.get(0).getUsageHandler("item", new ItemStack(Items.stick)).numRecipes());
        made.cycleticks = 5;
        made.drawBackground(0);
        made.cycleticks = 8;
        made.drawBackground(0);
        assertEquals(3, ((Own) ((PlainHandler) made).shown()).ticks);
    }

    @Test
    void aHandlerOnlyForUsesIsNotAskedForRecipes() {
        Own own = new Own(0);
        API.registerUsageHandler(own);
        TemplateRecipeHandler shown = NeiBridge.templateHandlers().get(0);
        assertEquals(List.of(), NeiBridge.recipes(shown));
        assertTrue(NeiHandlers.onlyForUses(shown));
        API.registerRecipeHandler(own);
        assertFalse(NeiHandlers.onlyForUses(NeiBridge.templateHandlers().get(0)));
    }

    @Test
    void neisOwnHandlersAreInTheListsButGetNoCategory() {
        RecipeInfo.mcc$load();
        List<String> names = new ArrayList<>();
        for (ICraftingHandler h : GuiCraftingRecipe.craftinghandlers) names.add(h.getClass().getSimpleName());
        assertEquals(List.of("ShapedRecipeHandler", "ShapelessRecipeHandler", "FireworkRecipeHandler", "FurnaceRecipeHandler", "BrewingRecipeHandler",
                "FuelRecipeHandler", "ProfilerRecipeHandler"), names);
        assertEquals(7, GuiUsageRecipe.usagehandlers.size());
        assertEquals(List.of(), NeiBridge.templateHandlers());
        assertEquals("Fuel", new FuelRecipeHandler().getRecipeName());
        GuiCraftingRecipe.craftinghandlers.add(new FurnaceRecipeHandler() { });
        assertEquals(1, NeiBridge.templateHandlers().size(), "a mod's handler that extends one of them is the mod's");
    }

    @Test
    void theFireworkPageHasNeisRecipes() {
        FireworkRecipeHandler fireworks = new FireworkRecipeHandler();
        assertEquals(19, fireworks.mfireworks.size());
        fireworks.loadCraftingRecipes(new ItemStack(Items.fireworks));
        assertEquals(3, fireworks.numRecipes());
        assertSame(Items.fireworks, fireworks.getResultStack(0).item.getItem());
    }

    @Test
    void aLookupSaysWhetherThereIsAnything() {
        List<Object> opened = new ArrayList<>();
        NeiBridge.lookupOpener = (uses, what) -> {
            if (!(what instanceof net.minecraft.world.item.ItemStack s) || !s.is(net.minecraft.world.item.Items.COAL)) return false;
            if (!NeiBridge.asking()) opened.add(uses);
            return true;
        };
        assertFalse(GuiCraftingRecipe.openRecipeGui("item", new ItemStack(Items.stick)));
        assertFalse(NeiBridge.<Boolean>probing(() -> GuiCraftingRecipe.openRecipeGui("item", new ItemStack(Items.stick))));
        assertEquals(null, NeiBridge.takeWanted());
        assertTrue(NeiBridge.<Boolean>probing(() -> GuiUsageRecipe.openRecipeGui("item", new ItemStack(Items.coal))));
        assertEquals(List.of(), opened);
        NeiBridge.takeWanted().run();
        assertEquals(List.of(true), opened);
        assertTrue(GuiCraftingRecipe.openRecipeGui("item", new ItemStack(Items.coal)));
        assertEquals(List.of(true, false), opened);
    }

    @Test
    void aClickIsToldOnce() {
        List<Object> opened = new ArrayList<>();
        NeiBridge.lookupOpener = (uses, what) -> {
            if (!NeiBridge.asking()) opened.add(uses);
            return true;
        };
        int[] heard = {0};
        java.util.function.Supplier<Boolean> click = () -> {
            heard[0]++;
            return GuiCraftingRecipe.openRecipeGui("item", new ItemStack(Items.coal));
        };
        Object page = new Object();
        assertTrue(PressedOnce.send(page, 0, true, click));
        assertEquals(1, heard[0]);
        assertEquals(List.of(), opened);
        assertTrue(PressedOnce.send(page, 0, false, click));
        assertEquals(1, heard[0]);
        assertEquals(List.of(false), opened);
        assertTrue(PressedOnce.send(page, 0, false, click), "a viewer that does not ask first");
        assertEquals(2, heard[0]);
        assertEquals(2, opened.size());
        PressedOnce.send(page, 0, true, click);
        PressedOnce.send(page, 1, false, click);
        assertEquals(4, heard[0], "another button is another click");
    }
}
