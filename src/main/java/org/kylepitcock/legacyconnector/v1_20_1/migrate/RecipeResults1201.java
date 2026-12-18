package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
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
        ResourceLocation id = RecipeCompat.getId(recipe);
        return Optional.of(new RecipeHolder<>(id != null ? id : ResourceLocation.fromNamespaceAndPath("legacyconnector", "unknown"), recipe));
    }
}
