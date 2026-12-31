package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * The recipe JSON a legacy (1.16.5-1.20.1) mod's hook on {@code RecipeManager.apply} reads and edits, in its own version's shape.
 *
 * <p>The loader turns a legacy jar's recipe files into 1.21.1's shape (an item stack result is {@code {"id": ...}}, Forge's {@code forge:} tags are
 * NeoForge's {@code c:} tags), and other mods' recipes are 1.21.1 files anyway. A legacy mod that unifies or rewrites recipes before they are parsed
 * looked for {@code "item"} and {@code forge:} tags and found none. The loader rewrites such a hook (an injector into {@code RecipeManager.apply} whose
 * handler takes the recipe map) to call {@link #enter} on entry, which hands it a {@link View} of the recipes in the 1.20.1 shape, and {@link #exit}
 * before it returns, which puts back what the hook changed: an entry it added or edited goes through the loader's own legacy-to-1.21.1 recipe
 * conversion, an entry it removed leaves the real map, and an entry it left alone keeps its 1.21.1 JSON exactly.
 */
public final class LegacyRecipeJson1201 {
    private LegacyRecipeJson1201() {}

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    /** {@code -Dlegacyconnector.legacyRecipeView=false}: legacy hooks get the 1.21.1 recipes as they are (for comparing runs). */
    private static final boolean ENABLED = !"false".equals(org.kylebeep.legacyconnector.core.flags.Flags.LEGACY_RECIPE_VIEW.get());

    /** The recipes in the legacy shape, with the real map and what each entry looked like when the hook got it. */
    public static final class View extends HashMap<ResourceLocation, JsonElement> {
        private final Map<ResourceLocation, JsonElement> real;
        private final Map<ResourceLocation, Long> before = new HashMap<>();
        private boolean committed;

        View(Map<ResourceLocation, JsonElement> real, boolean legacyTags) {
            super(Math.max(16, real.size() * 4 / 3 + 1));
            this.real = real;
            for (Map.Entry<ResourceLocation, JsonElement> e : real.entrySet()) {
                JsonElement legacy = toLegacy(e.getValue(), null, legacyTags);
                put(e.getKey(), legacy);
                before.put(e.getKey(), fingerprint(legacy));
            }
        }

        /** Puts what the hook changed back into the real map (once; the hook's later returns find nothing more to do). */
        void commit() {
            if (committed) return;
            committed = true;
            real.keySet().removeIf(id -> !containsKey(id));
            for (Map.Entry<ResourceLocation, JsonElement> e : entrySet()) {
                Long was = before.get(e.getKey());
                if (was != null && was == fingerprint(e.getValue())) continue;
                settle(e.getValue(), real.get(e.getKey()), null);
                real.put(e.getKey(), toModern(e.getKey(), e.getValue()));
            }
        }
    }

    /** Called on entry of a legacy recipe hook with its recipe map: the map it works on from there. */
    public static Map<ResourceLocation, JsonElement> enter(Map<ResourceLocation, JsonElement> recipes) {
        return enter(recipes, null);
    }

    /**
     * Hooks (by the internal name of the class that holds them) whose mod already reads tags under their 1.21.1 names: the layer translates that
     * mod's own tag literals to the converted data (a script mod's 1.20.1 scripts), so its view keeps the {@code c:} tags, and a script comparing a
     * recipe's tag with its translated literal still matches. Registered by that translation (compat packages); prefixes of class names.
     */
    private static final java.util.List<String> MODERN_TAG_HOOKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Hooks in classes whose name starts with {@code ownerPrefix} (internal name) see the recipes' tags as they are ({@code c:}). */
    public static void modernTagsFor(String ownerPrefix) {
        if (ownerPrefix != null && !ownerPrefix.isEmpty() && !MODERN_TAG_HOOKS.contains(ownerPrefix)) MODERN_TAG_HOOKS.add(ownerPrefix);
    }

    static boolean legacyTags(String owner) {
        if (owner == null) return true;
        for (String prefix : MODERN_TAG_HOOKS) if (owner.startsWith(prefix)) return false;
        return true;
    }

    /** {@link #enter(Map)} for a hook in class {@code owner} (internal name; the loader passes it). */
    public static Map<ResourceLocation, JsonElement> enter(Map<ResourceLocation, JsonElement> recipes, String owner) {
        if (recipes == null || recipes instanceof View || !ENABLED) return recipes;
        try {
            return new View(recipes, legacyTags(owner));
        } catch (RuntimeException e) {
            return recipes; // a map the view cannot copy (a mod's own read-only one): the hook sees it as it is
        }
    }

    /** Called before the hook returns, with the map {@link #enter} gave it. */
    public static void exit(Map<?, ?> recipes) {
        if (recipes instanceof View view) view.commit();
    }

    private static long fingerprint(JsonElement json) {
        String s = json == null ? "" : GSON.toJson(json);
        return ((long) s.hashCode() << 32) ^ s.length();
    }

    // ---- 1.21.1 -> 1.20.1 ---------------------------------------------------------------------------------------------------------------------

    /** The 1.20.1 shape of a 1.21.1 recipe: a new tree where something changed, the same object where nothing did. */
    static JsonElement toLegacy(JsonElement json) {
        return toLegacy(json, null, true);
    }

    /**
     * An entry the hook changed, against the entry's 1.21.1 JSON: a stack the real map had under {@code "id"} (which the view showed as {@code "item"},
     * with {@code "id"} beside it) goes back under {@code "id"} alone, with the value the hook gave it: the {@code "item"} where it differs from the
     * old one (the hook edited the 1.20.1 key, or built the stack anew with it), the {@code "id"} otherwise. The converter leaves an {@code "item"} it
     * has no rule for (a mod's own recipe type) as it is, which that mod's reader would not find. Parts the real map did not have stay as written.
     */
    static void settle(JsonElement edited, JsonElement original, String role) {
        if (edited instanceof JsonObject o && original instanceof JsonObject orig) {
            if ((role == null || !NOT_ITEM_ROLES.contains(role)) && isItemStack(orig) && orig.get("item") instanceof JsonPrimitive wasItem
                    && o.get("item") instanceof JsonPrimitive item && item.isString()) {
                // a result with the layer's alias (both keys, as the view showed it): the key the hook changed wins, and the two stay equal
                JsonElement id = o.get("id");
                if (!item.getAsString().equals(wasItem.getAsString()) || !(id instanceof JsonPrimitive)) o.add("id", item);
                else if (!id.getAsString().equals(orig.get("id").getAsString())) o.add("item", id);
                return;
            }
            if ((role == null || !NOT_ITEM_ROLES.contains(role)) && isItemStack(orig) && !orig.has("item") && o.get("item") instanceof JsonPrimitive item
                    && item.isString()) {
                String was = orig.get("id").getAsString();
                JsonElement id = o.get("id");
                o.add("id", !item.getAsString().equals(was) || !(id instanceof JsonPrimitive) ? item : id);
                o.remove("item");
                return;
            }
            for (Map.Entry<String, JsonElement> e : o.entrySet()) settle(e.getValue(), orig.get(e.getKey()), e.getKey());
        } else if (edited instanceof JsonArray a && original instanceof JsonArray origArray) {
            for (int i = 0; i < a.size() && i < origArray.size(); i++) settle(a.get(i), origArray.get(i), role);
        }
    }

    /**
     * Keys whose value names a block, fluid or entity, not an item: a {@code {"id": ...}} there is the mod's own reference (a recipe type that names
     * {@code "input": {"fluid": {"id": "minecraft:water"}}}, {@code "output": {"block": {"id": "minecraft:ice"}}}) and keeps its key.
     */
    private static final java.util.Set<String> NOT_ITEM_ROLES = java.util.Set.of("block", "blocks", "fluid", "fluids", "entity", "entities",
            "entity_type", "state", "block_state", "blockstate", "biome", "dimension");

    /** {@code role}: the key the element is the value of (an array's elements share the array's key), or null at the top. */
    private static JsonElement toLegacy(JsonElement json, String role, boolean legacyTags) {
        if (json instanceof JsonObject o) {
            JsonObject copy = null;
            boolean stack = isItemStack(o) && (role == null || !NOT_ITEM_ROLES.contains(role));
            // a result the layer's alias gave the 1.20.1 "item" beside "id" keeps both: a codec the hook parses with may know only "id" (a mod's
            // own recipe type, read through a 1.21.1 stack codec), and settle keeps the two equal when the hook edits one of them
            for (Map.Entry<String, JsonElement> e : o.entrySet()) {
                String key = stack && e.getKey().equals("id") ? "item" : e.getKey();
                JsonElement value = e.getKey().equals("tag") && e.getValue() instanceof JsonPrimitive p && p.isString()
                        ? (legacyTags ? legacyTag(p) : p) : toLegacy(e.getValue(), e.getKey(), legacyTags);
                if (copy == null && (value != e.getValue() || !key.equals(e.getKey()))) {
                    copy = new JsonObject();
                    for (Map.Entry<String, JsonElement> earlier : o.entrySet()) {
                        if (earlier.getKey().equals(e.getKey())) break;
                        copy.add(earlier.getKey(), earlier.getValue());
                    }
                }
                if (copy != null) copy.add(key, value);
                if (copy != null && !key.equals(e.getKey())) {
                    // the 1.20.1 "item" for readers of that shape, and "id" kept beside it: a legacy mod's own JSON may already have said "id"
                    // (an output {"id": ..., "count": 1} of the mod's own recipe type, read by a codec that knows only "id"), which the converted file cannot tell
                    // apart from a converted "item"; the hook's edit of either key wins when the view writes back (settle)
                    copy.add("id", value);
                }
            }
            return copy != null ? copy : o;
        }
        if (json instanceof JsonArray a) {
            JsonArray copy = null;
            for (int i = 0; i < a.size(); i++) {
                JsonElement value = toLegacy(a.get(i), role, legacyTags);
                if (copy == null && value != a.get(i)) {
                    copy = new JsonArray();
                    for (int j = 0; j < i; j++) copy.add(a.get(j));
                }
                if (copy != null) copy.add(value);
            }
            return copy != null ? copy : a;
        }
        return json;
    }

    /**
     * A 1.21.1 item stack: an {@code id} string next to nothing but {@code count} and {@code components}, and the 1.20.1 {@code item} and {@code nbt}
     * the layer's alias adds beside them ({@code RecipeCompat.addLegacyResultKeys}).
     */
    private static boolean isItemStack(JsonObject o) {
        if (!(o.get("id") instanceof JsonPrimitive id) || !id.isString()) return false;
        for (String key : o.keySet()) {
            if (!key.equals("id") && !key.equals("count") && !key.equals("components") && !key.equals("item") && !key.equals("nbt")) return false;
        }
        return !o.has("item") || o.get("item") instanceof JsonPrimitive item && item.isString();
    }

    /** A {@code c:} tag back to the {@code forge:} tag the loader maps to it, when there is one; otherwise unchanged. */
    private static JsonElement legacyTag(JsonPrimitive tag) {
        String s = tag.getAsString();
        if (!s.startsWith("c:") && !s.startsWith("neoforge:")) return tag;
        String forge = "forge:" + s.substring(s.indexOf(':') + 1);
        return forge(forge).equals(s) ? new JsonPrimitive(forge) : tag;
    }

    // ---- 1.20.1 -> 1.21.1 (the loader's converter) --------------------------------------------------------------------------------------------

    private static volatile boolean looked;
    private static MethodHandle convert;
    private static MethodHandle mapTag;
    private static Class<?> statsClass;

    private static void lookUp() {
        if (looked) return;
        synchronized (LegacyRecipeJson1201.class) {
            if (looked) return;
            try {
                Class<?> c = Class.forName("org.kylebeep.legacyconnector.loader.resource.DataConverter1201", true, LegacyRecipeJson1201.class.getClassLoader());
                statsClass = Class.forName(c.getName() + "$Stats", true, c.getClassLoader());
                convert = MethodHandles.publicLookup().findStatic(c, "convert", MethodType.methodType(List.class, String.class, byte[].class, statsClass));
                mapTag = MethodHandles.publicLookup().findStatic(c, "mapTag", MethodType.methodType(String.class, String.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                convert = null; // no loader: changed entries go back as the hook left them
                mapTag = null;
            }
            looked = true;
        }
    }

    private static String forge(String tag) {
        lookUp();
        if (mapTag == null) return tag;
        try {
            return (String) mapTag.invoke(tag);
        } catch (Throwable t) {
            return tag;
        }
    }

    /** An entry the hook added or changed, converted the way the loader converts a legacy jar's recipe file. */
    static JsonElement toModern(ResourceLocation id, JsonElement legacy) {
        lookUp();
        if (convert == null || legacy == null) return legacy;
        String path = "data/" + id.getNamespace() + "/recipes/" + id.getPath() + ".json";
        try {
            Object stats = statsClass.getConstructor().newInstance();
            List<?> out = (List<?>) convert.invoke(path, GSON.toJson(legacy).getBytes(StandardCharsets.UTF_8), stats);
            for (Object o : out) {
                var record = o.getClass();
                String outPath = (String) record.getMethod("path").invoke(o);
                if (!outPath.endsWith(".json") || !outPath.contains("/recipe")) continue;
                byte[] data = (byte[]) record.getMethod("data").invoke(o);
                return JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
            }
            return legacy;
        } catch (Throwable t) {
            return legacy;
        }
    }
}
