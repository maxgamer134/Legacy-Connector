package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.junit.jupiter.api.Test;

/** A mod marks the managers it has seen with a type of its own that has no recipes. */
class LegacyRecipeMaps1201Test {
    @org.junit.jupiter.api.BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A recipe of the type, by proxy (equal to itself only). */
    private static net.minecraft.world.item.crafting.Recipe<?> recipe(RecipeType<?> type) {
        return (net.minecraft.world.item.crafting.Recipe<?>) java.lang.reflect.Proxy.newProxyInstance(LegacyRecipeMaps1201Test.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.item.crafting.Recipe.class}, (p, m, a) -> switch (m.getName()) {
                    case "getType" -> type;
                    case "equals" -> p == a[0];
                    case "hashCode" -> System.identityHashCode(p);
                    case "toString" -> "recipe";
                    default -> throw new UnsupportedOperationException(m.toString());
                });
    }

    @Test
    void aModsRecipesComeBeforeTheDataPacksOfTheirType() {
        // a mod's hook puts plain recipes into the builders before the data pack's are parsed; getRecipeFor takes the first match
        RecipeType<?> type = new RecipeType<>() {};
        RecipeManager manager = new RecipeManager(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.empty()));
        java.util.function.Function<String, net.minecraft.resources.ResourceLocation> id = net.minecraft.resources.ResourceLocation::withDefaultNamespace;
        var data = new net.minecraft.world.item.crafting.RecipeHolder<>(id.apply("data"), recipe(type));
        manager.byType = com.google.common.collect.ImmutableMultimap.of(type, data);
        java.util.Map<Object, Object> byName = new java.util.LinkedHashMap<>();
        byName.put(id.apply("first"), recipe(type));
        byName.put(id.apply("second"), recipe(type));
        byName.put(id.apply("data"), data);
        LegacyRecipeMaps.storeByName(manager, byName, m -> {});
        org.junit.jupiter.api.Assertions.assertEquals(List.of("first", "second", "data"), manager.byType.get(type).stream().map(h -> h.id().getPath()).toList());
    }

    /** What a library's accessor on {@code byType(type)} answers. */
    @Test
    void theRecipesOfOneTypeByTheirIds() {
        RecipeType<?> type = new RecipeType<>() {}, other = new RecipeType<>() {};
        RecipeManager manager = new RecipeManager(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.empty()));
        var id = net.minecraft.resources.ResourceLocation.withDefaultNamespace("one");
        var one = new net.minecraft.world.item.crafting.RecipeHolder<>(id, recipe(type));
        manager.byType = com.google.common.collect.ImmutableMultimap.of(type, one);
        manager.byName = java.util.Map.of(id, one);
        org.junit.jupiter.api.Assertions.assertEquals(java.util.Set.of(id), LegacyRecipeMaps.recipeMap(manager, type).keySet());
        org.junit.jupiter.api.Assertions.assertSame(one.value(), LegacyRecipeMaps.recipeMap(manager, type).get(id));
        assertTrue(LegacyRecipeMaps.recipeMap(manager, other).isEmpty());
    }

    /** A mod adds its recipes after a reload: it copies both maps, puts them in and sets both fields (Platform, for Vanilla Backport). */
    @Test
    void aModThatSetsBothMapsLeavesHoldersInThem() {
        RecipeType<?> type = new RecipeType<>() {};
        RecipeManager manager = new RecipeManager(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.empty()));
        var data = net.minecraft.resources.ResourceLocation.withDefaultNamespace("data");
        var own = net.minecraft.resources.ResourceLocation.withDefaultNamespace("own");
        manager.replaceRecipes(List.of(new net.minecraft.world.item.crafting.RecipeHolder<>(data, recipe(type))));

        var byType = new HashMap<RecipeType<?>, java.util.Map<net.minecraft.resources.ResourceLocation, net.minecraft.world.item.crafting.Recipe<?>>>();
        LegacyRecipeMaps.recipes(manager).forEach((t, m) -> byType.put(t, new HashMap<>(m)));
        var byName = new HashMap<>(LegacyRecipeMaps.byName(manager));
        var added = recipe(type);
        byName.put(own, added);
        byType.get(type).put(own, added);
        Round6Compat.setRecipes(manager, byType);
        LegacyRecipeMaps.setByName(manager, byName);

        org.junit.jupiter.api.Assertions.assertEquals(2, manager.getRecipes().size());
        for (net.minecraft.world.item.crafting.RecipeHolder<?> h : manager.getRecipes()) // fails on a bare recipe
            assertTrue(manager.byType.get(type).stream().anyMatch(o -> o == h), "one holder in both maps: " + h.id());
        org.junit.jupiter.api.Assertions.assertSame(added, manager.byKey(own).orElseThrow().value());
        // so a later put of the same id replaces the recipe in both
        LegacyRecipeMaps.byName(manager).put(own, recipe(type));
        org.junit.jupiter.api.Assertions.assertEquals(2, manager.byType.get(type).size());
    }

    @Test
    void aTypeWithoutRecipesStaysUntilTheRecipesAreReplaced() {
        RecipeType<?> mark = new RecipeType<>() {};
        RecipeManager manager = new RecipeManager(net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.empty()));
        assertFalse(LegacyRecipeMaps.recipes(manager).containsKey(mark));
        LegacyRecipeMaps.recipes(manager).put(mark, new HashMap<>());
        assertTrue(LegacyRecipeMaps.recipes(manager).containsKey(mark));
        assertTrue(LegacyRecipeMaps.recipes(manager).keySet().contains(mark));
        manager.replaceRecipes(List.of());
        assertFalse(LegacyRecipeMaps.recipes(manager).containsKey(mark));
    }
}
