package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Helpers;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;

/**
 * The recipes of one 1.12.2 category by what they take and make, as JEI 4 kept them: under the unique id each ingredient's helper gives, which is
 * where the subtypes and tags count that a mod declared. Made once from all recipes; recipes added later are appended.
 */
final class RecipeIndex {
    private final Map<Object, List<IRecipeWrapper>> taken = new ConcurrentHashMap<>(), made = new ConcurrentHashMap<>();
    private final Map<IRecipeWrapper, List<Recipe>> byWrapper = Collections.synchronizedMap(new IdentityHashMap<>());
    /** How many recipes it was made of: another number in the category means that it is out of date. */
    private int size;

    static RecipeIndex of(Collection<Recipe> recipes) {
        var index = new RecipeIndex();
        for (Recipe r : List.copyOf(recipes)) index.add(r);
        return index;
    }

    int size() {
        return size;
    }

    /** A wrapper that does not tell its ingredients is in no lookup, but counts. */
    void add(Recipe recipe) {
        IRecipeWrapper wrapper = recipe.wrapper();
        size++;
        byWrapper.computeIfAbsent(wrapper, k -> new ArrayList<>(1)).add(recipe);
        var ingredients = new Jei1122Host.Ingredients();
        try {
            wrapper.getIngredients(ingredients);
        } catch (RuntimeException | LinkageError e) {
            if (Jei1122Host.FAILED.add(wrapper.getClass())) Jei1122Host.LOG.warn("1.12.2 JEI recipe {} does not tell its ingredients: {}", wrapper.getClass().getName(), e.toString());
            return;
        }
        add(taken, ingredients.inputs.values(), wrapper);
        add(made, ingredients.outputs.values(), wrapper);
    }

    /** The recipes of the category with this wrapper, as the viewer was given them. */
    List<Recipe> of(IRecipeWrapper wrapper) {
        return List.copyOf(byWrapper.getOrDefault(wrapper, List.of()));
    }

    private static void add(Map<Object, List<IRecipeWrapper>> into, Collection<List<List<?>>> types, IRecipeWrapper wrapper) {
        Set<Object> done = new HashSet<>();
        for (var slots : types) {
            for (List<?> slot : slots) {
                for (Object o : slot) {
                    Object id = id(o, false);
                    if (id != null && done.add(id)) into.computeIfAbsent(id, k -> new ArrayList<>()).add(wrapper);
                }
            }
        }
    }

    /** JEI 4's id of an ingredient, or of all its subtypes; the object itself when no plugin registered its type; null for nothing. */
    static <V> Object id(V ingredient, boolean wildcard) {
        if (ingredient == null || ingredient instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && s.isEmpty()) return null;
        try {
            var helper = Helpers.INGREDIENTS.getIngredientHelper(ingredient);
            String id = wildcard ? helper.getWildcardId(ingredient) : helper.getUniqueId(ingredient);
            return id != null ? id : ingredient;
        } catch (IllegalArgumentException unknownType) {
            return ingredient;
        } catch (RuntimeException | LinkageError e) {
            if (Jei1122Host.FAILED.add(ingredient.getClass())) Jei1122Host.LOG.warn("1.12.2 JEI has no id for {}: {}", ingredient.getClass().getName(), e.toString());
            return null;
        }
    }

    /** The ids a lookup asks for: a recipe that takes any subtype is found by each of them. */
    static List<Object> ids(Object ingredient) {
        Object id = id(ingredient, false), all = id(ingredient, true);
        if (id == null) return List.of();
        return all == null || all.equals(id) ? List.of(id) : List.of(id, all);
    }

    List<IRecipeWrapper> find(boolean input, List<Object> ids) {
        var map = input ? taken : made;
        if (ids.size() == 1) return Collections.unmodifiableList(map.getOrDefault(ids.get(0), List.of()));
        List<IRecipeWrapper> out = new ArrayList<>();
        Set<IRecipeWrapper> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Object id : ids) for (var w : map.getOrDefault(id, List.of())) if (seen.add(w)) out.add(w);
        return out;
    }
}
