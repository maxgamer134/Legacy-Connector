package org.kylebeep.legacyconnector.compat.nei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.codechicken.nei.recipe.BrewingRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.FireworkRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.FuelRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.FurnaceRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiCraftingRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.GuiUsageRecipe;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ICraftingHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.IUsageHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ProfilerRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ShapedRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.ShapelessRecipeHandler;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;

/**
 * The recipe handlers, kept where NEI kept them: in the public lists of {@link GuiCraftingRecipe} and {@link GuiUsageRecipe}. Mods register through
 * NEI's API, but they also walk those lists, add to them and take handlers out, so the lists are what the recipe viewers show, and there is no
 * second one.
 */
final class NeiHandlers {
    /** NEI's own handlers: in the lists for the mods that look for them there; their recipes are the viewer's own categories. */
    private static final Set<Class<?>> STOCK = Set.of(ShapedRecipeHandler.class, ShapelessRecipeHandler.class, FireworkRecipeHandler.class,
            FurnaceRecipeHandler.class, BrewingRecipeHandler.class, FuelRecipeHandler.class, ProfilerRecipeHandler.class);
    /** Handler classes that are in a list several times with different recipes (one class for all machines of a mod, put there directly). */
    private static final Set<Class<?>> SHARED = ConcurrentHashMap.newKeySet();
    /** The pages made for handlers that are not NEI's template, by key. */
    private static final Map<String, PlainHandler> PLAIN = new HashMap<>();
    /** Keys of the handlers that are only in the list for uses. */
    private static volatile Set<String> usesOnly = Set.of();

    private NeiHandlers() {}

    static boolean stock(Object handler) {
        return STOCK.contains(handler.getClass());
    }

    /** NEI took one handler of a kind for each list. */
    static synchronized void register(ICraftingHandler handler) {
        if (handler != null && absent(crafting(), handler)) GuiCraftingRecipe.craftinghandlers.add(handler);
    }

    static synchronized void register(IUsageHandler handler) {
        if (handler != null && absent(usage(), handler)) GuiUsageRecipe.usagehandlers.add(handler);
    }

    private static boolean absent(List<?> list, Object handler) {
        String kind = kind(handler);
        for (Object other : list) if (kind(other).equals(kind)) return false;
        return true;
    }

    /** What NEI told handlers apart by: the class, in later builds the id a handler gives itself; for one the layer made, what it stands for. */
    private static String kind(Object handler) {
        if (handler instanceof NeiBridge.Owned) return NeiBridge.keyName(handler);
        String id = ownId(handler);
        return id == null ? handler.getClass().getName() : id;
    }

    private static String ownId(Object handler) {
        try {
            String id = ((IRecipeHandler) handler).getHandlerId();
            return id == null || id.equals(handler.getClass().getName()) ? null : id;
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    static List<ICraftingHandler> crafting() {
        return copy(Arrays.asList(GuiCraftingRecipe.craftinghandlers, GuiCraftingRecipe.serialCraftingHandlers));
    }

    static List<IUsageHandler> usage() {
        return copy(Arrays.asList(GuiUsageRecipe.usagehandlers, GuiUsageRecipe.serialUsageHandlers));
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> copy(List<ArrayList<T>> lists) {
        List<T> out = new ArrayList<>();
        for (ArrayList<T> list : lists) if (list != null) for (Object o : list.toArray()) if (o != null) out.add((T) o);
        return out;
    }

    /** The handlers that get a category: those of the crafting list, then those that are only in the list for uses. */
    static synchronized List<TemplateRecipeHandler> shown() {
        List<ICraftingHandler> crafting = crafting();
        List<IUsageHandler> usage = usage();
        share(crafting);
        share(usage);
        Map<String, IUsageHandler> uses = new LinkedHashMap<>();
        for (IUsageHandler h : usage) if (!stock(h)) uses.putIfAbsent(NeiBridge.keyName(h), h);
        Map<String, TemplateRecipeHandler> out = new LinkedHashMap<>();
        for (ICraftingHandler h : crafting) {
            if (stock(h)) continue;
            String key = NeiBridge.keyName(h);
            if (!out.containsKey(key)) out.put(key, h instanceof TemplateRecipeHandler t ? t : plain(key, h, uses.get(key)));
        }
        Set<String> only = new HashSet<>();
        for (var e : uses.entrySet()) {
            if (out.containsKey(e.getKey())) continue;
            only.add(e.getKey());
            out.put(e.getKey(), e.getValue() instanceof TemplateRecipeHandler t ? t : plain(e.getKey(), null, e.getValue()));
        }
        usesOnly = only;
        return new ArrayList<>(out.values());
    }

    /** The handlers asked for uses. */
    static List<TemplateRecipeHandler> shownForUses() {
        Set<String> uses = new HashSet<>();
        List<TemplateRecipeHandler> shown = shown();
        for (IUsageHandler h : usage()) uses.add(NeiBridge.keyName(h));
        shown.removeIf(h -> !uses.contains(NeiBridge.keyName(h)));
        return shown;
    }

    /** Whether the handler was registered for uses and not for recipes: NEI never asked it what makes an item. */
    static boolean onlyForUses(Object handler) {
        Set<String> only = usesOnly;
        return !only.isEmpty() && only.contains(NeiBridge.keyName(handler));
    }

    private static PlainHandler plain(String key, ICraftingHandler crafting, IUsageHandler usage) {
        PlainHandler page = PLAIN.get(key);
        if (page == null || page.crafting != crafting || page.usage != usage) PLAIN.put(key, page = new PlainHandler(crafting, usage));
        return page;
    }

    private static void share(Collection<?> handlers) {
        Map<Class<?>, String> first = new HashMap<>();
        for (Object h : handlers) {
            if (h instanceof NeiBridge.Owned || stock(h) || SHARED.contains(h.getClass())) continue;
            String name = nameIn(h), other = first.putIfAbsent(h.getClass(), name);
            if (other != null && !other.equals(name)) SHARED.add(h.getClass());
        }
    }

    /** What tells a handler from the others of its class; null where the class is enough. */
    static String part(Object handler) {
        return SHARED.isEmpty() || !SHARED.contains(handler.getClass()) ? null : nameIn(handler);
    }

    private static String nameIn(Object handler) {
        String id = ownId(handler);
        if (id != null) return id;
        if (!(handler instanceof IRecipeHandler h)) return "";
        try {
            id = h.getOverlayIdentifier();
            if (id == null) id = h.getRecipeName();
        } catch (RuntimeException | LinkageError e) {
            // a handler that cannot say it now
        }
        return id == null ? "" : id;
    }

    /** The mod's own class of a handler: for a {@link PlainHandler} that of the handler it shows. */
    static Class<?> ownClass(Object handler) {
        return handler instanceof PlainHandler p ? p.source().getClass() : handler.getClass();
    }

    // Following changes: the lists are plain ones, so they are compared with what they held.

    private static NeiViewer followed;
    private static List<Object> held = List.of();

    /** Tells the viewer when a mod changed the lists since it last looked. Client thread, each tick. */
    static void follow(NeiViewer viewer) {
        if (viewer == null) {
            followed = null;
            held = List.of();
            return;
        }
        if (viewer == followed && holds()) return;
        followed = viewer;
        List<Object> now = new ArrayList<>(crafting());
        now.add(null);
        now.addAll(usage());
        held = now;
        viewer.refreshHandlers();
    }

    private static boolean holds() {
        int at = holds(GuiCraftingRecipe.craftinghandlers, 0);
        at = holds(GuiCraftingRecipe.serialCraftingHandlers, at);
        if (at < 0 || at >= held.size() || held.get(at) != null) return false;
        at = holds(GuiUsageRecipe.usagehandlers, at + 1);
        return holds(GuiUsageRecipe.serialUsageHandlers, at) == held.size();
    }

    private static int holds(List<?> list, int at) {
        if (at < 0 || list == null) return at;
        try {
            for (int i = 0; i < list.size(); i++) {
                Object o = list.get(i);
                if (o == null) continue;
                if (at >= held.size() || held.get(at) != o) return -1;
                at++;
            }
            return at;
        } catch (IndexOutOfBoundsException e) {
            return -1; // a mod is changing it on another thread
        }
    }
}
