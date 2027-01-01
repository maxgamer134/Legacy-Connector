package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A custom 1.7.10 recipe sees a crafting table's grid, not the trimmed input: some accept only 4 or 9 slots (#665). */
class CraftingGridView1710Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static CraftingInput grid(int width, int height, int... filled) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < width * height; i++) items.add(ItemStack.EMPTY);
        for (int i : filled) items.set(i, new ItemStack(i % 2 == 0 ? Items.STICK : Items.REDSTONE));
        return CraftingInput.of(width, height, items);
    }

    @Test void aTrimmedInputIsSeenInAFullGrid() {
        var input = grid(3, 3, 4, 5); // trimmed to 2x1
        assertEquals(2, input.size());
        var slots = LegacyCraftingRecipe.gridItems(input);
        assertEquals(9, slots.size());
        for (int i = 0; i < 9; i++) assertEquals(i >= 2, slots.get(i).isEmpty(), "slot " + i);
        assertSame(input.getItem(0), slots.get(0));
    }

    @Test void rowsKeepTheirPlace() {
        var slots = LegacyCraftingRecipe.gridItems(grid(2, 2, 0, 3)); // a diagonal: slot 0 and the middle of a 3x3
        for (int i = 0; i < 9; i++) assertEquals(i != 0 && i != 4, slots.get(i).isEmpty(), "slot " + i);
    }

    /** 1.7.10 asked a recipe with the table's own grid, and with four slots from the player's. */
    @Test void theInputLiesWhereItLayInItsGrid() {
        var slots = LegacyCraftingRecipe.gridItems(org.kylebeep.legacyconnector.core.recipe.PlacedInput.of(3, 3, 4, Items.STICK, 5, Items.REDSTONE));
        assertEquals(9, slots.size());
        for (int i = 0; i < 9; i++) assertEquals(i != 4 && i != 5, slots.get(i).isEmpty(), "slot " + i);
        var hands = LegacyCraftingRecipe.gridItems(org.kylebeep.legacyconnector.core.recipe.PlacedInput.of(2, 2, 3, Items.STICK));
        assertEquals(4, hands.size());
        assertSame(Items.STICK, hands.get(3).getItem());
    }

    /** A machine of today that hands over three slots in a row: no grid of an old version, shown in a 3x3 as before. */
    @Test void aGridNoOldVersionHadIsATable() {
        assertEquals(9, LegacyCraftingRecipe.gridItems(org.kylebeep.legacyconnector.core.recipe.PlacedInput.of(3, 1, 0, Items.STICK)).size());
    }

    @Test void aLargerGridKeepsItsSize() {
        assertEquals(20, LegacyCraftingRecipe.gridItems(grid(5, 4, 0, 19)).size());
    }
}
