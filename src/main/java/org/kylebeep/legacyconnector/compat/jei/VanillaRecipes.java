package org.kylebeep.legacyconnector.compat.jei;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IVanillaRecipeFactory;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.SmeltingRecipe;
import legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** JEI 1.12's vanilla recipe factory: wrappers a legacy plugin adds to the anvil or brewing category, turned into the modern recipes on registration. */
public final class VanillaRecipes {
    private VanillaRecipes() {}

    /**
     * A recipe for one of the viewer's own categories ({@code uid}): crafting and smelting as the game's recipe, an anvil recipe as its left stacks,
     * right stacks and results, a brewing recipe as its potion, ingredients and result.
     */
    public record Modern(String uid, net.minecraft.world.item.crafting.RecipeHolder<?> holder, List<net.minecraft.world.item.ItemStack> first,
            List<net.minecraft.world.item.ItemStack> second, List<net.minecraft.world.item.ItemStack> made) {}

    /** What a plugin gave for a category ({@code uid}, or null when only the class tells), or null when it is for none of these. */
    public static Modern modern(Object recipe, String uid, int n) {
        if (recipe instanceof AnvilRecipeWrapper a) return anvil(a.mcc$left(), a.mcc$right(), a.mcc$outputs());
        if (recipe instanceof BrewingRecipeWrapper b) return brewing(b.getPotionInput(), b.getIngredients(), b.getPotionOutput());
        if (!(recipe instanceof IRecipeWrapper w)) return null;
        String smelting = legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.SMELTING, crafting = legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.CRAFTING;
        if (smelting.equals(uid) || recipe instanceof SmeltingRecipe) return holder(smelting, smelting(w, n));
        return crafting.equals(uid) ? holder(crafting, crafting(w, n)) : null;
    }

    private static Modern holder(String uid, net.minecraft.world.item.crafting.RecipeHolder<?> holder) {
        return holder == null ? null : new Modern(uid, holder, List.of(), List.of(), List.of());
    }

    private static Modern anvil(List<ItemStack> left, List<ItemStack> right, List<ItemStack> made) {
        return new Modern(legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.ANVIL, null,
                Jei1122Host.modernStacks(left), Jei1122Host.modernStacks(right), Jei1122Host.modernStacks(made));
    }

    private static Modern brewing(ItemStack potion, List<ItemStack> ingredients, ItemStack made) {
        return new Modern(legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid.BREWING, null,
                Jei1122Host.modernStacks(single(potion)), Jei1122Host.modernStacks(ingredients), Jei1122Host.modernStacks(single(made)));
    }

    private static List<ItemStack> single(ItemStack s) {
        List<ItemStack> l = new ArrayList<>();
        if (s != null) l.add(s);
        return l;
    }

    /** The modern ingredient of the stacks of a legacy slot (the items; the 1.12 subtypes are items of their own). */
    private static net.minecraft.world.item.crafting.Ingredient ingredient(List<?> stacks) {
        List<net.minecraft.world.item.Item> items = new ArrayList<>();
        for (Object o : stacks) {
            if (o instanceof ItemStack s && !s.isEmpty()) {
                var item = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(s).getItem();
                if (item != net.minecraft.world.item.Items.AIR && !items.contains(item)) items.add(item);
            }
        }
        return items.isEmpty() ? net.minecraft.world.item.crafting.Ingredient.EMPTY : net.minecraft.world.item.crafting.Ingredient.of(items.toArray(new net.minecraft.world.item.Item[0]));
    }

    private static net.minecraft.resources.ResourceLocation idOf(IRecipeWrapper w, String kind, int n) {
        if (w instanceof legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.ICraftingRecipeWrapper c) {
            try {
                var name = c.getRegistryName();
                if (name != null) {
                    String ns = name.getResourceDomain().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
                    String path = name.getResourcePath().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
                    return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "jei1122/" + kind + "/" + ns + "/" + path);
                }
            } catch (RuntimeException | LinkageError e) {
                // numbered below
            }
        }
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("legacyconnector", "jei1122/" + kind + "/" + n);
    }

    /** A plugin's recipe in the vanilla crafting category as the modern crafting recipe JEI shows (shaped when the wrapper says so). */
    static net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe> crafting(IRecipeWrapper w, int n) {
        var ing = new Jei1122Host.Ingredients();
        w.getIngredients(ing);
        List<List<?>> inputs = ing.inputs.getOrDefault(ItemStack.class, List.of());
        List<List<?>> outputs = ing.outputs.getOrDefault(ItemStack.class, List.of());
        if (outputs.isEmpty() || outputs.get(0).isEmpty() || !(outputs.get(0).get(0) instanceof ItemStack out) || out.isEmpty()) return null;
        var result = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(out);
        var list = net.minecraft.core.NonNullList.<net.minecraft.world.item.crafting.Ingredient>create();
        for (List<?> in : inputs) list.add(ingredient(in));
        net.minecraft.world.item.crafting.CraftingRecipe recipe;
        if (w instanceof legacyconnector.v1_12_2.mezz.jei.api.recipe.wrapper.IShapedCraftingRecipeWrapper shaped
                && shaped.getWidth() > 0 && shaped.getHeight() > 0 && shaped.getWidth() * shaped.getHeight() == list.size()) {
            recipe = new net.minecraft.world.item.crafting.ShapedRecipe("", net.minecraft.world.item.crafting.CraftingBookCategory.MISC,
                    new net.minecraft.world.item.crafting.ShapedRecipePattern(shaped.getWidth(), shaped.getHeight(), list, java.util.Optional.empty()), result);
        } else {
            list.removeIf(net.minecraft.world.item.crafting.Ingredient::isEmpty);
            if (list.isEmpty()) return null;
            recipe = new net.minecraft.world.item.crafting.ShapelessRecipe("", net.minecraft.world.item.crafting.CraftingBookCategory.MISC, result, list);
        }
        return new net.minecraft.world.item.crafting.RecipeHolder<>(idOf(w, "crafting", n), recipe);
    }

    /** A plugin's recipe in the vanilla smelting category: one input, one output. */
    static net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.SmeltingRecipe> smelting(IRecipeWrapper w, int n) {
        var ing = new Jei1122Host.Ingredients();
        w.getIngredients(ing);
        List<List<?>> inputs = ing.inputs.getOrDefault(ItemStack.class, List.of());
        List<List<?>> outputs = ing.outputs.getOrDefault(ItemStack.class, List.of());
        if (inputs.isEmpty() || outputs.isEmpty() || outputs.get(0).isEmpty() || !(outputs.get(0).get(0) instanceof ItemStack out) || out.isEmpty()) return null;
        var input = ingredient(inputs.get(0));
        if (input.isEmpty()) return null;
        var recipe = new net.minecraft.world.item.crafting.SmeltingRecipe("", net.minecraft.world.item.crafting.CookingBookCategory.MISC, input,
                org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(out), 0.0F, 200);
        return new net.minecraft.world.item.crafting.RecipeHolder<>(idOf(w, "smelting", n), recipe);
    }

    static final IVanillaRecipeFactory FACTORY = new IVanillaRecipeFactory() {
        @Override
        public IRecipeWrapper createAnvilRecipe(ItemStack left, List<ItemStack> rights, List<ItemStack> outputs) {
            ErrorUtil.checkNotEmpty(left, "leftInput");
            ErrorUtil.checkNotEmpty(rights, "rightInputs");
            ErrorUtil.checkNotEmpty(outputs, "outputs");
            if (rights.size() != outputs.size()) throw new IllegalArgumentException("Input and output sizes must match.");
            return new AnvilRecipeWrapper(List.of(left), rights, outputs);
        }

        @Override
        public IRecipeWrapper createAnvilRecipe(List<ItemStack> lefts, List<ItemStack> rights, List<ItemStack> outputs) {
            ErrorUtil.checkNotEmpty(lefts, "leftInput");
            ErrorUtil.checkNotEmpty(rights, "rightInputs");
            ErrorUtil.checkNotEmpty(outputs, "outputs");
            if (lefts.size() != rights.size()) throw new IllegalArgumentException("Both input sizes must match.");
            if (rights.size() != outputs.size()) throw new IllegalArgumentException("Input and output sizes must match.");
            return new AnvilRecipeWrapper(lefts, rights, outputs);
        }

        @Override
        public IRecipeWrapper createSmeltingRecipe(List<ItemStack> inputs, ItemStack output) {
            ErrorUtil.checkNotEmpty(inputs, "inputs");
            ErrorUtil.checkNotEmpty(output, "output");
            return new SmeltingRecipe(inputs, output);
        }

        @Override
        public IRecipeWrapper createBrewingRecipe(List<ItemStack> ingredients, ItemStack input, ItemStack output) {
            ErrorUtil.checkNotEmpty(ingredients, "ingredients");
            ErrorUtil.checkNotEmpty(input, "potionInput");
            ErrorUtil.checkNotEmpty(output, "potionOutput");
            return new BrewingRecipeWrapper(ingredients, input, output);
        }
    };
}
