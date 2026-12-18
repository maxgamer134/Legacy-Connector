package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.junit.jupiter.api.Test;

/** RecipeManager.recipes and byName read and written by reflection, as a mod removing recipes at server start does. */
class RecipeFields1201Test {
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

    private static Set<ResourceLocation> ids(RecipeManager manager) {
        return manager.getRecipes().stream().map(h -> h.id()).collect(Collectors.toSet());
    }

    @Test
    @SuppressWarnings("unchecked")
    void readingFilteringAndWritingBothMapsRemovesTheRecipe() {
        ResourceLocation keep = ResourceLocation.fromNamespaceAndPath("somemod", "keep");
        ResourceLocation drop = ResourceLocation.fromNamespaceAndPath("somemod", "drop");
        RecipeManager manager = new RecipeManager(net.minecraft.data.registries.VanillaRegistries.createLookup());
        Round6Compat.setRecipes(manager, Map.of("any", Map.of(keep, recipe(), drop, recipe())));
        assertEquals(Set.of(keep, drop), ids(manager));

        // the mod's pattern: read both maps, rebuild them without the removed ids, write them back
        Map<Object, Map<ResourceLocation, Recipe<?>>> byType = (Map<Object, Map<ResourceLocation, Recipe<?>>>) RecipeFields1201.getPrivateValue(RecipeManager.class, manager, "recipes");
        Map<Object, Map<ResourceLocation, Recipe<?>>> filtered = byType.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey,
                e -> e.getValue().entrySet().stream().filter(r -> !r.getKey().equals(drop)).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue))));
        StairBases1201.setPrivateValue(RecipeManager.class, manager, filtered, "recipes");
        assertEquals(Set.of(keep), ids(manager));

        Map<ResourceLocation, Recipe<?>> byName = (Map<ResourceLocation, Recipe<?>>) RecipeFields1201.getPrivateValue(RecipeManager.class, manager, "byName");
        assertTrue(byName.containsKey(keep));
        StairBases1201.setPrivateValue(RecipeManager.class, manager, Map.copyOf(byName), "byName");
        assertEquals(Set.of(keep), ids(manager));
    }
}
