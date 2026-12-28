package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * Recipe lookups whose result became a {@link RecipeHolder} in 1.20.2 ({@code RecipeManager.getRecipeFor}): the value adapters of the {@code M} row, so a
 * legacy handler reads and sets an {@code Optional<Recipe>} as it did.
 */
public final class RecipeResults1201 {
    private RecipeResults1201() {}

    /** {@code Optional<RecipeHolder>} as the old {@code Optional<Recipe>}. */
    public static Object recipeOptional(Object holders) {
        if (!(holders instanceof Optional<?> o)) return Optional.empty();
        return o.map(h -> h instanceof RecipeHolder<?> r ? r.value() : h);
    }

    /** The {@code Optional<Recipe>} a handler set, as the holder the caller wants: the original holder when it is that recipe. */
    public static Object holderOptional(Object recipes, Object original) {
        if (!(recipes instanceof Optional<?> o) || o.isEmpty()) return Optional.empty();
        Object v = o.get();
        if (v instanceof RecipeHolder<?>) return o;
        if (original instanceof Optional<?> orig && orig.isPresent() && orig.get() instanceof RecipeHolder<?> h && h.value() == v) return orig;
        if (!(v instanceof Recipe<?> recipe)) return Optional.empty();
        Identifier id = RecipeCompat.getId(recipe);
        return Optional.of(new RecipeHolder<>(id != null ? id : Identifier.fromNamespaceAndPath("legacyconnector", "unknown"), recipe));
    }

    /** A {@code @Redirect} of the old lookup answered an {@code Optional<Recipe>}: the holder the new call answers (W row {@code ret=}). */
    public static Object holderOptionalOf(Object recipes) {
        return holderOptional(recipes, null);
    }

    /** The last recipe 1.20.1's {@code getRecipeFor(type, container, level, lastRecipe)} took: the id of 1.21.1's last holder, or null. */
    public static Identifier holderId(RecipeHolder<?> holder) {
        return holder == null ? null : holder.id();
    }

    /** {@code Optional<RecipeHolder>} as 1.20.1's {@code Optional<Pair<Identifier, Recipe>>} of that lookup. */
    public static Object pairOptional(Object holders) {
        if (!(holders instanceof Optional<?> o)) return Optional.empty();
        return o.map(h -> h instanceof RecipeHolder<?> r ? com.mojang.datafixers.util.Pair.of(r.id(), r.value()) : h);
    }

    /**
     * The {@code Optional<Pair<Identifier, Recipe>>} a handler set, as the holder: the original holder when it is that recipe, else a holder of the
     * recipe under its own id (the pair's id when the recipe has none).
     */
    public static Object holderOptionalOfPair(Object pairs, Object original) {
        if (!(pairs instanceof Optional<?> o) || o.isEmpty()) return Optional.empty();
        Object v = o.get();
        if (v instanceof RecipeHolder<?>) return o;
        if (!(v instanceof com.mojang.datafixers.util.Pair<?, ?> pair) || !(pair.getSecond() instanceof Recipe<?> recipe)) return Optional.empty();
        if (original instanceof Optional<?> orig && orig.isPresent() && orig.get() instanceof RecipeHolder<?> h && h.value() == recipe) return orig;
        Identifier id = RecipeCompat.getId(recipe);
        if (id == null && pair.getFirst() instanceof Identifier rl) id = rl;
        return Optional.of(new RecipeHolder<>(id != null ? id : Identifier.fromNamespaceAndPath("legacyconnector", "unknown"), recipe));
    }
}
