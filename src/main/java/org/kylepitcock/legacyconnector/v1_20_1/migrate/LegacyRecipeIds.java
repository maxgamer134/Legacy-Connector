package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

/**
 * The id a legacy mod gave a recipe it built in code. Before 1.20.2 every recipe constructor took the recipe's id; 1.21.1's take none, so the
 * migration rows drop it, and the mod's later {@code recipe.getId()} (a recipe library putting its recipes into the manager under their ids) had
 * nothing to answer. The rows now pass the dropped id through one of the argument producers here, which sets it aside for this thread; the
 * constructor of the vanilla recipe base class ({@code LegacyRecipeIdBindMixin}, at its end, so a mod subclass's {@code super(...)} call counts)
 * binds it to the recipe being built. {@link RecipeCompat#getId} answers it.
 */
public final class LegacyRecipeIds {
    private LegacyRecipeIds() {}

    private static final ThreadLocal<ResourceLocation> PENDING = new ThreadLocal<>();
    /** Recipes have identity equality (the vanilla classes do not override equals): a weak map keyed by the recipe object. */
    private static final Map<Object, ResourceLocation> IDS = Collections.synchronizedMap(new WeakHashMap<>());

    /** Sets {@code id} aside for the recipe constructor that follows on this thread. */
    public static void pend(ResourceLocation id) {
        PENDING.set(id);
    }

    /** Argument producer: the group argument, setting {@code id} aside. */
    public static String group(ResourceLocation id, String group) {
        pend(id);
        return group;
    }

    /** Argument producer: the crafting book category argument, setting {@code id} aside. */
    public static CraftingBookCategory crafting(ResourceLocation id, CraftingBookCategory category) {
        pend(id);
        return category;
    }

    /** Argument producer: the cooking book category argument, setting {@code id} aside. */
    public static CookingBookCategory cooking(ResourceLocation id, CookingBookCategory category) {
        pend(id);
        return category;
    }

    /** Argument producer: an ingredient argument, setting {@code id} aside. */
    public static Ingredient ingredient(ResourceLocation id, Ingredient ingredient) {
        pend(id);
        return ingredient;
    }

    /** Called at the end of a vanilla recipe base class constructor: the id set aside, if any, belongs to {@code recipe}. */
    public static void bind(Object recipe) {
        ResourceLocation id = PENDING.get();
        if (id == null) return;
        PENDING.remove();
        IDS.put(recipe, id);
    }

    /** The id the mod built {@code recipe} with, or null. */
    public static ResourceLocation of(Recipe<?> recipe) {
        return recipe == null ? null : IDS.get(recipe);
    }
}
