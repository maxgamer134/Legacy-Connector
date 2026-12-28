package org.kylebeep.legacyconnector.api;

import java.util.Collection;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.api.internal.RecipeRewrites;

/**
 * Changes to the recipes Legacy Connector translates from legacy mods (added in API 0.5). They apply only to the translated legacy recipes
 * of the layer's generated data pack (crafting, smelting and the other recipes legacy mods registered in code or shipped as legacy JSON);
 * modern mods' recipes, vanilla's and the legacy mods' own machine recipes are untouched. Call them up to {@link LegacyPhase#LOAD_COMPLETE}:
 * the data pack is written when a world's data loads, after that. Calls are kept for the whole game session and are applied each time the
 * pack is written.
 *
 * <pre>
 * // a legacy mod's sapling and another mod's sapling of the same tree are one thing in legacy recipes
 * LegacyRecipes.sameThing(Identifier.parse("myaddon:same/sapling/rubber"), List.of(legacySapling, otherSapling));
 * // translated legacy recipes that make an item make another one instead
 * LegacyRecipes.resultAs(olderItem, newerItem);
 * </pre>
 *
 * Applies to every legacy version whose recipes the layer translates into its data pack (1.2.5 to 1.7.10, 1.12.2, Beta 1.7.3); Forge 1.20.1
 * mods keep their own data packs, which the layer does not rewrite.
 */
public final class LegacyRecipes {
    private LegacyRecipes() {}

    /**
     * Declares items that stand for one another in translated legacy recipes: an ingredient that names exactly one of them by item (no
     * components: a legacy subtype that shares its modern item keeps its own ingredient) takes the item tag {@code tag}, which the layer
     * writes with all of {@code items} (and the block tag of the same name with their blocks). Results are never changed. Items that are not
     * registered when the pack is written are left out of the tag. Declaring the same tag again adds items to it; an item that is in two
     * groups takes the first one declared. 1.12.2 recipes whose matching is the mod's own code (shown with the group's tag) accept a group
     * member by handing the mod's code the member it takes.
     */
    public static void sameThing(Identifier tag, Collection<Identifier> items) {
        RecipeRewrites.sameThing(tag, items);
    }

    /**
     * Translated legacy recipes whose result is {@code from} make {@code to} instead (same count; the result's components are dropped, as
     * they belong to the other item). The first declaration for an item wins. Ingredients are not changed: combine with
     * {@link #sameThing} for that. Also applies to 1.12.2 recipes whose result is made by the mod's own code.
     */
    public static void resultAs(Identifier from, Identifier to) {
        RecipeRewrites.resultAs(from, to);
    }

    /**
     * Crafting recipes that go behind vanilla's with the same grid (a legacy mod's recipe keeps its place towards other mods' recipes; a modern mod's goes
     * last of all): the grid then makes the other recipe's item, and when
     * no other recipe makes the first one's item it is crafted from the other item, in the ratio of the two recipes. {@code recipes} is asked with the
     * recipe's id on every data pack load, for the recipes of every mod (Forge 1.20.1 mods too). A recipe that shares its grid with none stays as it
     * is. Does nothing while the player has {@code recipes.sameGrid = false}. API 0.5.
     */
    public static void vanillaFirst(java.util.function.Predicate<Identifier> recipes) {
        if (recipes != null) org.kylebeep.legacyconnector.core.recipe.SameGridRecipes.putLast(recipes);
    }

    /**
     * Code run around the layer's one-time listing of legacy recipe handlers (NEI handlers shown in JEI/EMI while the game loads): {@code scope}
     * is called before each handler is listed and the returned {@code AutoCloseable} (null: nothing to undo) closed right after. For handlers
     * that show a recipe only when the player has unlocked it, which NEI asked on every lookup and the listing asks once, before anything is
     * unlocked. Lookups made while playing are not affected. API 0.5.
     */
    public static void whileListingHandlers(java.util.function.Supplier<AutoCloseable> scope) {
        if (scope != null) org.kylebeep.legacyconnector.compat.nei.NeiBridge.addListingScope(scope);
    }
}
