package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's table hands a recipe the filled part of the grid; a recipe of 1.20.1 and older sees the grid. */
class WholeGrid1201Test {
    @BeforeAll
    static void game() throws Exception {
        GameForTests.boot();
    }

    /** What the mixin makes of the game's class. */
    private static final class Cut extends CraftingInput implements CutGrid1201 {
        private int width, height, left, top;
        private BridgeHelpers.GridContainer shown;

        Cut(CraftingInput.Positioned of, int width, int height) {
            super(of.input().width(), of.input().height(), of.input().items());
            legacyconnector$cutFrom(width, height, of.left(), of.top());
        }

        @Override
        public int legacyconnector$gridWidth() {
            return width;
        }

        @Override
        public int legacyconnector$gridHeight() {
            return height;
        }

        @Override
        public int legacyconnector$left() {
            return left;
        }

        @Override
        public int legacyconnector$top() {
            return top;
        }

        @Override
        public void legacyconnector$cutFrom(int width, int height, int left, int top) {
            this.width = width;
            this.height = height;
            this.left = left;
            this.top = top;
        }

        @Override
        public BridgeHelpers.GridContainer legacyconnector$shown() {
            return shown;
        }

        @Override
        public void legacyconnector$shown(BridgeHelpers.GridContainer container) {
            shown = container;
        }
    }

    private static Cut table(int width, int height, Object... slotAndItem) {
        List<ItemStack> items = new ArrayList<>(NonNullList.withSize(width * height, ItemStack.EMPTY));
        for (int i = 0; i < slotAndItem.length; i += 2) items.set((Integer) slotAndItem[i], new ItemStack((Item) slotAndItem[i + 1]));
        return new Cut(CraftingInput.ofPositioned(width, height, items), width, height);
    }

    /** A 3x3 shape with a tool in the first corner, a plate in the middle and nothing else, compared slot by slot. */
    private static boolean strict(CraftingContainer grid) {
        if (grid.getWidth() != 3 || grid.getHeight() != 3) return false;
        for (int i = 0; i < 9; i++) {
            Item wanted = i == 0 ? Items.SHEARS : i == 4 ? Items.IRON_INGOT : Items.AIR;
            if (!grid.getItem(i).is(wanted)) return false;
        }
        return true;
    }

    @Test
    void aShapeWithEmptyEdgesMatchesInItsPlaceOnly() {
        Cut input = table(3, 3, 0, Items.SHEARS, 4, Items.IRON_INGOT);
        assertEquals(2, input.width());
        assertTrue(strict(RoundCompat.craftingContainer(input)));
        assertFalse(strict(RoundCompat.craftingContainer(table(3, 3, 4, Items.SHEARS, 8, Items.IRON_INGOT))));
    }

    @Test
    void everySlotIsWhereItWasInAnyGrid() {
        var grid = RoundCompat.craftingContainer(table(5, 4, 7, Items.SHEARS, 13, Items.IRON_INGOT));
        assertEquals(20, grid.getContainerSize());
        assertEquals(5, grid.getWidth());
        assertEquals(4, grid.getHeight());
        for (int i = 0; i < 20; i++) assertSame(i == 7 ? Items.SHEARS : i == 13 ? Items.IRON_INGOT : Items.AIR, grid.getItem(i).getItem(), "slot " + i);
    }

    /** A lookup asks every recipe of a hosted mod with the same input. */
    @Test
    void allRecipesAreShownOneContainer() {
        Cut input = table(3, 3, 4, Items.SHEARS);
        var shown = BridgeHelpers.container(input);
        shown.setItem(0, new ItemStack(Items.STONE));
        shown.setItem(4, ItemStack.EMPTY);
        assertSame(shown, BridgeHelpers.container(input));
        assertTrue(shown.getItem(0).isEmpty());
        assertSame(Items.SHEARS, shown.getItem(4).getItem());
    }

    /** A recipe that empties a slot and asks for another recipe with its container: that one sees the slot empty, as with the one container of 1.20.1. */
    @Test
    void aRecipeAskedByAnotherSeesWhatThatOneWrote() {
        Cut input = table(3, 3, 0, Items.SHEARS, 4, Items.IRON_INGOT);
        var outer = BridgeHelpers.container(input);
        outer.setItem(0, ItemStack.EMPTY);
        var asked = BridgeHelpers.input(outer);
        assertEquals(1, ((CraftingInput) asked).ingredientCount());
        assertSame(outer, BridgeHelpers.container(asked));
        assertTrue(outer.getItem(0).isEmpty(), "the first recipe's own writing stays");
        BridgeHelpers.container(asked).setItem(4, new ItemStack(Items.GOLD_INGOT));
        assertSame(Items.GOLD_INGOT, outer.getItem(4).getItem(), "what the second one writes is seen by the first, as in the table's own container");
        outer.setItem(0, input.getItem(0));
        outer.setItem(4, input.getItem(3)); // the last of the 2x2 the input was cut to
        assertSame(input, BridgeHelpers.input(outer), "put back: the input it was given");
        assertSame(outer, BridgeHelpers.container(BridgeHelpers.input(outer)));
        outer.setItem(8, new ItemStack(Items.STONE));
        assertTrue(BridgeHelpers.container(input).getItem(8).isEmpty(), "the next recipe of the lookup sees none of it");
    }

    @Test
    @org.junit.jupiter.api.Timeout(20)
    void anotherThreadHasItsOwnContainer() throws Exception {
        Cut input = table(3, 3, 0, Items.SHEARS);
        var here = BridgeHelpers.container(input);
        var there = new Container[1];
        Thread other = new Thread(() -> {
            there[0] = BridgeHelpers.container(input);
            there[0].setItem(0, ItemStack.EMPTY);
        });
        other.start();
        other.join(15_000);
        assertFalse(there[0] == null || there[0] == here);
        assertSame(Items.SHEARS, here.getItem(0).getItem());
        assertSame(here, BridgeHelpers.container(input));
    }

    /** The player's own grid, the shape in each corner of it. */
    @Test
    void theTwoByTwoGridIsWholeToo() {
        for (int slot = 0; slot < 4; slot++) {
            var grid = RoundCompat.craftingContainer(table(2, 2, slot, Items.SHEARS));
            assertEquals(4, grid.getContainerSize());
            assertEquals(2, grid.getWidth());
            assertSame(Items.SHEARS, grid.getItem(slot).getItem());
        }
    }

    /** What a mod's override passes on to the game's own recipe is the input the game gave. */
    @Test
    void theGameGetsItsInputBack() {
        Cut input = table(3, 3, 4, Items.SHEARS);
        assertSame(input, RoundCompat.craftInput(RoundCompat.craftingContainer(input)));
        var whole = RecipeCompat.wholeInput(BridgeHelpers.container(input));
        assertEquals(9, whole.size());
        assertSame(Items.SHEARS, whole.getItem(4).getItem());
    }

    @Test
    void theTableReadsTheLeftoversOfItsPart() {
        OldRemainders1201 recipe = (Container grid) -> {
            var left = NonNullList.withSize(grid.getContainerSize(), ItemStack.EMPTY);
            for (int i = 0; i < left.size(); i++) if (grid.getItem(i).is(Items.SHEARS)) left.set(i, new ItemStack(Items.SHEARS));
            return left;
        };
        var left = RecipeCompat.remainders(recipe, table(3, 3, 5, Items.SHEARS, 7, Items.IRON_INGOT));
        assertEquals(4, left.size());
        assertSame(Items.SHEARS, left.get(1).getItem());
        assertTrue(left.get(0).isEmpty() && left.get(2).isEmpty() && left.get(3).isEmpty());
    }

    /** A mod's own container is asked and answered whole. */
    @Test
    void aModsContainerIsAnsweredWhole() {
        var items = NonNullList.withSize(9, ItemStack.EMPTY);
        items.set(4, new ItemStack(Items.SHEARS));
        var grid = new net.minecraft.world.inventory.TransientCraftingContainer(null, 3, 3, items);
        OldRemainders1201 recipe = asked -> {
            assertSame(grid, asked);
            var left = NonNullList.withSize(9, ItemStack.EMPTY);
            left.set(8, new ItemStack(Items.BOWL));
            return left;
        };
        var left = RecipeCompat.remainders(recipe, BridgeHelpers.input(grid));
        assertEquals(9, left.size());
        assertSame(Items.BOWL, left.get(8).getItem());
    }

    /** A lookup asks each recipe of each hosted mod: what every one of them would make was made thousands of times for one craft. */
    @Test
    void askingOneMoreRecipeMakesNothing() {
        Cut input = table(3, 3, 0, Items.SHEARS, 4, Items.IRON_INGOT);
        ask(input, 20_000); // what the first questions load and make is not counted
        var thread = (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();
        long before = thread.getCurrentThreadAllocatedBytes();
        ask(input, 20_000);
        long made = thread.getCurrentThreadAllocatedBytes() - before;
        assertTrue(made < 20_000 * 8L, made + " bytes for 20000 recipes");
    }

    private static void ask(Cut input, int recipes) {
        for (int i = 0; i < recipes; i++) {
            Container grid = BridgeHelpers.container(input);
            if (grid.getContainerSize() != 9 || BridgeHelpers.input(grid) != input) throw new AssertionError("recipe " + i);
        }
    }
}
