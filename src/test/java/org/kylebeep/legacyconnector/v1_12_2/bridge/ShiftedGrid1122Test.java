package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A shaped recipe registered in code with an empty column at its edge ("II ", " I "): 1.12.2 kept it, so the shape has no room to move to the right, while
 * the copy in the present game's recipe manager is cut to 2x2 and fits anywhere. {@code CraftingManager.findMatchingResult} answers as 1.12.2.
 */
class ShiftedGrid1122Test {
    private static final ResourceLocation NAME = new ResourceLocation("shape", "copy");

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void takeAway() {
        if (Registries1122.RECIPES.getValue(NAME) != null) Registries1122.RECIPES.remove(NAME);
    }

    private static World world(IRecipe recipe) throws ReflectiveOperationException {
        if (recipe != null) {
            recipe.setRegistryName(NAME);
            Registries1122.RECIPES.register(recipe);
        }
        BlocksLevel level = BlocksLevel.of(Map.of());
        level.recipes = new RecipeManager(RegistryAccess.EMPTY);
        var pattern = ShapedRecipePattern.of(Map.of('I', Ingredient.of(net.minecraft.world.item.Items.IRON_INGOT)), "II ", " I ");
        assertEquals(2, pattern.width());
        level.recipes.replaceRecipes(List.of(new RecipeHolder<>(net.minecraft.resources.ResourceLocation.parse("shape:copy_code"),
                new ShapedRecipe("", CraftingBookCategory.MISC, pattern, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 2)))));
        return WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
    }

    private static InventoryCrafting grid(int... slots) {
        var grid = new InventoryCrafting(null, 3, 3);
        for (int slot : slots) grid.mcc$fill(slot, new ItemStack(Items.IRON_INGOT));
        return grid;
    }

    private static boolean makes(World world, int... slots) {
        return !CraftingManager.findMatchingResult(grid(slots), world).isEmpty();
    }

    private static void asRegistered(World world) {
        assertTrue(makes(world, 0, 1, 4), "in its place");
        assertTrue(makes(world, 3, 4, 7), "one row down there is room");
        assertTrue(makes(world, 1, 2, 4), "mirrored");
        assertFalse(makes(world, 1, 2, 5), "one column to the right there is none");
        assertNull(Crafting1122.modernRemaining(grid(1, 2, 5), world));
    }

    @Test
    void aShapedRecipeKeepsItsEmptyColumn() throws ReflectiveOperationException {
        ItemStack i = new ItemStack(Items.IRON_INGOT), none = ItemStack.EMPTY;
        asRegistered(world(new ShapedRecipes(3, 2, new ItemStack[] {i, i, none, none, i, none}, new ItemStack(Items.DIAMOND, 2))));
    }

    @Test
    void anOreRecipeToo() throws ReflectiveOperationException {
        asRegistered(world(new ShapedOreRecipe(NAME, new ItemStack(Items.DIAMOND, 2), "II ", " I ", 'I', Items.IRON_INGOT)));
    }

    /** A recipe only the present game has (its own, a data pack's) keeps its rule. */
    @Test
    void aRecipeOfTheGameFitsAnywhere() throws ReflectiveOperationException {
        World world = world(null);
        assertTrue(makes(world, 0, 1, 4));
        assertTrue(makes(world, 1, 2, 5));
        assertNotNull(Crafting1122.modernRemaining(grid(1, 2, 5), world));
    }
}
