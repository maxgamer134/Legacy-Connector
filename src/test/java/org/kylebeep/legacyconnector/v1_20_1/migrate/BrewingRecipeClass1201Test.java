package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.brewing.BrewingRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's {@code BrewingRecipeRegistry.addRecipe(input, ingredient, output)} made a {@code BrewingRecipe}: recipe viewers and mods look for that class and read the three back. */
class BrewingRecipeClass1201Test {
    @BeforeAll
    static void game() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theRecipeIsForgesOwnClass() {
        Ingredient input = Ingredient.of(Items.GLASS_BOTTLE), ingredient = Ingredient.of(Items.SUGAR);
        int before = LegacyBrewing.recipes().size();
        assertTrue(LegacyBrewing.addRecipe(input, ingredient, new ItemStack(Items.HONEY_BOTTLE)));
        assertEquals(before + 1, LegacyBrewing.recipes().size());
        BrewingRecipe recipe = assertInstanceOf(BrewingRecipe.class, LegacyBrewing.recipes().get(before));
        assertSame(input, recipe.getInput());
        assertSame(ingredient, recipe.getIngredient());
        assertTrue(recipe.getOutput().is(Items.HONEY_BOTTLE));
        assertTrue(recipe.getOutput(new ItemStack(Items.GLASS_BOTTLE), new ItemStack(Items.SUGAR)).is(Items.HONEY_BOTTLE));
        assertTrue(recipe.getOutput(new ItemStack(Items.GLASS_BOTTLE), new ItemStack(Items.STICK)).isEmpty());
    }
}
