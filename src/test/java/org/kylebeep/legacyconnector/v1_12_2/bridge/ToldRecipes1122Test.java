package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The recipe the server names to a 1.12.2 mod's screen is the mod's own object. */
class ToldRecipes1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static RecipeHolder<?> running(net.minecraft.resources.ResourceLocation id) {
        return new RecipeHolder<>(id, new ShapelessRecipe("", CraftingBookCategory.MISC, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND),
                net.minecraft.core.NonNullList.of(net.minecraft.world.item.crafting.Ingredient.EMPTY,
                        net.minecraft.world.item.crafting.Ingredient.of(net.minecraft.world.item.Items.STICK))));
    }

    @Test
    void theModsRecipeIsFoundByItsRunningOne() {
        NonNullList<Ingredient> in = NonNullList.create();
        in.add(Ingredient.fromItem(Items.STICK));
        var own = new ShapelessRecipes("", new ItemStack(Items.DIAMOND), in);
        own.setRegistryName(new ResourceLocation("toldrecipes", "gem"));
        Registries1122.RECIPES.register(own);
        try {
            for (var id : RecipeViews1122.idsOf(own)) assertSame(own, RecipeViews1122.legacy(running(id)), id.toString());
        } finally {
            Registries1122.RECIPES.remove(own.getRegistryName());
        }
    }

    @Test
    void aRecipeOfADataPackHasAView() {
        assertNotNull(RecipeViews1122.legacy(running(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("toldrecipes", "pack"))));
    }
}
