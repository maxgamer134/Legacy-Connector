package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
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
 * A shaped recipe with an empty column or row at its edge ("II ", " I "): 1.7.10 kept it, so the shape has no room to move in the grid, while the copy
 * in the present game's recipe manager is cut to 2x2 and fits anywhere. {@code CraftingManager.findMatchingRecipe} answers as 1.7.10.
 */
class ShiftedGrid1710Test {
    private static final ResourceLocation ID = ResourceLocation.parse("shape:copy");
    private IRecipe added;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void takeAway() throws ReflectiveOperationException {
        CraftingManager.getInstance().getRecipeList().remove(added);
        ids(Map.of());
    }

    private static void ids(Map<Object, ResourceLocation> ids) throws ReflectiveOperationException {
        set("idOf", ids);
        set("bridgedIds", Set.copyOf(ids.values()));
    }

    private static void set(String field, Object value) throws ReflectiveOperationException {
        var f = RecipeBridge.class.getDeclaredField(field);
        f.setAccessible(true);
        f.set(null, value);
    }

    /** The recipe in the old list, its cut copy in the game's manager. */
    private World world(IRecipe recipe) throws ReflectiveOperationException {
        added = recipe;
        CraftingManager.getInstance().getRecipeList().add(recipe);
        ids(Map.of(recipe, ID));
        return world();
    }

    private static World world() throws ReflectiveOperationException {
        BlocksLevel level = BlocksLevel.of(Map.of());
        level.recipes = new RecipeManager(RegistryAccess.EMPTY);
        var pattern = ShapedRecipePattern.of(Map.of('I', Ingredient.of(net.minecraft.world.item.Items.IRON_INGOT)), "II ", " I ");
        assertEquals(2, pattern.width());
        level.recipes.replaceRecipes(List.of(new RecipeHolder<>(ID,
                new ShapedRecipe("", CraftingBookCategory.MISC, pattern, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 2)))));
        return World.mcc$wrap(level);
    }

    private static ItemStack craft(World world, int... slots) {
        var grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        }, 3, 3);
        for (int slot : slots) grid.setInventorySlotContents(slot, new ItemStack(Items.iron_ingot));
        return CraftingManager.getInstance().findMatchingRecipe(grid, world);
    }

    private static void asRegistered(World world) {
        assertNotNull(craft(world, 0, 1, 4), "in its place");
        assertNotNull(craft(world, 3, 4, 7), "one row down there is room");
        assertNotNull(craft(world, 1, 2, 4), "mirrored");
        assertNull(craft(world, 1, 2, 5), "one column to the right there is none");
    }

    @Test
    void aShapedRecipeKeepsItsEmptyColumn() throws ReflectiveOperationException {
        ItemStack i = new ItemStack(Items.iron_ingot);
        asRegistered(world(new legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes(3, 2, new ItemStack[] {i, i, null, null, i, null}, new ItemStack(Items.diamond, 2))));
    }

    @Test
    void anOreRecipeToo() throws ReflectiveOperationException {
        asRegistered(world(new ShapedOreRecipe(new ItemStack(Items.diamond, 2), "II ", " I ", 'I', Items.iron_ingot)));
    }

    /** 1.7.10 walked the very list: a recipe a mod takes out is gone at once, whatever the game holds until its data packs load again. */
    @Test
    void aRecipeTakenOutOfTheListCraftsNoMore() throws ReflectiveOperationException {
        World world = world(new ShapedOreRecipe(new ItemStack(Items.diamond, 2), "II", " I", 'I', Items.iron_ingot));
        assertNotNull(craft(world, 0, 1, 4));
        CraftingManager.getInstance().getRecipeList().remove(added);
        assertNull(craft(world, 0, 1, 4));
    }

    /** The same for one of the game's own recipes. */
    @Test
    void aVanillaRecipeTakenOutOfTheListCraftsNoMore() throws ReflectiveOperationException {
        World world = world();
        assertNotNull(craft(world, 0, 1, 4));
        var f = VanillaRecipes1710.class.getDeclaredField("REMOVED");
        f.setAccessible(true);
        @SuppressWarnings("unchecked") var removed = (Set<ResourceLocation>) f.get(null);
        removed.add(ID);
        try {
            assertNull(craft(world, 0, 1, 4));
        } finally {
            removed.remove(ID);
        }
    }

    /** A recipe only the present game has (its own, a data pack's) keeps its rule. */
    @Test
    void aRecipeOfTheGameFitsAnywhere() throws ReflectiveOperationException {
        World world = world();
        assertNotNull(craft(world, 0, 1, 4));
        assertNotNull(craft(world, 1, 2, 5));
    }
}
