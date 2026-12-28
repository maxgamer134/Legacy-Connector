package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.ModernSmelting;

/**
 * A vanilla smelting input a legacy mod removed from FurnaceRecipes' list no longer cooks: recipes that take only removed inputs are
 * disabled, recipes that take others too keep those, and recipes that take none are left alone.
 */
class VanillaSmeltingRemovalsTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static JsonObject cooking(String type, String ingredient, String result) {
        return JsonParser.parseString("{\"type\":\"" + type + "\",\"category\":\"misc\",\"cookingtime\":200,\"experience\":0.7,\"ingredient\":"
                + ingredient + ",\"result\":{\"id\":\"" + result + "\"}}").getAsJsonObject();
    }

    @Test
    void removedInputsNoLongerCook() throws Exception {
        Identifier ores = Identifier.withDefaultNamespace("test_iron_ingot_from_smelting_iron_ores");
        Identifier blast = Identifier.withDefaultNamespace("test_iron_ingot_from_blasting_iron_ore");
        Identifier glass = Identifier.withDefaultNamespace("test_glass");
        List<ModernSmelting.Cooking> recipes = List.of(
                new ModernSmelting.Cooking(ores, cooking("minecraft:smelting", "[{\"item\":\"minecraft:iron_ore\"},{\"item\":\"minecraft:deepslate_iron_ore\"}]", "minecraft:iron_ingot"),
                        List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore")),
                new ModernSmelting.Cooking(blast, cooking("minecraft:blasting", "{\"item\":\"minecraft:iron_ore\"}", "minecraft:iron_ingot"), List.of("minecraft:iron_ore")),
                new ModernSmelting.Cooking(glass, cooking("minecraft:smelting", "{\"item\":\"minecraft:sand\"}", "minecraft:glass"), List.of("minecraft:sand")));

        Map<String, JsonObject> files = VanillaSmeltingRemovals.overrides(recipes, Set.of("minecraft:iron_ore"));
        assertEquals(Set.of("data/minecraft/recipe/test_iron_ingot_from_smelting_iron_ores.json", "data/minecraft/recipe/test_iron_ingot_from_blasting_iron_ore.json"),
                files.keySet(), "only recipes taking a removed input are overridden");

        Map<Identifier, JsonElement> loaded = new HashMap<>();
        loaded.put(ores, files.get("data/minecraft/recipe/test_iron_ingot_from_smelting_iron_ores.json"));
        loaded.put(blast, files.get("data/minecraft/recipe/test_iron_ingot_from_blasting_iron_ore.json"));
        loaded.put(glass, recipes.get(2).json());
        RecipeManager manager = new RecipeManager(net.minecraft.data.registries.VanillaRegistries.createLookup());
        Method apply = RecipeManager.class.getDeclaredMethod("apply", Map.class, net.minecraft.server.packs.resources.ResourceManager.class,
                net.minecraft.util.profiling.ProfilerFiller.class);
        apply.setAccessible(true);
        apply.invoke(manager, loaded, net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE, net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        assertFalse(manager.hadErrorsLoading());

        assertTrue(manager.byKey(blast).isEmpty(), "a recipe of removed inputs only is disabled");
        var smelting = manager.getAllRecipesFor(RecipeType.SMELTING);
        assertTrue(smelting.stream().noneMatch(h -> h.value().matches(new SingleRecipeInput(new ItemStack(Items.IRON_ORE)), null)), "iron ore no longer smelts");
        assertTrue(smelting.stream().anyMatch(h -> h.id().equals(ores) && h.value().matches(new SingleRecipeInput(new ItemStack(Items.DEEPSLATE_IRON_ORE)), null)),
                "the inputs that remain still smelt");
        assertTrue(smelting.stream().anyMatch(h -> h.id().equals(glass)), "untouched recipes stay");
        assertTrue(VanillaSmeltingRemovals.overrides(recipes, Set.of()).isEmpty());
    }

    @Test
    void aChangedResultSmeltsToTheModsResult() throws Exception {
        Identifier ores = Identifier.withDefaultNamespace("test_iron_from_ores");
        Identifier blast = Identifier.withDefaultNamespace("test_iron_from_blasting");
        List<ModernSmelting.Cooking> recipes = List.of(
                new ModernSmelting.Cooking(ores, cooking("minecraft:smelting", "[{\"item\":\"minecraft:iron_ore\"},{\"item\":\"minecraft:deepslate_iron_ore\"}]", "minecraft:iron_ingot"),
                        List.of("minecraft:iron_ore", "minecraft:deepslate_iron_ore")),
                new ModernSmelting.Cooking(blast, cooking("minecraft:blasting", "{\"item\":\"minecraft:iron_ore\"}", "minecraft:iron_ingot"), List.of("minecraft:iron_ore")));
        Set<String> changedInputs = Set.of("minecraft:iron_ore");
        Map<String, JsonObject> files = new HashMap<>(VanillaSmeltingRemovals.overrides(recipes, changedInputs));
        files.putAll(VanillaSmeltingRemovals.changedResults(recipes,
                List.of(new VanillaSmeltingRemovals.Changed(changedInputs, "minecraft:gold_ingot", 1, 1.0F))));

        Map<Identifier, JsonElement> loaded = new HashMap<>();
        for (var e : files.entrySet()) {
            String path = e.getKey().substring(e.getKey().indexOf("/recipe/") + "/recipe/".length(), e.getKey().length() - ".json".length());
            String ns = e.getKey().substring("data/".length(), e.getKey().indexOf('/', "data/".length()));
            loaded.put(Identifier.fromNamespaceAndPath(ns, path), e.getValue());
        }
        RecipeManager manager = new RecipeManager(net.minecraft.data.registries.VanillaRegistries.createLookup());
        Method apply = RecipeManager.class.getDeclaredMethod("apply", Map.class, net.minecraft.server.packs.resources.ResourceManager.class,
                net.minecraft.util.profiling.ProfilerFiller.class);
        apply.setAccessible(true);
        apply.invoke(manager, loaded, net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE, net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        assertFalse(manager.hadErrorsLoading());

        var access = net.minecraft.data.registries.VanillaRegistries.createLookup();
        for (RecipeType<?> type : List.of(RecipeType.SMELTING, RecipeType.BLASTING)) {
            @SuppressWarnings("unchecked")
            var all = manager.getAllRecipesFor((RecipeType<net.minecraft.world.item.crafting.AbstractCookingRecipe>) type);
            var ore = all.stream().filter(h -> h.value().matches(new SingleRecipeInput(new ItemStack(Items.IRON_ORE)), null)).toList();
            assertEquals(1, ore.size(), type + ": one recipe takes iron ore");
            assertEquals(Items.GOLD_INGOT, ore.get(0).value().getResultItem(access).getItem(), type + ": iron ore makes the mod's result");
        }
        assertTrue(manager.getAllRecipesFor(RecipeType.SMELTING).stream().anyMatch(h -> h.value().matches(new SingleRecipeInput(new ItemStack(Items.DEEPSLATE_IRON_ORE)), null)
                && h.value().getResultItem(access).getItem() == Items.IRON_INGOT), "an input the mod did not change keeps its result");
    }
}
