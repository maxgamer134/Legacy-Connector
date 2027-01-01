package org.kylebeep.legacyconnector.v1_12_2.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import testmod1122.Robes1122;

/** Leather armour of a mod is dyed by 1.12.2's recipe, which asks the item for its colour. */
class ArmorDye1122Test {
    private static OpenItemRegistry items;
    private static Item robe;
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemArmor legacy;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        TestComponents.bindForgeCaps1122();
        items = OpenItemRegistry.open();
        legacy = Robes1122.robe();
        robe = new Legacy1122Item(legacy, 0, new Item.Properties());
        org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.bindVariants(legacy, Map.of(0, robe)); // as its registration does
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static CraftingInput grid(ItemStack... stacks) {
        return CraftingInput.of(stacks.length, 1, List.of(stacks));
    }

    @Test
    void theRobeTakesTheDye() {
        var recipe = new ArmorDye1122(CraftingBookCategory.MISC);
        var input = grid(new ItemStack(robe), new ItemStack(Items.RED_DYE));
        assertTrue(recipe.matches(input, null));
        Robes1122.ASKED.clear();
        ItemStack out = recipe.assemble(input, null);
        assertEquals(robe, out.getItem());
        assertEquals(1, out.getCount());
        assertTrue(Robes1122.ASKED.contains("setColor"), Robes1122.ASKED.toString());
        int color = legacy.getColor(Stacks1122.view(out));
        assertTrue((color >> 16 & 255) > 150 && (color & 255) < 60, Integer.toHexString(color));
        // dyed again, with 1.12.2's blue dye: its own colour is part of the mix
        ItemStack again = recipe.assemble(grid(out, new ItemStack(Items.LAPIS_LAZULI)), null);
        int mixed = legacy.getColor(Stacks1122.view(again));
        assertTrue((mixed >> 16 & 255) > 60 && (mixed & 255) > 60, Integer.toHexString(mixed));
        assertEquals(color, legacy.getColor(Stacks1122.view(out)), "the stack in the grid stays as it is");
    }

    @Test
    void theGamesLeatherIsLeftToTheGame() {
        var recipe = new ArmorDye1122(CraftingBookCategory.MISC);
        assertFalse(recipe.matches(grid(new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.RED_DYE)), null));
        assertFalse(recipe.matches(grid(new ItemStack(robe)), null), "no dye");
        assertFalse(recipe.matches(grid(new ItemStack(robe), new ItemStack(robe), new ItemStack(Items.RED_DYE)), null));
        assertFalse(recipe.matches(grid(new ItemStack(robe), new ItemStack(Items.STICK)), null));
    }

    @Test
    void theDataPackHasTheRecipeForAModWithSuchArmour() {
        net.minecraft.core.Registry.register(net.minecraft.core.registries.BuiltInRegistries.ITEM, "lctest:robe", robe);
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        ArmorDye1122.contribute(out);
        assertEquals(1, out.size());
    }
}
