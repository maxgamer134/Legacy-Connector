package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers;

/** Old recipes read the menu of the grid they are given to find the player; the grid made from a recipe input must not answer null. */
class CraftingMenuOfAGrid1165Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @Test
    void aGridWithoutAWindowAnswersAMenuWithoutSlots() {
        var grid = (CraftingContainer) BridgeHelpers.container(CraftingInput.of(1, 1, List.of(ItemStack.EMPTY)));
        var menu = BlockItem1165.craftingMenu(grid);
        assertNotNull(menu);
        assertEquals(0, menu.slots.size());
    }
}
