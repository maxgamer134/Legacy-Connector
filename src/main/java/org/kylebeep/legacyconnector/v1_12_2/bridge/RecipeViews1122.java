package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.item.crafting.IRecipe;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;

/** All crafting recipes of the running game as 1.12.2 mods see them, and which of the game's recipes each one is. */
public final class RecipeViews1122 {
    private RecipeViews1122() {}

    /** The recipes of the 1.12.2 registry first, then those only the running game has (of modern mods, data packs and versions after 1.12.2). */
    public static List<IRecipe> crafting(RecipeManager manager) {
        List<IRecipe> out = new ArrayList<>();
        Set<ResourceLocation> known = new HashSet<>();
        for (IRecipe r : legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.REGISTRY) {
            if (r == null || !known.addAll(idsOf(r)) && r instanceof GameRecipe1122 || GameRecipes1122.gone(r)) continue;
            out.add(r);
        }
        if (manager == null) return out;
        for (var holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!holder.value().isSpecial() && known.add(holder.id())) out.add(GameRecipe1122.view(holder));
        }
        return out;
    }

    /** The ids the recipe may have in the running game; one that did not become a recipe there has ids nothing has. */
    public static Set<ResourceLocation> idsOf(IRecipe recipe) {
        if (recipe instanceof GameRecipe1122 view) return Set.of(view.mcc$holder().id());
        Set<ResourceLocation> out = new LinkedHashSet<>(GameRecipes1122.idsOf(recipe));
        var name = recipe.getRegistryName();
        if (name == null || !out.isEmpty()) return out;
        add(out, UnitIds1122.modernModId(name.getNamespace()), Ids.normalizePath(name.getPath()).replace('/', '_') + "_code");
        add(out, UnitIds1122.own(name.getNamespace()), name.getPath());
        return out;
    }

    /** The recipe as the running game has it, or null: one made in code has another name there than in the 1.12.2 registry. */
    public static RecipeHolder<?> holder(RecipeManager manager, IRecipe recipe) {
        if (manager == null || recipe == null) return null;
        for (ResourceLocation id : idsOf(recipe)) {
            var holder = manager.byKey(id).orElse(null);
            if (holder != null) return holder;
        }
        return null;
    }

    /** The recipe of the running game as 1.12.2 mods know it: their own or the registry's entry, else a view of it. */
    public static IRecipe legacy(RecipeHolder<?> holder) {
        for (IRecipe r : legacyconnector.v1_12_2.net.minecraft.item.crafting.CraftingManager.REGISTRY) {
            if (r != null && idsOf(r).contains(holder.id())) return r;
        }
        return holder.value() instanceof net.minecraft.world.item.crafting.CraftingRecipe ? GameRecipe1122.view(holder) : null;
    }

    /** {@link #holder} of each; what the game does not have is left out. */
    public static List<RecipeHolder<?>> holders(RecipeManager manager, Iterable<? extends IRecipe> recipes) {
        List<RecipeHolder<?>> out = new ArrayList<>();
        if (recipes == null) return out;
        for (IRecipe recipe : recipes) {
            var holder = holder(manager, recipe);
            if (holder != null) out.add(holder);
        }
        return out;
    }

    private static void add(Set<ResourceLocation> out, String namespace, String path) {
        var id = ResourceLocation.tryBuild(namespace, path);
        if (id != null) out.add(id);
    }
}
