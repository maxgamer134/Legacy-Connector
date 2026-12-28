package org.kylebeep.legacyconnector.compat.botania;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;

/**
 * The recipes of a 1.12.2 add-on's lexicon page, named by id. The page is made while mods load, before there are recipes: the list is empty
 * then, and holds the world's recipes once the book is read.
 */
final class PageRecipes extends AbstractList<IRecipe> {
    private final List<Identifier> ids;
    private List<IRecipe> recipes = List.of();
    private Object level;

    PageRecipes(List<Identifier> ids) {
        this.ids = ids;
    }

    private List<IRecipe> recipes() {
        if (net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) Client.load(this);
        return recipes;
    }

    @Override
    public IRecipe get(int index) {
        return recipes().get(index);
    }

    @Override
    public int size() {
        return recipes().size();
    }

    private static ItemStack stack(net.minecraft.world.item.ItemStack modern) {
        return (ItemStack) CrossVersion.convert(modern, ItemStack.class);
    }

    private static final class Client {
        static void load(PageRecipes page) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null || page.level == level) return;
            List<IRecipe> out = new ArrayList<>();
            for (Identifier id : page.ids) {
                var recipe = level.getRecipeManager().byKey(id).map(net.minecraft.world.item.crafting.RecipeHolder::value).orElse(null);
                if (!(recipe instanceof net.minecraft.world.item.crafting.CraftingRecipe)) continue;
                List<ItemStack> inputs = new ArrayList<>();
                for (var ingredient : recipe.getIngredients()) inputs.add(ingredient.getItems().length == 0 ? null : stack(ingredient.getItems()[0]));
                ItemStack result = stack(recipe.getResultItem(level.registryAccess()));
                if (recipe instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped)
                    out.add(new ShapedRecipes(shaped.getWidth(), shaped.getHeight(), inputs.toArray(new ItemStack[0]), result));
                else out.add(new ShapelessRecipes(result, inputs));
            }
            // a page always shows something: a recipe the pack removed reads as an empty one
            if (out.isEmpty()) out.add(new ShapelessRecipes(stack(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BARRIER)), List.of()));
            page.recipes = List.copyOf(out);
            page.level = level;
        }
    }
}
