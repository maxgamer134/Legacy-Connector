package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;

/** An item whose own {@code addCreativeItems} adds nothing is kept out of the made-up tab; one that says nothing about it is not. */
class UnlistedItems147Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
    }

    static class Hidden extends Item {
        @Override
        public void addCreativeItems(ArrayList itemList) {}
    }

    static class Listed extends Item {
        @Override
        @SuppressWarnings("unchecked")
        public void addCreativeItems(ArrayList itemList) {
            itemList.add(this);
        }
    }

    static class Plain extends Item {}

    private static IRecipe makes(ItemStack output) {
        return new ShapedRecipes(1, 1, new ItemStack[] {null}, output);
    }

    @Test
    void theRecipesSayWhichKindsAPlayerCanMake() {
        Item carpet = new Plain(), other = new Plain();
        carpet.setHasSubtypes(true);
        carpet.mcc$variants.put(0, net.minecraft.world.item.Items.WHITE_CARPET);
        carpet.mcc$variants.put(14, net.minecraft.world.item.Items.RED_CARPET);
        var made = CreativeTabBridge.craftedStacks(java.util.Arrays.asList(makes(new ItemStack(carpet, 4, 14)), makes(new ItemStack(carpet, 4, 0)),
                makes(new ItemStack(carpet, 1, 14)), makes(null), "no recipe"));
        assertEquals(java.util.List.of(0, 14), made.get(carpet).stream().map(ItemStack::getItemDamage).toList());
        assertNull(made.get(other));
    }

    @Test
    void anEmptyListingHidesTheItem() {
        assertTrue(CreativeTabBridge.listsNothing(new Hidden()));
        assertFalse(CreativeTabBridge.listsNothing(new Listed()));
        assertFalse(CreativeTabBridge.listsNothing(new Plain()));
    }

    private static class Block extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        private final Object listed;

        Block(Object listed) {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.wood);
            this.listed = listed;
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void addCreativeItems(ArrayList itemList) {
            if (listed != null) itemList.add(listed);
        }
    }

    /** A 1.2.5 block that hands the question to an item without an answer (#312): listed when a recipe makes it. */
    @Test
    void aCraftedBlockWithAnEmptyListingIsListed() {
        var made = java.util.List.of(new ItemStack(new Plain()));
        assertEquals(made, CreativeTabBridge.blockListing(new Block(null), made));
        assertEquals(java.util.List.of("own"), CreativeTabBridge.blockListing(new Block("own"), made), "the block's own list wins");
        assertTrue(CreativeTabBridge.blockListing(new Block(null), null).isEmpty(), "nobody can make it");
    }
}
