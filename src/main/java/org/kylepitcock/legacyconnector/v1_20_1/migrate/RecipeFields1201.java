package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.crafting.RecipeManager;

/**
 * {@code RecipeManager.recipes} and {@code byName} reached by reflection ({@code ObfuscationReflectionHelper.getPrivateValue}/{@code setPrivateValue}
 * with the Mojang or SRG name). 1.21.1's manager has neither field, so the lookup threw (a mod removing recipes when the server starts reads both maps,
 * filters them and writes them back; the exception stopped the server). A read gets the same live views as a field read ({@link LegacyRecipeMaps}); a
 * write replaces the manager's recipes with the map's, as a field write does ({@link Round6Compat#setRecipes}).
 */
public final class RecipeFields1201 {
    private RecipeFields1201() {}

    private static final Set<String> RECIPES = Set.of("recipes", "f_44007_");
    private static final Set<String> BY_NAME = Set.of("byName", "f_199900_");

    /** {@code ObfuscationReflectionHelper.getPrivateValue(cls, instance, name)}. */
    public static Object getPrivateValue(Class<?> cls, Object instance, String name) {
        if (instance instanceof RecipeManager manager) {
            if (RECIPES.contains(name)) return LegacyRecipeMaps.recipes(manager);
            if (BY_NAME.contains(name)) return LegacyRecipeMaps.byName(manager);
        }
        return getNative(cls, instance, name);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object getNative(Class cls, Object instance, String name) {
        return net.neoforged.fml.util.ObfuscationReflectionHelper.getPrivateValue(cls, instance, name);
    }

    /** The recipe half of {@code setPrivateValue}: true when the write was a recipe map of the manager and has been applied. */
    @SuppressWarnings({"rawtypes"})
    static boolean set(Object instance, Object value, String name) {
        if (!(instance instanceof RecipeManager manager) || !(value instanceof Map map)) return false;
        if (RECIPES.contains(name)) {
            Round6Compat.setRecipes(manager, map);
            return true;
        }
        if (BY_NAME.contains(name)) {
            // recipes by id: setRecipes reads a map of such maps and ignores its keys
            Round6Compat.setRecipes(manager, Map.of(name, map));
            return true;
        }
        return false;
    }
}
