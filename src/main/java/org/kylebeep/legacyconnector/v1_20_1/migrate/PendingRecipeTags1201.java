package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Collection;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.tags.TagKey;
import net.neoforged.neoforge.common.conditions.ICondition;

/**
 * The tags of the data being loaded, for an ingredient asked for its items while the recipes are read. Legacy serializers resolve a recipe's result
 * from a tag right there (Immersive Engineering's alloy outputs), as their game let them; 1.21.1 binds the tags to the registries only once the whole
 * reload is done, so the ingredient answered the "Empty Tag" barrier and the recipe kept it as its result.
 */
public final class PendingRecipeTags1201 {
    private PendingRecipeTags1201() {}

    private static final ThreadLocal<ICondition.IContext> LOADING = new ThreadLocal<>();

    /** Runs {@code load} (the recipe manager's apply) with {@code context}'s tags visible to ingredients on this thread. */
    public static void during(ICondition.IContext context, Runnable load) {
        ICondition.IContext before = LOADING.get();
        LOADING.set(context);
        try {
            load.run();
        } finally {
            if (before == null) LOADING.remove();
            else LOADING.set(before);
        }
    }

    /** {@link #during} with the context {@code manager} holds for this reload. */
    public static void duringRecipeLoad(net.minecraft.world.item.crafting.RecipeManager manager, Runnable load) {
        during(RecipeCompat.heldContext(manager), load);
    }

    /** The members of {@code tag} in the data being loaded on this thread, else what {@code registry} answers (the bound tags). */
    public static <T> Iterable<Holder<T>> members(TagKey<T> tag, Supplier<Iterable<Holder<T>>> registry) {
        ICondition.IContext context = LOADING.get();
        if (context != null) {
            try {
                Collection<Holder<T>> pending = context.<T>getAllTags(tag.registry()).get(tag.location());
                if (pending != null) return pending;
            } catch (RuntimeException e) {
                // "Tags have not been loaded yet": nothing pending to answer from
            }
        }
        return registry.get();
    }
}
