package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.recipe.PlacedInput;

/** A Beta mod's own recipe class is asked with the grid the player filled: four slots by hand, nine at a table, each item in its slot. */
class CustomRecipeGridB173Test {
    @BeforeAll static void bootstrap() throws Exception {NativeStackComponentsB173Test.bootstrap();}

    private static void onlyIn(int slot, int size, int width, CraftingInput input) {
        var grid = CustomRecipeB173.grid(input);
        assertNotNull(grid);
        assertEquals(size, grid.stacks.length);
        assertEquals(width, grid.width);
        for (int i = 0; i < size; i++) assertEquals(i == slot, grid.stacks[i] != null, "slot " + i);
    }

    @Test void theItemLiesInItsSlotOfTheTable() {
        onlyIn(5, 9, 3, PlacedInput.of(3, 3, 5, Items.STICK));
    }

    @Test void byHandTheGridHasFourSlots() {
        onlyIn(3, 4, 2, PlacedInput.of(2, 2, 3, Items.STICK));
    }

    @Test void anInputOfAnUnknownPlaceIsShownInTheCorner() {
        onlyIn(0, 9, 3, CraftingInput.of(1, 1, List.of(new ItemStack(Items.STICK))));
    }
}
