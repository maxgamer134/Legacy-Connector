package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.FurnaceRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's recipe tables held vanilla's recipes from their constructors on, so a mod that reads the private field finds what the getter answers. */
class RecipeFields1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Test
    void theRecipeListFieldHoldsTheVanillaRecipes() throws ReflectiveOperationException {
        var manager = new CraftingManager();
        var list = (List<?>) field(CraftingManager.class, "recipes").get(manager);
        assertTrue(list.stream().anyMatch(r -> ((IRecipe) r).getRecipeOutput().getItem() == Items.bow), "the bow's recipe");
        assertSame(list, manager.getRecipeList());
    }

    @Test
    void theSmeltingFieldsToo() throws ReflectiveOperationException {
        assertFalse(((Map<?, ?>) field(FurnaceRecipes.class, "smeltingList").get(new FurnaceRecipes())).isEmpty());
        assertFalse(((Map<?, ?>) field(FurnaceRecipes.class, "experienceList").get(new FurnaceRecipes())).isEmpty());
    }

    /** What the layer itself asks for costs no reading of the game's recipes. */
    @Test
    void nobodyAskedNothingRead() throws ReflectiveOperationException {
        var manager = new CraftingManager();
        assertTrue(manager.mcc$snapshot().isEmpty());
        manager.mcc$track(new legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes(new ItemStack(Items.bow), List.of(new ItemStack(Items.stick))));
        manager.mcc$syncSwappedList();
        assertEquals(1, manager.mcc$snapshot().size());
        Object list = field(CraftingManager.class, "withVanilla").get(manager);
        assertTrue((Boolean) field(list.getClass(), "unread").get(list));
    }

    /** A mod reads the field, writes a list of its own without one recipe into it: that is the list, and the recipe is gone. */
    @Test
    void aListAModPutsIntoTheFieldIsTheList() throws ReflectiveOperationException {
        var manager = new CraftingManager();
        var recipes = field(CraftingManager.class, "recipes");
        List<Object> own = new ArrayList<>((List<?>) recipes.get(manager));
        Object bow = own.stream().filter(r -> ((IRecipe) r).getRecipeOutput().getItem() == Items.bow).findFirst().orElseThrow();
        own.remove(bow);
        List<Object> before = List.copyOf(own);
        @SuppressWarnings("unchecked") var removed = (Set<Object>) field(VanillaRecipes1710.class, "REMOVED").get(null);
        Set<Object> was = Set.copyOf(removed);
        try {
            recipes.set(manager, own);
            assertSame(own, manager.getRecipeList());
            assertEquals(before, own, "nothing added, nothing twice");
            assertTrue(manager.mcc$snapshot().isEmpty(), "vanilla's are no mod's recipes");
            assertEquals(was.size() + 1, removed.size());
        } finally {
            removed.retainAll(was);
        }
    }
}
