package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A crafting recipe a legacy mod removes from CraftingManager's list leaves the game: the generated pack overrides its file with one whose NeoForge
 * condition never holds, and the recipe manager then loads no recipe under that id.
 */
class VanillaRecipeRemovalTest {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final String STICKS = "{\"type\":\"minecraft:crafting_shaped\",\"category\":\"misc\",\"key\":{\"#\":{\"item\":\"minecraft:oak_planks\"}},"
            + "\"pattern\":[\"#\",\"#\"],\"result\":{\"count\":4,\"id\":\"minecraft:stick\"}}";

    @SuppressWarnings("unchecked")
    private static void markView(Object view, Identifier id) throws Exception {
        Field f = VanillaRecipes1710.class.getDeclaredField("IDS");
        f.setAccessible(true);
        ((Map<Object, Identifier>) f.get(null)).put(view, id);
    }

    @Test
    void aRemovedViewIsDisabledInTheGeneratedPackAndTheRecipeManagerSkipsIt() throws Exception {
        Identifier removedId = Identifier.fromNamespaceAndPath("minecraft", "test_removed_sticks");
        Identifier keptId = Identifier.fromNamespaceAndPath("minecraft", "test_kept_sticks");
        Object view = new Object();
        markView(view, removedId);
        assertEquals(removedId, VanillaRecipes1710.remove(view));
        assertNull(VanillaRecipes1710.remove(new Object()), "an object that is no view names no recipe");
        assertTrue(VanillaRecipes1710.removed().contains(removedId));

        Map<String, Supplier<byte[]>> out = new HashMap<>();
        VanillaRecipes1710.generateRemovals(out);
        Supplier<byte[]> file = out.get("data/minecraft/recipe/test_removed_sticks.json");
        assertTrue(file != null, "the removed recipe's file is overridden");
        assertFalse(VanillaRecipes1710.changedSinceGenerate(), "the pack holds every removal so far");

        Map<Identifier, JsonElement> recipes = new HashMap<>();
        recipes.put(removedId, JsonParser.parseString(new String(file.get(), StandardCharsets.UTF_8)));
        recipes.put(keptId, JsonParser.parseString(STICKS));
        RecipeManager manager = new RecipeManager(net.minecraft.data.registries.VanillaRegistries.createLookup());
        Method apply = RecipeManager.class.getDeclaredMethod("apply", Map.class, net.minecraft.server.packs.resources.ResourceManager.class,
                net.minecraft.util.profiling.ProfilerFiller.class);
        apply.setAccessible(true);
        apply.invoke(manager, recipes, net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE, net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        assertTrue(manager.byKey(removedId).isEmpty(), "the disabled recipe is not loaded");
        assertTrue(manager.byKey(keptId).isPresent(), "other recipes load");
        assertFalse(manager.hadErrorsLoading());

        Object later = new Object();
        markView(later, Identifier.fromNamespaceAndPath("minecraft", "test_removed_later"));
        VanillaRecipes1710.remove(later);
        assertTrue(VanillaRecipes1710.changedSinceGenerate(), "a removal after the pack was built asks for a reload");
    }
}
