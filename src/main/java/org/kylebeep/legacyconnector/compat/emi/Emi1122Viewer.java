package org.kylebeep.legacyconnector.compat.emi;

import com.google.common.collect.ImmutableList;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.input.ClickedIngredient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Page;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Overlay;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Viewer;
import org.kylebeep.legacyconnector.compat.jei.VanillaPages;
import org.kylebeep.legacyconnector.compat.jei.VanillaRecipes;

/**
 * EMI for 1.12.2 plugins while the game runs. What they hide or add shows after EMI has reloaded, which this asks for once they have been quiet for
 * a moment: a mod that hides by game stage does it for hundreds of entries at once.
 */
final class Emi1122Viewer implements Jei1122Viewer {
    /** Client ticks without another change before EMI reloads. */
    private static final int QUIET = 10;

    private final Emi1122Host host;
    private boolean starting;
    /** Ticks since the last change, -1 when nothing waits. */
    private int waiting = -1;

    /** Recipes for the viewer's own categories, added while the game runs; and those hidden, these or registered ones. */
    private final Map<Object, VanillaRecipes.Modern> vanilla = new IdentityHashMap<>();
    private final List<Object> vanillaOrder = new ArrayList<>();
    private final Set<Object> vanillaHidden = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
    /** Recipes of EMI's own (the game's, a data pack's) that are hidden, by the wrapper the plugin hid. */
    private final Map<Object, VanillaPages.Twin> twins = new IdentityHashMap<>();
    private final List<EmiStack> listed = new ArrayList<>(), unlisted = new ArrayList<>();
    private volatile Map<Object, List<EmiStack>> hidden = Map.of();

    Emi1122Viewer(Emi1122Host host) {
        this.host = host;
    }

    /**
     * The plugins are asked again: what they changed before is gone, and what they change now is in the registration that follows. A change that
     * comes later, even while that registration runs, waits for the next reload.
     */
    void starting(boolean now) {
        starting = now;
        if (!now) return;
        waiting = -1;
        vanilla.clear();
        vanillaOrder.clear();
        vanillaHidden.clear();
        twins.clear();
        listed.clear();
        unlisted.clear();
    }

    /** Everything changed until now is in the registration that begins. */
    void registering() {
        waiting = -1;
    }

    private void changed() {
        if (!starting) waiting = 0;
    }

    void tick() {
        if (waiting < 0 || ++waiting < QUIET || !EmiInside.loaded()) return;
        waiting = -1;
        host.refreshNext();
        EmiInside.reload();
    }

    // ------------------------------------------------------------------ recipes

    @Override
    public void added(Page page, Recipe recipe) {
        changed();
    }

    @Override
    public void hidden(Page page, List<Recipe> recipes, boolean hide) {
        changed();
    }

    @Override
    public void categoryHidden(String uid, boolean hide) {
        changed();
    }

    @Override
    public boolean addVanilla(Object recipe, String uid) {
        if (recipe == null) return false;
        if (!vanilla.containsKey(recipe)) {
            VanillaRecipes.Modern modern;
            try {
                modern = VanillaRecipes.modern(recipe, uid, 1_000_000 + vanillaOrder.size());
            } catch (RuntimeException | LinkageError e) {
                modern = null;
            }
            if (modern == null) return false;
            vanilla.put(recipe, modern);
            vanillaOrder.add(recipe);
            vanillaHidden.remove(recipe);
            changed();
        } else {
            showVanilla(recipe);
        }
        return true;
    }

    @Override
    public boolean removeVanilla(Object recipe) {
        if (!vanilla.containsKey(recipe) && !host.vanilla.isRegistered(recipe)) return false;
        if (vanillaHidden.add(recipe)) changed();
        return true;
    }

    @Override
    public boolean showVanilla(Object recipe) {
        if (!vanillaHidden.remove(recipe)) return vanilla.containsKey(recipe) || host.vanilla.isRegistered(recipe);
        changed();
        return true;
    }

    @Override
    public void twinHidden(Object wrapper, VanillaPages.Twin recipe, boolean hide) {
        if (hide ? twins.put(wrapper, recipe) == null : twins.remove(wrapper) != null) changed();
    }

    /** Whether a plugin hid this recipe of EMI's own. */
    java.util.function.Predicate<EmiRecipe> hiddenTwins() {
        Map<EmiRecipeCategory, Map<Object, List<VanillaPages.Twin>>> known = new IdentityHashMap<>();
        for (var twin : twins.values()) {
            var category = host.categoryOf(twin.uid());
            var byKey = known.computeIfAbsent(category, k -> new java.util.HashMap<>());
            Set<Object> keys = new java.util.HashSet<>(twin.ids());
            if (keys.isEmpty()) for (var slot : twin.parts().in()) for (Object o : slot) keys.add(kind(o));
            for (Object key : keys) byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(twin);
        }
        return known.isEmpty() ? null : recipe -> {
            var byKey = known.get(recipe.getCategory());
            if (byKey == null) return false;
            if (recipe.getId() != null && byKey.containsKey(recipe.getId())) return true;
            var in = Emi1122Stacks.slots(recipe.getInputs());
            if (in.isEmpty()) return false;
            List<List<Object>> made = null;
            for (Object o : in.get(0)) {
                for (var twin : byKey.getOrDefault(kind(o), List.of())) {
                    if (made == null) made = Emi1122Stacks.slots(recipe.getOutputs());
                    if (twin.is(recipe.getId(), in, made)) return true;
                }
            }
            return false;
        };
    }

    private static Object kind(Object stack) {
        return stack instanceof net.minecraft.world.item.ItemStack s ? s.getItem() : stack instanceof net.neoforged.neoforge.fluids.FluidStack f ? f.getFluid() : stack.getClass();
    }

    boolean vanillaHidden(Object recipe) {
        return vanillaHidden.contains(recipe);
    }

    List<Map.Entry<Object, VanillaRecipes.Modern>> vanillaAdded() {
        List<Map.Entry<Object, VanillaRecipes.Modern>> out = new ArrayList<>();
        for (Object o : vanillaOrder) if (!vanillaHidden.contains(o)) out.add(Map.entry(o, vanilla.get(o)));
        return out;
    }

    private static List<EmiRecipe> recipesFor(IFocus<?> focus) {
        EmiStack stack = Emi1122Stacks.ofLegacy(focus.getValue());
        if (stack.isEmpty()) return List.of();
        var manager = EmiApi.getRecipeManager();
        return focus.getMode() == IFocus.Mode.INPUT ? manager.getRecipesByInput(stack) : manager.getRecipesByOutput(stack);
    }

    @SuppressWarnings("rawtypes")
    @Override
    public List<IRecipeCategory> categoriesOf(IFocus<?> focus) {
        Set<EmiRecipeCategory> found = new LinkedHashSet<>();
        for (EmiRecipe r : recipesFor(focus)) found.add(r.getCategory());
        List<IRecipeCategory> out = new ArrayList<>();
        for (var c : found) out.add(host.legacyOf(c));
        return out;
    }

    @Override
    public void show(IFocus<?> focus) {
        EmiStack stack = Emi1122Stacks.ofLegacy(focus.getValue());
        if (stack.isEmpty()) return;
        if (focus.getMode() == IFocus.Mode.INPUT) EmiApi.displayUses(stack);
        else EmiApi.displayRecipes(stack);
    }

    @Override
    public void showCategories(List<String> uids) {
        List<EmiRecipeCategory> out = new ArrayList<>();
        for (String uid : uids) {
            var category = host.categoryOf(uid);
            if (category != null) out.add(category);
        }
        if (!out.isEmpty()) EmiInside.show(out);
    }

    // ------------------------------------------------------------------ the list

    @Override
    public <V> void listed(Class<V> cls, List<V> ingredients, boolean add) {
        List<EmiStack> stacks = new ArrayList<>();
        for (V v : ingredients) {
            if (!add && v instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s && !s.isEmpty()) stacks.addAll(Emi1122Stacks.of(Jei1122Host.hiddenStacks(s)));
            else stacks.add(Emi1122Stacks.ofLegacy(v));
        }
        if (note(stacks, add ? unlisted : listed, add ? listed : unlisted)) changed();
    }

    /** Takes the stacks out of one list and puts them into the other; false when nothing changed. */
    static boolean note(List<EmiStack> stacks, List<EmiStack> from, List<EmiStack> to) {
        Set<Object> keys = new java.util.HashSet<>();
        for (EmiStack s : stacks) if (!s.isEmpty()) keys.add(s.getKey());
        boolean changed = from.removeIf(old -> keys.contains(old.getKey()) && stacks.stream().anyMatch(s -> EmiInside.same(s, old)));
        Map<Object, List<EmiStack>> known = new java.util.HashMap<>();
        for (EmiStack s : to) known.computeIfAbsent(s.getKey(), k -> new ArrayList<>()).add(s);
        for (EmiStack s : stacks) {
            var alike = known.computeIfAbsent(s.getKey(), k -> new ArrayList<>());
            if (s.isEmpty() || alike.stream().anyMatch(o -> EmiInside.same(o, s))) continue;
            alike.add(s);
            changed |= to.add(s);
        }
        return changed;
    }

    List<EmiStack> listed() {
        return List.copyOf(listed);
    }

    List<EmiStack> unlisted() {
        return List.copyOf(unlisted);
    }

    /** What the running EMI was told to hide. */
    void hidden(Map<Object, List<EmiStack>> byKey) {
        hidden = byKey;
    }

    @Override
    public boolean shows(Object ingredient) {
        EmiStack stack = Emi1122Stacks.ofLegacy(ingredient);
        return stack.isEmpty() || !Emi1122Host.among(hidden, stack);
    }

    @Override
    public boolean listDisplayed() {
        return EmiInside.config("enabled", true) && EmiInside.listVisible("INDEX");
    }

    private static int[] mouse() {
        var mc = Minecraft.getInstance();
        var window = mc.getWindow();
        return new int[] {(int) (mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth()),
                (int) (mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight())};
    }

    /** What lies at a position of one of EMI's lists ({@code kind}), or beside them all for null. */
    private static EmiIngredient under(String kind, int x, int y) {
        if (!java.util.Objects.equals(kind, EmiInside.listAt(x, y))) return EmiStack.EMPTY;
        return EmiApi.getHoveredStack(x, y, false).getStack();
    }

    private static Object legacyUnder(String kind) {
        int[] at = mouse();
        return Emi1122Stacks.legacy(under(kind, at[0], at[1]));
    }

    private static ClickedIngredient<?> clicked(String kind, int x, int y) {
        EmiIngredient found = under(kind, x, y);
        Object legacy = Emi1122Stacks.legacy(found);
        if (legacy == null) return null;
        try {
            return ClickedIngredient.create(legacy, Jei1122Overlay.area((a, b) -> under(kind, a, b) == found, x, y));
        } catch (ReflectiveOperationException e) {
            return ClickedIngredient.create(legacy, null);
        }
    }

    @Override
    public Object recipeUnderMouse() {
        var screen = Minecraft.getInstance().screen;
        return screen != null && screen.getClass().getName().equals("dev.emi.emi.screen.RecipeScreen") ? legacyUnder(null) : null;
    }

    @Override
    public Object bookmarkUnderMouse() {
        return legacyUnder("FAVORITES");
    }

    @Override
    public ClickedIngredient<?> bookmarkAt(int mouseX, int mouseY) {
        return clicked("FAVORITES", mouseX, mouseY);
    }

    @Override
    public boolean bookmark(Object ingredient) {
        EmiStack stack = Emi1122Stacks.ofLegacy(ingredient);
        return !stack.isEmpty() && EmiInside.favorite(stack);
    }

    @Override
    public Object listUnderMouse() {
        return legacyUnder("INDEX");
    }

    @Override
    public ClickedIngredient<?> listAt(int mouseX, int mouseY) {
        return clicked("INDEX", mouseX, mouseY);
    }

    private static ImmutableList<Object> legacy(List<EmiIngredient> stacks) {
        var out = ImmutableList.builder();
        for (EmiIngredient i : stacks) {
            Object o = Emi1122Stacks.legacy(i);
            if (o != null) out.add(o);
        }
        return out.build();
    }

    @Override
    public ImmutableList<Object> filtered() {
        return legacy(EmiInside.searched());
    }

    @Override
    public ImmutableList<Object> visible() {
        return legacy(EmiInside.page());
    }

    @Override
    public String searchText() {
        return EmiApi.getSearchText();
    }

    @Override
    public void searchText(String text) {
        EmiApi.setSearchText(text == null ? "" : text);
    }

    @Override
    public EditBox searchField() {
        return EmiInside.searchField();
    }

    // ------------------------------------------------------------------ switches

    /** JEI's switches by the names of its getters; EMI has no edit mode. */
    @Override
    public boolean toggle(String getter, boolean otherwise) {
        return switch (getter) {
            case "isOverlayEnabled" -> EmiInside.config("enabled", otherwise);
            case "isBookmarkOverlayEnabled" -> EmiInside.listVisible("FAVORITES");
            case "isCheatItemsEnabled" -> EmiApi.isCheatMode();
            default -> otherwise;
        };
    }

    @Override
    public void switchToggle(String method) {
        if (method.equals("toggleOverlayEnabled")) EmiInside.toggleVisible();
    }

    @Override
    public String formattedModName(String modId, String standard) {
        return EmiInside.config("appendModId", true) ? standard : null;
    }

    @Override
    public void restart() {
        waiting = -1;
        EmiInside.reload();
    }
}
