package org.kylebeep.legacyconnector.compat.farmersdelight;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.bridge.BlockBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Farmer's Delight Legacy 1.12.2 as the API library of the native Farmer's Delight 1.21.1; keyed by class names, easy to remove).
 * The 1.12.2 add-ons (Twilight Delight Legacy and others) register their cooking pot and cutting board recipes, heat sources and knives
 * through the old mod's API; the old mod does not run (the native mod of the same id replaces it, its jar is an API library), so nothing
 * would use them. What they registered becomes the native mod's data:
 * <ul>
 *   <li>cooking pot recipes ({@code CookingPotRecipeApi}, {@code CookingPotRecipeManager}) are {@code farmersdelight:cooking} recipes;</li>
 *   <li>cutting board recipes ({@code CuttingBoardRecipeApi}) are {@code farmersdelight:cutting} recipes (a knife recipe takes
 *       {@code c:tools/knife}, so every knife of the pack cuts it);</li>
 *   <li>blocks a heat source predicate accepts ({@code HeatSourceApi}) and the add-ons' stoves are in {@code farmersdelight:heat_sources};</li>
 *   <li>the add-ons' knives (the old mod's knife classes) are in {@code c:tools/knife} and {@code farmersdelight:tools/knives}.</li>
 * </ul>
 * Recipes for the old mod's own items are left out: the native mod has its own.
 */
public final class FarmersDelightNative1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/FarmersDelight");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String OLD = "com.wdcftgg.farmersdelightlegacy.";
    private static final String[] PREFIXES = {"legacyconnector_relocated.sbs_1_12_2.", ""};
    private static final String NATIVE = "farmersdelight";

    private FarmersDelightNative1122() {}

    /** The generated data: recipes and tags (server data pack). */
    public static void data(Map<String, Supplier<byte[]>> out) {
        if (!net.neoforged.fml.ModList.get().isLoaded(NATIVE)) return;
        Class<?> cookingManager = type("common.recipe.manager.CookingPotRecipeManager");
        if (cookingManager == null) return; // no Farmer's Delight Legacy API library
        int cooking = 0, cutting = 0, heat = 0, knives = 0;
        try {
            cooking = cooking(cookingManager, out);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LOG.warn("Farmer's Delight Legacy cooking pot recipes could not be read: {}", ex.toString());
        }
        try {
            Class<?> cuttingManager = type("common.recipe.manager.CuttingBoardRecipeManager");
            if (cuttingManager != null) cutting = cutting(cuttingManager, out);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            LOG.warn("Farmer's Delight Legacy cutting board recipes could not be read: {}", ex.toString());
        }
        try {
            heat = heatSources(out);
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("Farmer's Delight Legacy heat sources could not be read: {}", ex.toString());
        }
        try {
            knives = knives(out);
        } catch (RuntimeException | LinkageError ex) {
            LOG.warn("Farmer's Delight Legacy knives could not be read: {}", ex.toString());
        }
        if (cooking + cutting + heat + knives > 0) {
            LOG.info("Farmer's Delight Legacy add-ons on the native Farmer's Delight: {} cooking pot recipe(s), {} cutting board recipe(s), {} heat source block(s), {} knife item(s)",
                    cooking, cutting, heat, knives);
        }
    }

    // ------------------------------------------------------------------ cooking pot

    private static int cooking(Class<?> manager, Map<String, Supplier<byte[]>> out) throws ReflectiveOperationException {
        Object list = manager.getMethod("getRecipes").invoke(null);
        if (!(list instanceof Collection<?> recipes)) return 0;
        int n = 0;
        for (Object r : recipes) {
            try {
                JsonObject json = cookingRecipe(r);
                if (json == null) continue;
                String id = path(call(r, "getRecipeId"), n);
                put(out, "data/legacyconnector/recipe/farmersdelight_legacy/cooking/" + id + ".json", json);
                n++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                LOG.debug("Cooking pot recipe {} skipped: {}", r, ex.toString());
            }
        }
        return n;
    }

    private static JsonObject cookingRecipe(Object r) throws ReflectiveOperationException {
        JsonObject result = stackJson(call(r, "getResultStack"), "id");
        if (result == null || ownItem(result.get("id").getAsString())) return null;
        JsonArray ingredients = new JsonArray();
        Object entries = call(r, "getIngredients");
        if (entries instanceof Collection<?> list) {
            for (Object e : list) {
                JsonElement ing = cookingIngredient(e);
                if (ing == null) return null; // an ingredient nothing on 1.21.1 matches: the recipe could never be made
                ingredients.add(ing);
            }
        }
        if (ingredients.isEmpty()) return null;
        JsonObject o = new JsonObject();
        o.addProperty("type", "farmersdelight:cooking");
        o.add("ingredients", ingredients);
        o.add("result", result);
        Object xp = call(r, "getExperience");
        if (xp instanceof Float f) o.addProperty("experience", f);
        Object time = call(r, "getCookTime");
        if (time instanceof Integer t && t > 0) o.addProperty("cookingtime", t);
        if (Boolean.TRUE.equals(call(r, "hasContainerDefinition"))) {
            JsonObject container = stackJson(call(r, "getOutputContainer"), "id");
            if (container != null) o.add("container", container);
        }
        o.addProperty("recipe_book_tab", "meals");
        return o;
    }

    /** One entry: alternatives (any of them), an ore dictionary name (its tag), an item and metadata, or a custom matcher's shown stacks. */
    private static JsonElement cookingIngredient(Object entry) throws ReflectiveOperationException {
        Object alternatives = call(entry, "getAlternatives");
        if (alternatives instanceof Collection<?> alts && !alts.isEmpty()) {
            JsonArray any = new JsonArray();
            for (Object a : alts) {
                JsonElement one = cookingIngredient(a);
                if (one instanceof JsonArray arr) any.addAll(arr);
                else if (one != null) any.add(one);
            }
            return any.isEmpty() ? null : any.size() == 1 ? any.get(0) : any;
        }
        Object ore = call(entry, "getOreDictName");
        if (ore instanceof String name && !name.isBlank()) return oreTag(name);
        Object item = call(entry, "getItem");
        if (item instanceof Item legacy) {
            Object meta = call(entry, "getMetadata");
            return items(List.of(new ItemStack(legacy, 1, meta instanceof Integer m ? m : 0)));
        }
        Object shown = call(entry, "getDisplayStacks");
        return shown instanceof Collection<?> stacks ? items(stacks) : null;
    }

    // ------------------------------------------------------------------ cutting board

    private static int cutting(Class<?> manager, Map<String, Supplier<byte[]>> out) throws ReflectiveOperationException {
        Object list = manager.getMethod("getRecipes").invoke(null);
        if (!(list instanceof Collection<?> views)) return 0;
        int n = 0;
        for (Object v : views) {
            try {
                JsonObject json = cuttingRecipe(v);
                if (json == null) continue;
                put(out, "data/legacyconnector/recipe/farmersdelight_legacy/cutting/" + path(call(v, "getRecipeId"), n) + ".json", json);
                n++;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                LOG.debug("Cutting board recipe {} skipped: {}", v, ex.toString());
            }
        }
        return n;
    }

    private static JsonObject cuttingRecipe(Object view) throws ReflectiveOperationException {
        Object inputs = call(view, "getInputOptions");
        JsonElement input = inputs instanceof Collection<?> c ? items(c) : null;
        if (input == null) return null;
        Object stacks = call(view, "getResultStacks");
        Object chances = call(view, "getResultChances");
        if (!(stacks instanceof List<?> results) || results.isEmpty()) return null;
        JsonArray result = new JsonArray();
        boolean ownOnly = true;
        for (int i = 0; i < results.size(); i++) {
            JsonObject stack = stackJson(results.get(i), "id");
            if (stack == null) continue;
            ownOnly &= ownItem(stack.get("id").getAsString());
            JsonObject entry = new JsonObject();
            float chance = chances instanceof List<?> cl && i < cl.size() && cl.get(i) instanceof Float f ? f : 1.0F;
            if (chance < 1.0F) entry.addProperty("chance", chance);
            entry.add("item", stack);
            result.add(entry);
        }
        if (result.isEmpty() || ownOnly) return null;
        JsonObject o = new JsonObject();
        o.addProperty("type", "farmersdelight:cutting");
        JsonArray ingredients = new JsonArray();
        if (input instanceof JsonArray arr) {
            // one ingredient that any of the options matches
            JsonArray any = new JsonArray();
            any.addAll(arr);
            ingredients.add(any);
        } else {
            ingredients.add(input);
        }
        o.add("ingredients", ingredients);
        o.add("result", result);
        o.add("tool", tool(call(view, "getToolOptions")));
        return o;
    }

    /** The tool: a knife (any of the add-ons' or the old mod's knives, or no tool named) is every knife of the pack; others are the items named. */
    private static JsonElement tool(Object options) {
        List<Object> stacks = options instanceof Collection<?> c ? new ArrayList<>(c) : List.of();
        boolean knife = stacks.isEmpty();
        for (Object s : stacks) {
            if (s instanceof ItemStack st && !st.isEmpty() && isKnife(st.getItem())) knife = true;
        }
        if (!knife) {
            JsonElement named = items(stacks);
            if (named != null) return named;
        }
        JsonObject tag = new JsonObject();
        tag.addProperty("tag", "c:tools/knife");
        return tag;
    }

    // ------------------------------------------------------------------ tags

    private static int heatSources(Map<String, Supplier<byte[]>> out) {
        Class<?> api = type("api.heat.HeatSourceApi");
        Class<?> stove = type("common.block.BlockStove");
        Method registered = null;
        if (api != null) {
            for (Method m : api.getMethods()) if (m.getName().equals("isRegisteredAsDirectHeatSource") && m.getParameterCount() == 3) registered = m;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (var b : BlockBridge1122.modBlocks()) {
            var modern = BlockBridge1122.modern(b);
            if (modern == null) continue;
            boolean heat = stove != null && stove.isInstance(b);
            for (int meta = 0; !heat && registered != null && meta < 16; meta++) {
                try {
                    heat = Boolean.TRUE.equals(registered.invoke(null, null, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0),
                            meta == 0 ? b.getDefaultState() : b.getStateFromMeta(meta)));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    break; // a predicate that needs a world: it decides at the block, which the native mod cannot ask
                }
            }
            if (heat) ids.add(BuiltInRegistries.BLOCK.getKey(modern).toString());
        }
        if (ids.isEmpty()) return 0;
        tag(out, "data/farmersdelight/tags/block/heat_sources.json", ids);
        return ids.size();
    }

    private static int knives(Map<String, Supplier<byte[]>> out) {
        Set<String> ids = new LinkedHashSet<>();
        for (Item item : ItemBridge1122.modItems()) {
            if (!isKnife(item)) continue;
            for (int meta : ItemBridge1122.subtypeMetas(item)) {
                var modern = ItemBridge1122.modern(item, meta);
                if (modern != null) ids.add(BuiltInRegistries.ITEM.getKey(modern).toString());
            }
            var base = ItemBridge1122.modern(item, 0);
            if (base != null) ids.add(BuiltInRegistries.ITEM.getKey(base).toString());
        }
        ids.remove("minecraft:air");
        if (ids.isEmpty()) return 0;
        tag(out, "data/c/tags/item/tools/knife.json", ids);
        tag(out, "data/farmersdelight/tags/item/tools/knives.json", ids);
        return ids.size();
    }

    private static boolean isKnife(Item item) {
        if (item == null) return false;
        for (String name : new String[] {"api.knife.ItemKnifeBase", "common.item.ItemKnife"}) {
            Class<?> c = type(name);
            if (c != null && c.isInstance(item)) return true;
        }
        var modern = ItemBridge1122.modern(item, 0);
        if (modern == null) return false;
        var key = BuiltInRegistries.ITEM.getKey(modern);
        return key.getNamespace().equals(NATIVE) && key.getPath().endsWith("_knife");
    }

    // ------------------------------------------------------------------ helpers

    private static Class<?> type(String name) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        for (String p : PREFIXES) {
            try {
                return Class.forName(p + OLD + name, false, loader);
            } catch (ClassNotFoundException | LinkageError ex) {
                // next prefix
            }
        }
        return null;
    }

    private static Object call(Object target, String method) throws ReflectiveOperationException {
        if (target == null) return null;
        Method m = Declared.publicMethod(target.getClass(), method);
        m.setAccessible(true);
        return m.invoke(target);
    }

    private static JsonObject stackJson(Object legacy, String idKey) {
        if (!(legacy instanceof ItemStack stack) || stack.isEmpty()) return null;
        var modern = Stacks1122.toModern(stack);
        if (modern.isEmpty()) return null;
        JsonObject o = new JsonObject();
        o.addProperty("count", Math.max(1, modern.getCount()));
        o.addProperty(idKey, BuiltInRegistries.ITEM.getKey(modern.getItem()).toString());
        return o;
    }

    /** The items of these legacy stacks: one {@code {"item"}} or an array of them; null when none exists on 1.21.1. */
    private static JsonElement items(Collection<?> stacks) {
        Set<String> ids = new LinkedHashSet<>();
        for (Object s : stacks) {
            if (!(s instanceof ItemStack stack) || stack.isEmpty()) continue;
            if (stack.mcc$rawDamage() == 32767) {
                for (int meta : ItemBridge1122.subtypeMetas(stack.getItem())) {
                    var m = ItemBridge1122.modern(stack.getItem(), meta);
                    if (m != null) ids.add(BuiltInRegistries.ITEM.getKey(m).toString());
                }
                var base = ItemBridge1122.modern(stack.getItem(), 0);
                if (base != null) ids.add(BuiltInRegistries.ITEM.getKey(base).toString());
                continue;
            }
            var modern = Stacks1122.toModern(stack);
            if (!modern.isEmpty()) ids.add(BuiltInRegistries.ITEM.getKey(modern.getItem()).toString());
        }
        ids.remove("minecraft:air");
        if (ids.isEmpty()) return null;
        if (ids.size() == 1) {
            JsonObject j = new JsonObject();
            j.addProperty("item", ids.iterator().next());
            return j;
        }
        JsonArray arr = new JsonArray();
        for (String id : ids) {
            JsonObject j = new JsonObject();
            j.addProperty("item", id);
            arr.add(j);
        }
        return arr;
    }

    private static JsonElement oreTag(String oreName) {
        JsonObject j = new JsonObject();
        j.addProperty("tag", org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagFor(oreName).toString());
        return j;
    }

    /** An item of the old mod itself (it has the native mod's id): the native mod brings its own recipes for those. */
    private static boolean ownItem(String id) {
        return id.startsWith(NATIVE + ":");
    }

    private static String path(Object id, int n) {
        String raw = id instanceof String s && !s.isBlank() ? s : "recipe_" + n;
        String clean = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
        return clean.replace(':', '/');
    }

    /** A tag file; one the pack already generates at that path (the ore dictionary's {@code c:} tags) keeps its values. */
    private static void tag(Map<String, Supplier<byte[]>> out, String path, Set<String> ids) {
        JsonObject o = new JsonObject();
        o.addProperty("replace", false);
        JsonArray values = new JsonArray();
        Set<String> seen = new LinkedHashSet<>();
        var existing = out.get(path);
        if (existing != null) {
            try {
                JsonObject old = GSON.fromJson(new String(existing.get(), StandardCharsets.UTF_8), JsonObject.class);
                if (old != null && old.has("values")) {
                    for (JsonElement v : old.getAsJsonArray("values")) if (seen.add(v.toString())) values.add(v);
                }
            } catch (RuntimeException ex) {
                // unreadable: only the new values
            }
        }
        for (String id : ids) if (seen.add("\"" + id + "\"")) values.add(id);
        o.add("values", values);
        put(out, path, o);
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }
}
