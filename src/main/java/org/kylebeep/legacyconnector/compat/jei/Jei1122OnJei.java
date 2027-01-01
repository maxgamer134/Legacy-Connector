package org.kylebeep.legacyconnector.compat.jei;

import com.google.common.collect.ImmutableList;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.VanillaRecipeCategoryUid;
import legacyconnector.v1_12_2.mezz.jei.input.ClickedIngredient;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.components.EditBox;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Helpers;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Page;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/**
 * The running modern JEI for 1.12.2 plugins: through its API where that answers, else from its classes by name (its search field, its switches,
 * its restart). A modern JEI without one of those loses only that answer.
 */
final class Jei1122OnJei implements Jei1122Viewer {
    private static final org.slf4j.Logger LOG = Jei1122Host.LOG;
    private static final java.util.Set<String> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private final Jei1122Bridge bridge;
    private final IJeiRuntime runtime;

    Jei1122OnJei(Jei1122Bridge bridge, IJeiRuntime runtime) {
        this.bridge = bridge;
        this.runtime = runtime;
    }

    private static void failed(String what, Throwable e) {
        if (FAILED.add(what)) LOG.warn("The modern JEI does not answer {}: {}", what, e.toString());
    }

    // ------------------------------------------------------------------ recipes

    private static RecipeType<Recipe> type(Page page) {
        return ((Jei1122Bridge.Category) page).type;
    }

    @Override
    public void added(Page page, Recipe recipe) {
        try {
            runtime.getRecipeManager().addRecipes(type(page), List.of(recipe));
        } catch (RuntimeException e) {
            LOG.debug("JEI refused a 1.12.2 recipe added at runtime to {}: {}", page.uid, e.toString());
        }
    }

    @Override
    public void hidden(Page page, List<Recipe> recipes, boolean hide) {
        try {
            if (hide) runtime.getRecipeManager().hideRecipes(type(page), recipes);
            else runtime.getRecipeManager().unhideRecipes(type(page), recipes);
        } catch (RuntimeException e) {
            LOG.debug("JEI refused to {} a 1.12.2 recipe of {}: {}", hide ? "hide" : "unhide", page.uid, e.toString());
        }
    }

    @Override
    public void categoryHidden(String uid, boolean hide) {
        RecipeType<?> type = bridge.typeOf(uid);
        try {
            if (hide) runtime.getRecipeManager().hideRecipeCategory(type);
            else runtime.getRecipeManager().unhideRecipeCategory(type);
        } catch (RuntimeException e) {
            LOG.debug("JEI refused to {} the 1.12.2 category {}: {}", hide ? "hide" : "unhide", uid, e.toString());
        }
    }

    @Override
    public boolean addVanilla(Object recipe, String uid) {
        return Jei1122Bridge.addRuntimeVanilla(runtime, recipe, uid);
    }

    @Override
    public boolean removeVanilla(Object recipe) {
        return Jei1122Bridge.removeRuntimeVanilla(runtime, recipe);
    }

    @Override
    public boolean showVanilla(Object recipe) {
        return Jei1122Bridge.VANILLA.containsKey(recipe) && Jei1122Bridge.addRuntimeVanilla(runtime, recipe, null);
    }

    @Override
    public void twinHidden(Object wrapper, VanillaPages.Twin twin, boolean hide) {
        RecipeType<?> type = bridge.typeOf(twin.uid());
        if (type != null) hide(type, twin, hide);
    }

    private <T> void hide(RecipeType<T> type, VanillaPages.Twin twin, boolean hide) {
        try {
            var parts = twin.parts();
            boolean made = !parts.made().isEmpty();
            var side = made ? parts.made() : parts.in();
            var focus = side.isEmpty() ? null : focusOn(made ? RecipeIngredientRole.OUTPUT : RecipeIngredientRole.INPUT, side.get(0).get(0));
            List<T> found = focus == null ? List.of() : twins(type, twin, List.of(focus));
            if (found.isEmpty() && (focus == null || !twin.ids().isEmpty())) found = twins(type, twin, List.of()); // the running game makes something else by that name
            if (found.isEmpty()) LOG.debug("The modern JEI has no recipe of {} like the one a 1.12.2 plugin hides or shows: {}", twin.uid(), parts);
            else if (hide) runtime.getRecipeManager().hideRecipes(type, found);
            else runtime.getRecipeManager().unhideRecipes(type, found);
        } catch (RuntimeException e) {
            LOG.debug("JEI refused to {} a recipe of {}: {}", hide ? "hide" : "unhide", twin.uid(), e.toString());
        }
    }

    private <T> List<T> twins(RecipeType<T> type, VanillaPages.Twin twin, List<mezz.jei.api.recipe.IFocus<?>> focuses) {
        var lookup = runtime.getRecipeManager().createRecipeLookup(type).includeHidden();
        try (var recipes = (focuses.isEmpty() ? lookup : lookup.limitFocus(focuses)).get()) {
            return recipes.filter(r -> isTwin(twin, r)).toList();
        }
    }

    /** Whether JEI's recipe is the one; by its slots, which each kind of recipe names in its own way. */
    static boolean isTwin(VanillaPages.Twin twin, Object recipe) {
        var id = recipe instanceof net.minecraft.world.item.crafting.RecipeHolder<?> holder ? holder.id() : null;
        if (!twin.ids().isEmpty()) return twin.is(id, List.of(), List.of());
        var parts = partsOf(recipe);
        return parts != null && twin.is(id, VanillaPages.slots(parts.in()), VanillaPages.slots(parts.made()));
    }

    /** What a recipe of JEI's own takes and makes, slot by slot; null for another. */
    static Jei1122Host.Parts partsOf(Object recipe) {
        if (recipe instanceof net.minecraft.world.item.crafting.RecipeHolder<?> holder) {
            var registries = org.kylebeep.legacyconnector.core.ReloadRecipes.registries();
            List<List<Object>> in = new ArrayList<>();
            for (var i : holder.value().getIngredients()) in.add(List.of((Object[]) i.getItems()));
            return new Jei1122Host.Parts(in, List.of(List.of(holder.value().getResultItem(registries != null ? registries : net.minecraft.core.RegistryAccess.EMPTY))));
        }
        if (recipe instanceof mezz.jei.api.recipe.vanilla.IJeiBrewingRecipe b) {
            return new Jei1122Host.Parts(List.of(List.copyOf(b.getPotionInputs()), List.copyOf(b.getIngredients())), List.of(List.of(b.getPotionOutput())));
        }
        if (recipe instanceof mezz.jei.api.recipe.vanilla.IJeiAnvilRecipe a) {
            return new Jei1122Host.Parts(List.of(List.copyOf(a.getLeftInputs()), List.copyOf(a.getRightInputs())), List.of(List.copyOf(a.getOutputs())));
        }
        if (recipe instanceof mezz.jei.api.recipe.vanilla.IJeiFuelingRecipe f) return new Jei1122Host.Parts(List.of(List.copyOf(f.getInputs())), List.of());
        if (recipe instanceof mezz.jei.api.recipe.vanilla.IJeiIngredientInfoRecipe i) {
            return new Jei1122Host.Parts(List.of(new ArrayList<>(i.getIngredients().stream().map(ITypedIngredient::getIngredient).toList())), List.of());
        }
        return null;
    }

    private mezz.jei.api.recipe.IFocus<?> focusOn(RecipeIngredientRole role, Object modern) {
        var factory = runtime.getJeiHelpers().getFocusFactory();
        if (modern instanceof net.minecraft.world.item.ItemStack s) return factory.createFocus(role, VanillaTypes.ITEM_STACK, s);
        return modern instanceof net.neoforged.neoforge.fluids.FluidStack f ? factory.createFocus(role, NeoForgeTypes.FLUID_STACK, f) : modTypeFocus(factory, role, modern);
    }

    @SuppressWarnings("rawtypes")
    @Override
    public List<IRecipeCategory> categoriesOf(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
        List<IRecipeCategory> out = new ArrayList<>();
        var modern = modernFocus(focus);
        if (modern == null) return out;
        runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(modern)).get()
                .forEach(c -> out.add(c instanceof Jei1122Bridge.Category own ? own.legacy : other(c)));
        return out;
    }

    /** A category of the modern JEI as a legacy plugin sees it. */
    private IRecipeCategory<?> other(mezz.jei.api.recipe.category.IRecipeCategory<?> modern) {
        var type = modern.getRecipeType();
        String uid = type.equals(RecipeTypes.CRAFTING) ? VanillaRecipeCategoryUid.CRAFTING
                : type.equals(RecipeTypes.SMELTING) ? VanillaRecipeCategoryUid.SMELTING
                : type.equals(RecipeTypes.FUELING) ? VanillaRecipeCategoryUid.FUEL
                : type.equals(RecipeTypes.BREWING) ? VanillaRecipeCategoryUid.BREWING
                : type.equals(RecipeTypes.ANVIL) ? VanillaRecipeCategoryUid.ANVIL
                : type.equals(RecipeTypes.INFORMATION) ? VanillaRecipeCategoryUid.INFORMATION
                : type.getUid().toString();
        var own = bridge.vanilla.page(uid);
        return own != null ? own.legacy : new Helpers.OtherCategory(uid, modern.getTitle().getString(), type.getUid().getNamespace(), modern.getWidth(), modern.getHeight());
    }

    /** A legacy focus for the modern JEI, or null when JEI does not run or does not take the ingredient. An enchantment stands for its book. */
    private mezz.jei.api.recipe.IFocus<?> modernFocus(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
        var rt = runtime;
        var role = focus.getMode() == legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode.INPUT ? RecipeIngredientRole.INPUT : RecipeIngredientRole.OUTPUT;
        Object v = focus.getValue();
        if (v instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData data) v = Helpers.INGREDIENTS.getIngredientHelper(data).getCheatItemStack(data);
        var factory = rt.getJeiHelpers().getFocusFactory();
        try {
            if (v instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) {
                return factory.createFocus(role, mezz.jei.api.constants.VanillaTypes.ITEM_STACK, Stacks1122.toModern(s));
            }
            if (v instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) return factory.createFocus(role, NeoForgeTypes.FLUID_STACK, FluidBridge1122.toModern(f));
            return modTypeFocus(factory, role, v);
        } catch (RuntimeException e) {
            LOG.debug("JEI refused a 1.12.2 focus: {}", e.toString());
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static <V> mezz.jei.api.recipe.IFocus<V> modTypeFocus(mezz.jei.api.recipe.IFocusFactory factory, RecipeIngredientRole role, V value) {
        var bridged = (ModIngredientTypes.Bridged<V>) ModIngredientTypes.of(Helpers.INGREDIENTS.getIngredientType(value).getIngredientClass());
        return bridged == null ? null : factory.createFocus(role, bridged.type(), value);
    }

    @Override
    public void show(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<?> focus) {
        var modern = modernFocus(focus);
        if (modern != null) runtime.getRecipesGui().show(modern);
    }

    @Override
    public void showCategories(List<String> uids) {
        List<RecipeType<?>> types = new ArrayList<>();
        for (String uid : uids) {
            RecipeType<?> t = bridge.typeOf(uid);
            if (t != null) types.add(t);
        }
        if (!types.isEmpty()) runtime.getRecipesGui().showTypes(types);
    }

    @Override
    public Object recipeUnderMouse() {
        return firstOf(type -> runtime.getRecipesGui().getIngredientUnderMouse(type).orElse(null));
    }

    // ------------------------------------------------------------------ ingredients

    @Override
    public <V> void listed(Class<V> cls, List<V> list, boolean add) {
        var rt = runtime;
        if (add) {
            try {
                if (legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class.isAssignableFrom(cls)) {
                    List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
                    for (V v : list) if (v instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) items.add(Stacks1122.toModern(s));
                    if (!items.isEmpty()) rt.getIngredientManager().addIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, items);
                } else if (legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class.isAssignableFrom(cls)) {
                    List<net.neoforged.neoforge.fluids.FluidStack> fluids = new ArrayList<>();
                    for (V v : list) if (v instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) fluids.add(FluidBridge1122.toModern(f));
                    if (!fluids.isEmpty()) rt.getIngredientManager().addIngredientsAtRuntime(NeoForgeTypes.FLUID_STACK, fluids);
                } else if (ModIngredientTypes.of(cls) != null && !list.isEmpty()) {
                    @SuppressWarnings("unchecked")
                    var type = ((ModIngredientTypes.Bridged<V>) ModIngredientTypes.of(cls)).type();
                    rt.getIngredientManager().addIngredientsAtRuntime(type, list);
                }
            } catch (RuntimeException e) {
                LOG.debug("JEI refused 1.12.2 ingredients added at runtime: {}", e.toString());
            }
        } else {
            try {
                if (legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class.isAssignableFrom(cls)) {
                    List<net.minecraft.world.item.ItemStack> items = new ArrayList<>();
                    for (V v : list) if (v instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) items.addAll(Jei1122Host.hiddenStacks(s));
                    if (!items.isEmpty()) rt.getIngredientManager().removeIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, items);
                } else if (legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class.isAssignableFrom(cls)) {
                    List<net.neoforged.neoforge.fluids.FluidStack> fluids = new ArrayList<>();
                    for (V v : list) if (v instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) fluids.add(FluidBridge1122.toModern(f));
                    if (!fluids.isEmpty()) rt.getIngredientManager().removeIngredientsAtRuntime(NeoForgeTypes.FLUID_STACK, fluids);
                } else if (ModIngredientTypes.of(cls) != null && !list.isEmpty()) {
                    @SuppressWarnings("unchecked")
                    var type = ((ModIngredientTypes.Bridged<V>) ModIngredientTypes.of(cls)).type();
                    rt.getIngredientManager().removeIngredientsAtRuntime(type, list);
                }
            } catch (RuntimeException e) {
                LOG.debug("JEI refused to remove 1.12.2 ingredients at runtime: {}", e.toString());
            }
        }
    }

    /** The legacy form of an ingredient legacy mods know, or null. */
    static Object legacy(Object modern) {
        Object stack = Jei1122Screens.legacyOf(modern);
        if (stack != null || modern == null) return stack;
        for (var bridged : ModIngredientTypes.all()) if (bridged.cls().isInstance(modern)) return modern;
        return null;
    }

    /** What the function finds first among the ingredient types legacy mods know, as they know it. */
    static Object firstOf(Function<IIngredientType<?>, Object> find) {
        Object found = legacy(find.apply(VanillaTypes.ITEM_STACK));
        if (found == null) found = legacy(find.apply(NeoForgeTypes.FLUID_STACK));
        for (var bridged : ModIngredientTypes.all()) if (found == null) found = legacy(find.apply(bridged.type()));
        return found;
    }

    private static ImmutableList<Object> all(Function<IIngredientType<?>, List<?>> list) {
        var out = ImmutableList.builder();
        List<IIngredientType<?>> types = new java.util.ArrayList<>(List.of(VanillaTypes.ITEM_STACK, NeoForgeTypes.FLUID_STACK));
        for (var bridged : ModIngredientTypes.all()) types.add(bridged.type());
        for (var type : types) {
            for (Object modern : list.apply(type)) {
                Object legacy = legacy(modern);
                if (legacy != null) out.add(legacy);
            }
        }
        return out.build();
    }

    /** Whether the player's list may show the ingredient (no mod and not the player hid it). */
    @SuppressWarnings("unchecked")
    private <V> boolean visible(V ingredient) {
        var rt = runtime;
        try {
            var visibility = rt.getJeiHelpers().getIngredientVisibility();
            if (ingredient instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) return visibility.isIngredientVisible(VanillaTypes.ITEM_STACK, Stacks1122.toModern(s));
            if (ingredient instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) return visibility.isIngredientVisible(NeoForgeTypes.FLUID_STACK, FluidBridge1122.toModern(f));
            for (var bridged : ModIngredientTypes.all()) {
                if (bridged.cls().isInstance(ingredient)) return visibility.isIngredientVisible(((ModIngredientTypes.Bridged<V>) bridged).type(), ingredient);
            }
        } catch (RuntimeException e) {
            LOG.debug("JEI does not say whether {} is visible: {}", ingredient, e.toString());
        }
        return true;
    }

    @Override
    public boolean shows(Object ingredient) {
        return visible(ingredient);
    }

    @Override
    public ImmutableList<Object> filtered() {
        return all(type -> runtime.getIngredientFilter().getFilteredIngredients(type));
    }

    @Override
    public ImmutableList<Object> visible() {
        return all(type -> runtime.getIngredientListOverlay().getVisibleIngredients(type));
    }

    // ------------------------------------------------------------------ the list and the bookmarks

    @Override
    public boolean listDisplayed() {
        return runtime.getIngredientListOverlay().isListDisplayed();
    }

    @Override
    public Object listUnderMouse() {
        return runtime.getIngredientListOverlay().getIngredientUnderMouse().map(t -> legacy(t.getIngredient())).orElse(null);
    }

    @Override
    public ClickedIngredient<?> listAt(int mouseX, int mouseY) {
        return at(runtime.getIngredientListOverlay(), mouseX, mouseY, runtime.getIngredientListOverlay().getIngredientUnderMouse().orElse(null));
    }

    @Override
    public Object bookmarkUnderMouse() {
        return runtime.getBookmarkOverlay().getIngredientUnderMouse().map(t -> legacy(t.getIngredient())).orElse(null);
    }

    @Override
    public ClickedIngredient<?> bookmarkAt(int mouseX, int mouseY) {
        return at(runtime.getBookmarkOverlay(), mouseX, mouseY, runtime.getBookmarkOverlay().getIngredientUnderMouse().orElse(null));
    }

    @Override
    public boolean bookmark(Object ingredient) {
        return Jei1122Screens.bookmark(ingredient);
    }

    /** The API only tells the ingredient under the real mouse, without its place; JEI's own class takes a position. */
    private static ClickedIngredient<?> at(Object overlay, int mouseX, int mouseY, ITypedIngredient<?> underMouse) {
        try {
            var found = (Stream<?>) Declared.publicMethod(overlay.getClass(), "getIngredientUnderMouse", double.class, double.class).invoke(overlay, (double) mouseX, (double) mouseY);
            Object clickable = found.findFirst().orElse(null);
            if (clickable == null) return null;
            Class<?> type = Class.forName("mezz.jei.gui.input.IClickableIngredientInternal", false, overlay.getClass().getClassLoader());
            var typed = (ITypedIngredient<?>) type.getMethod("getTypedIngredient").invoke(clickable);
            Method over = type.getMethod("isMouseOver", double.class, double.class);
            Object legacy = legacy(typed.getIngredient());
            return legacy == null ? null : ClickedIngredient.create(legacy, Jei1122Overlay.area((x, y) -> (boolean) over.invoke(clickable, (double) x, (double) y), mouseX, mouseY));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed("what is at a position of its lists", e);
            Object legacy = underMouse == null ? null : legacy(underMouse.getIngredient());
            return legacy == null ? null : ClickedIngredient.create(legacy, null);
        }
    }

    // ------------------------------------------------------------------ search

    private Object fieldOwner;
    private Field field;

    @Override
    public String searchText() {
        return runtime.getIngredientFilter().getFilterText();
    }

    @Override
    public void searchText(String text) {
        runtime.getIngredientFilter().setFilterText(text);
    }

    /** This JEI has ended (a world was left): its list goes with it. */
    void ended() {
        fieldOwner = null;
        field = null;
    }

    @Override // the modern list's search field, or null when it is not found
    public EditBox searchField() {
        Object overlay = runtime.getIngredientListOverlay();
        try {
            if (fieldOwner != overlay) {
                Field found = null;
                for (Field f : overlay.getClass().getDeclaredFields()) if (EditBox.class.isAssignableFrom(f.getType())) found = f;
                if (found != null) found.setAccessible(true);
                else failed("where its search field is", new NoSuchFieldException(overlay.getClass().getName()));
                field = found;
                fieldOwner = overlay;
            }
            return field == null ? null : (EditBox) field.get(overlay);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed("where its search field is", e);
            return null;
        }
    }

    // ------------------------------------------------------------------ switches

    private static Object internal(String getter) throws ReflectiveOperationException {
        return Class.forName("mezz.jei.common.Internal").getMethod(getter).invoke(null);
    }

    private static Method switchMethod(String name) throws ReflectiveOperationException {
        return Class.forName("mezz.jei.common.config.IClientToggleState").getMethod(name);
    }

    @Override
    public boolean toggle(String getter, boolean otherwise) {
        try {
            return (boolean) switchMethod(getter).invoke(internal("getClientToggleState"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed(getter, e);
            return otherwise;
        }
    }

    @Override
    public void switchToggle(String method) {
        try {
            switchMethod(method).invoke(internal("getClientToggleState"));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed(method, e);
        }
    }

    @Override
    public String formattedModName(String modId, String standard) {
        var names = runtime.getJeiHelpers().getModIdHelper();
        if (!names.isDisplayingModNameEnabled()) return null;
        String name = names.getFormattedModNameForModId(modId);
        return name != null && name.contains(modId) ? name : standard;
    }

    @Override
    public void restart() {
        try {
            Class.forName("mezz.jei.common.Internal").getMethod("restartJei").invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            failed("a restart (the ingredients a mod changed show after the next world join)", e);
        }
    }
}
