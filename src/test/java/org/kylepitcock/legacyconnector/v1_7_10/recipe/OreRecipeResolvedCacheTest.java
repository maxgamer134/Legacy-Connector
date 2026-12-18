package org.kylepitcock.legacyconnector.v1_7_10.recipe;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Ore recipes keep their resolved ore lists for matching while the ore dictionary is unchanged (a crafting table that matches every
 * recipe on each grid change froze the game for seconds), and resolve them again once a stack is registered under one of their names.
 */
class OreRecipeResolvedCacheTest {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylepitcock.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static InventoryCrafting gridWith(ItemStack first) {
        InventoryCrafting grid = new InventoryCrafting(null, 3, 3);
        grid.setInventorySlotContents(0, first);
        return grid;
    }

    @Test
    void shapedRecipeSeesALaterRegistration() {
        var recipe = new ShapedOreRecipe(new ItemStack(Items.coal), "G", 'G', "mccCacheTestShaped");
        InventoryCrafting grid = gridWith(new ItemStack(Items.emerald));
        assertFalse(recipe.matches(grid, null));
        assertFalse(recipe.matches(grid, null), "the kept lists give the same answer");
        long before = OreDictionary.mcc$stamp();
        OreDictionary.registerOre("mccCacheTestShaped", new ItemStack(Items.emerald));
        assertTrue(OreDictionary.mcc$stamp() != before, "a registration changes the stamp");
        assertTrue(recipe.matches(grid, null), "the lists are resolved again after a registration");
        assertNotSame(recipe.getInput()[0], recipe.getInput()[0], "getInput still hands out its own lists");
    }

    @Test
    void shapelessRecipeSeesALaterRegistrationAndKeepsItsLists() {
        var recipe = new ShapelessOreRecipe(new ItemStack(Items.coal), "mccCacheTestShapeless");
        InventoryCrafting grid = gridWith(new ItemStack(Items.emerald));
        assertFalse(recipe.matches(grid, null));
        OreDictionary.registerOre("mccCacheTestShapeless", new ItemStack(Items.emerald));
        assertTrue(recipe.matches(grid, null));
        assertTrue(recipe.matches(grid, null), "matching does not use up the kept ingredient list");
    }
}
