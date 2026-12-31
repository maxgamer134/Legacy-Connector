package org.kylebeep.legacyconnector.compat.jei;

import static legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.assertMainThread;
import static legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.checkNotEmpty;
import static legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil.checkNotNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayoutDrawable;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import legacyconnector.v1_12_2.mezz.jei.gui.Focus;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil.AnvilRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing.BrewingRecipeWrapper;
import legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.furnace.SmeltingRecipe;
import legacyconnector.v1_12_2.mezz.jei.recipes.RecipeRegistry;
import legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil;
import legacyconnector.v1_12_2.mezz.jei.util.Log;
import legacyconnector.v1_12_2.net.minecraft.inventory.Container;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Helpers;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Page;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.v1_12_2.bridge.GameRecipe1122;

/**
 * JEI 4's recipe registry over what the plugins registered ({@link Jei1122Host}), JEI 4's own categories ({@link VanillaPages}) and the viewer that
 * runs. It is the same for JEI and EMI: a lookup is answered from the recipes here, and what a plugin adds or hides goes on to the viewer.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
final class Jei1122Recipes extends RecipeRegistry {
    /** The shown categories, until something is added or hidden; null when they must be asked again. */
    private static volatile List<IRecipeCategory> visible;

    static void changed() {
        visible = null;
    }

    private static Jei1122Viewer viewer() {
        return Jei1122Host.viewer;
    }

    /** The category with its recipes. */
    private static Page page(IRecipeCategory<?> category) {
        checkNotNull(category, "recipeCategory");
        return page(category.getUid());
    }

    private static Page page(String uid) {
        Page own = Helpers.categoryOf(uid);
        var host = Jei1122Host.current;
        return own != null && host.vanilla.page(uid) == own ? host.vanilla.loaded(uid) : own;
    }

    @Override
    public <V> IFocus<V> createFocus(IFocus.Mode mode, V ingredient) {
        return new Focus<>(mode, ingredient);
    }

    // ------------------------------------------------------------------ wrappers and their handlers

    @Override
    public IRecipeWrapper getRecipeWrapper(Object recipe, String uid) {
        checkNotNull(recipe, "recipe");
        checkNotEmpty(uid, "recipeCategoryUid");
        var host = Jei1122Host.current;
        if (host == null) return null;
        // JEI 4 had no handler for what 1.12.2 did not have: these get their wrapper with the category
        if (recipe instanceof GameRecipe1122 && uid.equals(VanillaRecipeCategoryUid.CRAFTING)) page(uid);
        return host.registry.wrapper(recipe, uid);
    }

    @Override
    public <T> IRecipeHandler<T> getRecipeHandler(Class<? extends T> recipeClass) {
        checkNotNull(recipeClass, "recipeClass");
        var host = Jei1122Host.current;
        return host == null ? null : host.registry.handlerOf(recipeClass, null);
    }

    /** The category of the game's crafting recipes, whose class JEI 4 did not have, and of JEI's own wrapper classes, which need no handler. */
    private static String uidOfOwn(Object recipe) {
        return recipe instanceof GameRecipe1122 ? VanillaRecipeCategoryUid.CRAFTING : recipe instanceof SmeltingRecipe ? VanillaRecipeCategoryUid.SMELTING : recipe instanceof AnvilRecipeWrapper ? VanillaRecipeCategoryUid.ANVIL
                : recipe instanceof BrewingRecipeWrapper ? VanillaRecipeCategoryUid.BREWING : null;
    }

    @Override
    public void addRecipe(Object recipe) {
        checkNotNull(recipe, "recipe");
        assertMainThread();
        var host = Jei1122Host.current;
        if (host == null) return;
        // JEI 4's own handler of the game's crafting recipes went before a mod's for all recipes
        IRecipeHandler handler = recipe instanceof GameRecipe1122 ? null : host.registry.handlerOf(recipe.getClass(), null);
        String uid = handler != null ? handler.getRecipeCategoryUid(recipe) : uidOfOwn(recipe);
        if (uid == null) {
            Log.get().error("Could not determine recipe category for recipe: {}", recipe.getClass());
            return;
        }
        IRecipeWrapper wrapper = getRecipeWrapper(recipe, uid);
        if (wrapper == null) Log.get().debug("No recipe wrapper for recipe: {}", ErrorUtil.getNameForRecipe(recipe));
        else addRecipe(wrapper, uid);
    }

    @Override
    public void addRecipe(IRecipeWrapper wrapper, String uid) {
        checkNotNull(wrapper, "recipe");
        checkNotNull(uid, "recipeCategoryUid");
        assertMainThread();
        Page page = Helpers.categoryOf(uid);
        if (page == null) {
            Log.get().error("No recipe category registered for recipeCategoryUid: {}", uid);
            return;
        }
        if (page.hidden.contains(wrapper)) {
            unhideRecipe(wrapper, uid);
            return;
        }
        try {
            wrapper.getIngredients(new Jei1122Host.Ingredients());
        } catch (RuntimeException | LinkageError e) {
            Log.get().error("Found a broken recipe: {}\n", ErrorUtil.getInfoFromRecipe(wrapper, wrapper), e);
            return;
        }
        var vanilla = Jei1122Host.current.vanilla;
        if (vanilla.page(uid) == page) {
            vanilla.add(uid, wrapper);
            if (viewer() != null && !viewer().addVanilla(wrapper, uid)) Log.get().debug("The recipe viewer has no page for the recipe {} of {}", wrapper.getClass().getName(), uid);
        } else {
            Recipe r = new Recipe(wrapper, page);
            page.add(r);
            if (viewer() != null) viewer().added(page, r);
        }
        changed();
    }

    @Override
    public void removeRecipe(Object recipe) {
        checkNotNull(recipe, "recipe");
        assertMainThread();
        var host = Jei1122Host.current;
        if (host == null) return;
        Set<String> uids = new LinkedHashSet<>();
        for (IRecipeHandler h : host.registry.handlersOf(recipe.getClass())) uids.add(h.getRecipeCategoryUid(recipe));
        if (uids.isEmpty() || recipe instanceof GameRecipe1122) uids.add(uidOfOwn(recipe));
        for (String uid : uids) {
            if (uid == null) continue;
            IRecipeWrapper wrapper = getRecipeWrapper(recipe, uid);
            if (wrapper != null) hideRecipe(wrapper, uid);
        }
    }

    @Override
    public void removeRecipe(IRecipeWrapper wrapper, String uid) {
        hideRecipe(wrapper, uid);
    }

    @Override
    public void addSmeltingRecipe(List<ItemStack> inputs, ItemStack output) {
        checkNotEmpty(inputs, "inputs");
        checkNotEmpty(output, "output");
        addRecipe(new SmeltingRecipe(inputs, output), VanillaRecipeCategoryUid.SMELTING);
    }

    @Override
    public IRecipeWrapper createSmeltingRecipe(List<ItemStack> inputs, ItemStack output) {
        return VanillaRecipes.FACTORY.createSmeltingRecipe(inputs, output);
    }

    @Override
    public IRecipeWrapper createAnvilRecipe(ItemStack leftInput, List<ItemStack> rightInputs, List<ItemStack> outputs) {
        return VanillaRecipes.FACTORY.createAnvilRecipe(leftInput, rightInputs, outputs);
    }

    @Override
    public IRecipeWrapper createBrewingRecipe(List<ItemStack> ingredients, ItemStack potionInput, ItemStack potionOutput) {
        return VanillaRecipes.FACTORY.createBrewingRecipe(ingredients, potionInput, potionOutput);
    }

    // ------------------------------------------------------------------ categories

    @Override
    public IRecipeCategory getRecipeCategory(String uid) {
        Page page = Helpers.categoryOf(uid);
        return page == null ? null : page.legacy;
    }

    /** The categories with something to show, in JEI 4's order: its own, the mods', the information pages. */
    @Override
    public List<IRecipeCategory> getRecipeCategories() {
        var known = visible;
        if (known != null) return known;
        List<IRecipeCategory> out = new ArrayList<>();
        var host = Jei1122Host.current;
        if (host == null) return out;
        Set<String> taken = new LinkedHashSet<>();
        for (Page p : host.categories) taken.add(p.uid);
        for (String uid : VanillaPages.BEFORE_MODS) if (!taken.contains(uid)) shown(host, host.vanilla.page(uid), out);
        for (Page p : host.categories) shown(host, p, out);
        if (!host.info().isEmpty() && !taken.contains(VanillaRecipeCategoryUid.INFORMATION)) shown(host, host.vanilla.page(VanillaRecipeCategoryUid.INFORMATION), out);
        visible = Collections.unmodifiableList(out);
        return visible;
    }

    private static void shown(Jei1122Host host, Page page, List<IRecipeCategory> out) {
        if (page == null || Jei1122Host.categoryHidden(page.uid)) return;
        List<Object> machines = host.registry.catalystsOf(page.uid);
        if (!machines.isEmpty() && machines.stream().noneMatch(Jei1122Overlay::shown)) return;
        // JEI 4's own ones are never empty: making their recipes only to see that would be a waste
        boolean unmade = host.vanilla.page(page.uid) == page && !host.vanilla.isLoaded(page.uid);
        if (unmade || page.anyShown() || !host.pluginRecipes(page).isEmpty()) out.add(page.legacy);
    }

    @Override
    public List<IRecipeCategory> getRecipeCategories(List<String> uids) {
        checkNotNull(uids, "recipeCategoryUids");
        // the shown ones, in the order of the categories and not in that of the question
        return getRecipeCategories().stream().filter(c -> uids.contains(c.getUid())).toList();
    }

    @Override
    public <V> List<IRecipeCategory> getRecipeCategories(IFocus<V> focus) {
        var asked = Focus.check(focus);
        var host = Jei1122Host.current;
        if (host == null) return new ArrayList<>();
        boolean input = asked.getMode() == IFocus.Mode.INPUT;
        List<Object> ids = RecipeIndex.ids(asked.getValue());
        Set<String> uids = new LinkedHashSet<>();
        for (Page p : host.categories) if (!p.index().find(input, ids).isEmpty()) uids.add(p.uid);
        if (input) for (Object id : ids) uids.addAll(host.registry.categoriesOfCatalyst(id));
        // JEI 4's own ones by their recipes here where these are made, else by the viewer's, which also knows categories of modern mods
        List<IRecipeCategory> others = new ArrayList<>();
        if (viewer() == null) {
            for (String uid : VanillaPages.ALL) if (Helpers.categoryOf(uid) != null && !page(uid).index().find(input, ids).isEmpty()) uids.add(uid);
        } else {
            for (IRecipeCategory c : viewer().categoriesOf(asked)) {
                Page own = Helpers.categoryOf(c.getUid());
                if (own == null) others.add(c);
                else if (VanillaPages.ALL.contains(own.uid) && !host.vanilla.isLoaded(own.uid)) uids.add(own.uid);
            }
            for (String uid : VanillaPages.ALL) if (host.vanilla.isLoaded(uid) && !page(uid).index().find(input, ids).isEmpty()) uids.add(uid);
        }
        uids.addAll(host.pluginCategories(asked));
        uids.removeIf(uid -> {
            Page p = Helpers.categoryOf(uid);
            return p == null || !p.hidden.isEmpty() && getRecipeWrappers(p.legacy, asked).isEmpty();
        });
        List<IRecipeCategory> out = new ArrayList<>(getRecipeCategories(List.copyOf(uids)));
        out.addAll(others);
        return out;
    }

    // ------------------------------------------------------------------ recipes

    @Override
    public <T extends IRecipeWrapper> List<T> getRecipeWrappers(IRecipeCategory<T> category) {
        Page page = page(category);
        List<T> out = new ArrayList<>();
        if (page == null) return out;
        for (Recipe r : page.shown()) out.add((T) r.wrapper());
        for (Recipe r : Jei1122Host.current.pluginRecipes(page)) out.add((T) r.wrapper());
        return out;
    }

    @Override
    public <T extends IRecipeWrapper, V> List<T> getRecipeWrappers(IRecipeCategory<T> category, IFocus<V> focus) {
        if (focus == null) return getRecipeWrappers(category);
        Page page = page(category);
        var asked = Focus.check(focus);
        List<T> out = new ArrayList<>();
        if (page == null) return out;
        var host = Jei1122Host.current;
        boolean input = asked.getMode() == IFocus.Mode.INPUT;
        List<Object> ids = RecipeIndex.ids(asked.getValue());
        List<IRecipeWrapper> found = page.index().find(input, ids);
        for (var w : found) if (!page.hidden.contains(w)) out.add((T) w);
        if (input && ids.stream().anyMatch(id -> host.registry.categoriesOfCatalyst(id).contains(page.uid))) {
            // a machine does all recipes of its category; those that take it as an ingredient come first
            Set<IRecipeWrapper> first = Collections.newSetFromMap(new IdentityHashMap<>());
            first.addAll(found);
            for (Recipe r : page.shown()) if (!first.contains(r.wrapper())) out.add((T) r.wrapper());
        }
        for (Recipe r : host.pluginRecipes(page, asked)) out.add((T) r.wrapper());
        return out;
    }

    @Override
    public IRecipeLayoutDrawable createRecipeLayoutDrawable(IRecipeCategory category, IRecipeWrapper wrapper, IFocus focus) {
        Page c = category == null || wrapper == null ? null : Helpers.categoryOf(category.getUid());
        if (c == null) return null;
        Recipe r = new Recipe(wrapper, c);
        return c.layOut(r, focus, Jei1122Host.current.drawable(c, r, focus), 0, 0);
    }

    // ------------------------------------------------------------------ machines and transfer

    @Override
    public List<Object> getRecipeCatalysts(IRecipeCategory category) {
        checkNotNull(category, "recipeCategory");
        var host = Jei1122Host.current;
        List<Object> out = new ArrayList<>();
        if (host != null) for (Object o : host.registry.catalystsOf(category.getUid())) if (Jei1122Overlay.shown(o)) out.add(o);
        return out;
    }

    @Override
    public List<ItemStack> getCraftingItems(IRecipeCategory category) {
        List<ItemStack> out = new ArrayList<>();
        for (Object o : getRecipeCatalysts(category)) if (o instanceof ItemStack s) out.add(s);
        return Collections.unmodifiableList(out);
    }

    @Override
    public List<ItemStack> getCraftingItems(IRecipeCategory category, IFocus focus) {
        List<ItemStack> all = getCraftingItems(category);
        if (focus == null) return all;
        var asked = Focus.check(focus);
        if (asked.getMode() == IFocus.Mode.INPUT && asked.getValue() instanceof ItemStack stack) {
            ItemStack match = Helpers.INGREDIENTS.getIngredientHelper(VanillaTypes.ITEM).getMatch(all, stack);
            if (match != null) return Collections.singletonList(match);
        }
        return all;
    }

    @Override
    public IRecipeTransferHandler getRecipeTransferHandler(Container container, IRecipeCategory category) {
        checkNotNull(container, "container");
        checkNotNull(category, "recipeCategory");
        return Jei1122Transfer.handlerFor(container, category.getUid());
    }

    // ------------------------------------------------------------------ hiding

    @Override
    public void hideRecipe(IRecipeWrapper wrapper, String uid) {
        hide(wrapper, uid, true);
    }

    @Override
    public void unhideRecipe(IRecipeWrapper wrapper, String uid) {
        hide(wrapper, uid, false);
    }

    private static void hide(IRecipeWrapper wrapper, String uid, boolean hide) {
        checkNotNull(wrapper, "recipe");
        checkNotNull(uid, "recipeCategoryUid");
        assertMainThread();
        Page page = Helpers.categoryOf(uid);
        if (page == null || !(hide ? page.hidden.add(wrapper) : page.hidden.remove(wrapper))) return;
        changed();
        var v = viewer();
        if (v == null) return;
        var vanilla = Jei1122Host.current.vanilla;
        if (vanilla.page(uid) == page) {
            if (hide ? !v.removeVanilla(wrapper) : !v.showVanilla(wrapper)) v.twinHidden(wrapper, vanilla.twin(uid, wrapper), hide);
            return;
        }
        var recipes = page.index().of(wrapper);
        // a registry plugin's recipe is in no list, but the viewer may show it
        if (!recipes.isEmpty() || !Jei1122Host.current.registry.registryPlugins.isEmpty()) v.hidden(page, recipes, hide);
    }

    /** The calls without a category mean the crafting recipes. */
    @Override
    public void hideRecipe(IRecipeWrapper wrapper) {
        hideRecipe(wrapper, VanillaRecipeCategoryUid.CRAFTING);
    }

    @Override
    public void unhideRecipe(IRecipeWrapper wrapper) {
        unhideRecipe(wrapper, VanillaRecipeCategoryUid.CRAFTING);
    }

    @Override
    public void hideRecipeCategory(String uid) {
        Helpers.checkKnown(uid);
        Helpers.HIDDEN_CATEGORIES.add(uid);
        changed();
        if (viewer() != null) viewer().categoryHidden(uid, true);
    }

    @Override
    public void unhideRecipeCategory(String uid) {
        Helpers.checkKnown(uid);
        Helpers.HIDDEN_CATEGORIES.remove(uid);
        changed();
        if (viewer() != null) viewer().categoryHidden(uid, false);
    }
}
