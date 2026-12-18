package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1 recipes carried the id they were built with. A recipe a mod builds in code (outside a data load, held by no manager) still answers getId(),
 * and a recipe map handed to the manager with an entry under a null key no longer stops the data load.
 */
class RecipeIdTest {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static ShapelessRecipe recipe() {
        return new ShapelessRecipe("", CraftingBookCategory.MISC, new ItemStack(Items.STICK),
                net.minecraft.core.NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.OAK_PLANKS)));
    }

    @Test
    void aRecipeBuiltInCodeAnswersTheIdItWasBuiltWith() {
        ShapelessRecipe built = recipe();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("somemod", "seed_crafting");
        RecipeCompat.rememberId(built, id);
        assertEquals(id, RecipeCompat.getId(built));
        // identity, not equality: another recipe with the same contents was not built with that id
        // (null on a server; the client's placeholder id when another test of this JVM made it a client)
        ResourceLocation other = RecipeCompat.getId(recipe());
        org.junit.jupiter.api.Assertions.assertTrue(other == null || other.equals(RecipeCompat.UNKNOWN_ID), String.valueOf(other));
    }

    /** The manager's id of a recipe, by identity, from an index that follows the manager's recipes when they are replaced (a reload). */
    @Test
    void theIndexedIdFollowsTheManagersRecipes() {
        ShapelessRecipe first = recipe();
        ShapelessRecipe second = recipe();
        ResourceLocation a = ResourceLocation.fromNamespaceAndPath("somemod", "a");
        ResourceLocation b = ResourceLocation.fromNamespaceAndPath("somemod", "b");
        RecipeManager manager = new RecipeManager(net.minecraft.data.registries.VanillaRegistries.createLookup());
        manager.replaceRecipes(java.util.List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(a, first)));
        assertEquals(a, RecipeCompat.indexedId(manager, first));
        assertNull(RecipeCompat.indexedId(manager, second), "identity, not equal contents");
        manager.replaceRecipes(java.util.List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(b, second),
                new net.minecraft.world.item.crafting.RecipeHolder<>(a, first)));
        assertEquals(b, RecipeCompat.indexedId(manager, second), "a reload is seen");
        assertEquals(a, RecipeCompat.indexedId(manager, first));
        assertNull(RecipeCompat.indexedId(null, first));
    }

    @Test
    void aNullKeyInTheRecipeMapTakesTheRecipesOwnIdOrIsLeftOut() {
        ShapelessRecipe named = recipe();
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("somemod", "named");
        RecipeCompat.rememberId(named, id);
        ShapelessRecipe anonymous = recipe();
        ResourceLocation kept = ResourceLocation.fromNamespaceAndPath("somemod", "kept");
        ShapelessRecipe plain = recipe();

        java.util.Map<ResourceLocation, Recipe<?>> byId = new java.util.HashMap<>();
        byId.put(kept, plain);
        byId.put(null, named);
        java.util.Map<Object, Object> byType = new java.util.HashMap<>();
        byType.put(named.getType(), byId);
        java.util.Map<ResourceLocation, Recipe<?>> second = new java.util.HashMap<>();
        second.put(null, anonymous);
        byType.put("other", second);

        RecipeManager manager = new RecipeManager(net.minecraft.data.registries.VanillaRegistries.createLookup());
        Round6Compat.setRecipes(manager, byType);

        java.util.Set<ResourceLocation> ids = new java.util.HashSet<>();
        manager.getRecipes().forEach(h -> ids.add(h.id()));
        assertEquals(java.util.Set.of(kept, id), ids);
        assertEquals(named, manager.byKey(id).orElseThrow().value());
    }
}
