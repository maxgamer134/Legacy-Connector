package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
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

/** Cloth armour of a mod is dyed by 1.7.10's recipe, with that version's dye colours. */
class ArmorDye1710Test {
    private static OpenItemRegistry items;
    private static Item tunic;
    private static ItemArmor legacy;

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        TestComponents.bindLegacyMeta();
        items = OpenItemRegistry.open();
        legacy = new ItemArmor(ItemArmor.ArmorMaterial.CLOTH, 0, 1) {};
        tunic = new LegacyItemAdapter(legacy, 0, new Item.Properties());
    }

    @AfterAll
    static void close() throws Exception {
        if (items != null) items.restore();
    }

    private static CraftingInput grid(ItemStack... stacks) {
        return CraftingInput.of(stacks.length, 1, List.of(stacks));
    }

    @Test
    void theTunicTakesTheDye() {
        var recipe = new ArmorDye1710(CraftingBookCategory.MISC);
        var input = grid(new ItemStack(tunic), new ItemStack(Items.RED_DYE));
        assertTrue(recipe.matches(input, null));
        ItemStack out = recipe.assemble(input, null);
        assertEquals(tunic, out.getItem());
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(out);
        assertTrue(legacy.hasColor(view));
        assertEquals(153, legacy.getColor(view) >> 16 & 255, 1, "0.6 of 255, 1.7.10's red");
        assertFalse(legacy.hasColor(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(input.getItem(0))), "the stack in the grid stays as it is");
        assertFalse(recipe.matches(grid(new ItemStack(Items.LEATHER_CHESTPLATE), new ItemStack(Items.RED_DYE)), null), "the game's own recipe has it");
        assertFalse(recipe.matches(grid(new ItemStack(tunic), new ItemStack(Items.STICK)), null));
    }
}
