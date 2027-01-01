package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A grid that keeps its stacks elsewhere and answers only slot by slot, as mods before 1.20.2 wrote them. */
class OwnGrids1201Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** Three wide, two high; the last slot is one the class knows nothing of. */
    private static final class Elsewhere extends TransientCraftingContainer {
        private final ItemStack[] kept = {ItemStack.EMPTY, new ItemStack(Items.STICK), ItemStack.EMPTY, ItemStack.EMPTY, new ItemStack(Items.COAL, 3), null};

        Elsewhere() {
            super(null, 3, 2);
        }

        @Override
        public ItemStack getItem(int slot) {
            return kept[slot];
        }
    }

    @Test
    void theSlotsMakeTheRecipesInput() {
        Elsewhere grid = new Elsewhere();
        assertTrue(grid.getItems().stream().allMatch(ItemStack::isEmpty), "the game's own list knows nothing of the slots");
        List<ItemStack> items = OwnGrids1201.items(grid);
        assertEquals(6, items.size());
        CraftingInput input = CraftingInput.of(3, 2, items);
        assertEquals(1, input.width());
        assertEquals(2, input.height());
        assertTrue(input.getItem(0).is(Items.STICK));
        assertEquals(3, input.getItem(1).getCount());
    }

    @Test
    void theGamesGridAndNativeClassesKeepTheirList() {
        assertFalse(OwnGrids1201.askedBySlot(new TransientCraftingContainer(null, 3, 3)));
        assertFalse(OwnGrids1201.askedBySlot(new Elsewhere()));
    }
}
