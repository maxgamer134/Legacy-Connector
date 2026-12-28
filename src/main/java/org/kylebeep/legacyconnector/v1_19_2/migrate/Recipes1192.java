package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.function.Function;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.recipes.RecipeCategory;
import net.minecraft.data.recipes.ShapedRecipeBuilder;
import net.minecraft.data.recipes.ShapelessRecipeBuilder;
import net.minecraft.data.recipes.SimpleCookingRecipeBuilder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.SimpleCookingSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.ItemLike;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeBuilders1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat;


/**
 * Forward stage C (1.19.2 to 1.20.1), stage 4 helpers for recipe code: 1.19.3 gave crafting recipes a book category and 1.19.4 made the result depend on the
 * registries ({@code assemble(container, registryAccess)}, {@code getResultItem(registryAccess)}). A 1.19.2 recipe had neither: the category is "misc" (what
 * 1.20.1 itself reads when a recipe names none) and the registries are the ones of the running game. Written against the host (NeoForge 1.21.1) API.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class Recipes1192 {
    private Recipes1192() {
    }

    /**
     * Forge 43's {@code CraftingHelper.getIngredient(JsonElement)}, which 1.19.3 replaced by {@code getIngredient(JsonElement, boolean allowEmpty)}: the one-argument
     * method refused an empty array ("Item array cannot be empty, at least one item must be defined"), so it is the two-argument one with empty arrays refused.
     */
    /**
     * 1.19.2 {@code Ingredient.dissolve()}: filled the ingredient's {@code itemStacks} so code could read the field next. 1.21.1 fills it on the
     * first {@code getItems()}, which this calls.
     */
    public static void dissolve(Ingredient ingredient) {
        ingredient.getItems();
    }

    public static Ingredient getIngredient(com.google.gson.JsonElement json) {
        if (json != null && json.isJsonArray() && json.getAsJsonArray().isEmpty()) {
            throw new com.google.gson.JsonSyntaxException("Item array cannot be empty, at least one item must be defined");
        }
        return legacyconnector.v1_20_1.net.minecraftforge.common.crafting.CraftingHelper.getIngredient(json, false);
    }

    /** The registries a 1.19.2 recipe call did not pass: those the layer last saw (the server's, or the client's connection). */
    public static RegistryAccess access() {
        return MigrateContext.registries();
    }

    /** As {@link #access()}, for {@code =args} rows of super calls: the token takes one old argument (ignored) and its descriptor names that argument's type. */
    public static HolderLookup.Provider providerFor(Container ignored) {
        return access();
    }

    /** As {@link #providerFor(Container)}, for a crafting container argument. */
    public static HolderLookup.Provider providerFor(net.minecraft.world.inventory.CraftingContainer ignored) {
        return access();
    }

    /** As {@link #providerFor(Container)}, for {@code Class.method@this} tokens (the receiver of a call without arguments). */
    public static HolderLookup.Provider providerFor(Recipe ignored) {
        return access();
    }

    /** {@code recipe.getResultItem()}. */
    public static ItemStack getResultItem(Recipe recipe) {
        return RecipeCompat.getResultItem(recipe, access());
    }

    /** {@code recipe.assemble(container)} (any recipe type; crafting recipes are called with their crafting container). */
    public static ItemStack assemble(Recipe recipe, Container container) {
        return RecipeCompat.assemble(recipe, container, access());
    }

    /** The book category of a crafting recipe made in code without one (its id, the argument of the 1.19.2 constructor, is not needed). */
    public static CraftingBookCategory craftingCategory(Identifier id) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRecipeIds.pend(id);
        return CraftingBookCategory.MISC;
    }

    /** The book category of a cooking recipe made in code without one. */
    public static CookingBookCategory cookingCategory(Identifier id) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRecipeIds.pend(id);
        return CookingBookCategory.MISC;
    }

    /** The template of a 1.19.2 smithing recipe made in code: none (an empty ingredient matches the empty template slot, as the old recipe had no slot). */
    public static Ingredient noTemplate(Identifier id) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyRecipeIds.pend(id);
        return Ingredient.EMPTY;
    }

    /** {@code new CraftingContainer(menu, width, height)}: 1.20 made CraftingContainer an interface; the 1.19.2 class is TransientCraftingContainer. */
    public static net.minecraft.world.inventory.CraftingContainer craftingContainer(net.minecraft.world.inventory.AbstractContainerMenu menu, int width, int height) {
        return new net.minecraft.world.inventory.TransientCraftingContainer(menu, width, height);
    }

    /**
     * {@code craftingContainer.items} (1.19.2 CraftingContainer was the class holding it; 1.21.1's vanilla grid is {@code TransientCraftingContainer}): the live
     * list of a vanilla grid, else a copy of the items (another implementation of the interface keeps its own storage).
     */
    public static net.minecraft.core.NonNullList<ItemStack> craftingItems(net.minecraft.world.inventory.CraftingContainer container) {
        if (container instanceof net.minecraft.world.inventory.TransientCraftingContainer t) return t.items;
        net.minecraft.core.NonNullList<ItemStack> out = net.minecraft.core.NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < out.size(); i++) out.set(i, container.getItem(i));
        return out;
    }

    /**
     * A write of {@code craftingContainer.items} (a block that makes the grid show its own stored stacks): a vanilla grid takes the list; another
     * implementation gets the items copied in.
     */
    public static void setCraftingItems(net.minecraft.world.inventory.CraftingContainer container, net.minecraft.core.NonNullList<ItemStack> items) {
        if (container instanceof net.minecraft.world.inventory.TransientCraftingContainer t) {
            t.items = items;
            return;
        }
        for (int i = 0; i < Math.min(items.size(), container.getContainerSize()); i++) container.setItem(i, items.get(i));
    }

    // ---- recipe builders (data generation and code-built recipes) ------------------------------------------------------------------------------
    // 1.19.3 gave every recipe builder factory a RecipeCategory first (it picks the recipe book tab and the advancement folder). A 1.19.2 recipe had none:
    // "misc", the category 1.20.1 itself reads when a recipe names none. Recipe, result, ingredients, experience and time are unchanged.

    /** 1.19.2 {@code ShapedRecipeBuilder.shaped(ItemLike)}. */
    public static ShapedRecipeBuilder shaped(ItemLike result) {
        return ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result);
    }

    /** 1.19.2 {@code ShapedRecipeBuilder.shaped(ItemLike, int)}. */
    public static ShapedRecipeBuilder shaped(ItemLike result, int count) {
        return ShapedRecipeBuilder.shaped(RecipeCategory.MISC, result, count);
    }

    /** 1.19.2 {@code ShapelessRecipeBuilder.shapeless(ItemLike)}. */
    public static ShapelessRecipeBuilder shapeless(ItemLike result) {
        return ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, result);
    }

    /** 1.19.2 {@code ShapelessRecipeBuilder.shapeless(ItemLike, int)}. */
    public static ShapelessRecipeBuilder shapeless(ItemLike result, int count) {
        return ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, result, count);
    }

    /** 1.19.2 {@code SimpleCookingRecipeBuilder.smelting(Ingredient, ItemLike, float, int)}. */
    public static SimpleCookingRecipeBuilder smelting(Ingredient ingredient, ItemLike result, float experience, int time) {
        return SimpleCookingRecipeBuilder.smelting(ingredient, RecipeCategory.MISC, result, experience, time);
    }

    /** 1.19.2 {@code SimpleCookingRecipeBuilder.blasting(Ingredient, ItemLike, float, int)}. */
    public static SimpleCookingRecipeBuilder blasting(Ingredient ingredient, ItemLike result, float experience, int time) {
        return SimpleCookingRecipeBuilder.blasting(ingredient, RecipeCategory.MISC, result, experience, time);
    }

    /** 1.19.2 {@code SimpleCookingRecipeBuilder.cooking(Ingredient, ItemLike, float, int, SimpleCookingSerializer)} (1.19.3 named it {@code generic}). */
    public static SimpleCookingRecipeBuilder cooking(Ingredient ingredient, ItemLike result, float experience, int time, SimpleCookingSerializer<?> serializer) {
        return RecipeBuilders1201.generic(ingredient, RecipeCategory.MISC, result, experience, time, serializer);
    }
}
