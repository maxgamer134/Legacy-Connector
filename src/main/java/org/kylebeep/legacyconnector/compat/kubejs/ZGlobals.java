package org.kylebeep.legacyconnector.compat.kubejs;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser;
import org.kylebeep.legacyconnector.core.scripts.ScriptRecipeJson;

/**
 * The global objects of MineTweaker 3 / CraftTweaker 4 scripts: {@code recipes}, {@code furnace}, {@code oreDict}, {@code game},
 * {@code itemUtils}, {@code format}, {@code logger}, {@code print}, {@code loadedMods}, {@code server}, {@code client} and {@code events}.
 * Crafting, smelting and ore changes become the same recipe JSON, removals and tag edits as on the data path
 * ({@code core/scripts/ScriptRecipeJson}); the KubeJS plugin hands them to KubeJS's recipe and tag events.
 */
final class ZGlobals {
    private ZGlobals() {}

    /** The global of that name, or null. */
    static Object get(String name) {
        return switch (name) {
            case "recipes" -> RECIPES;
            case "furnace" -> FURNACE;
            case "oreDict" -> ORE_DICT;
            case "game" -> GAME;
            case "itemUtils" -> ITEM_UTILS;
            case "format" -> FORMAT;
            case "logger" -> LOGGER;
            case "print" -> PRINT;
            case "loadedMods" -> LOADED_MODS;
            case "server" -> SERVER;
            case "events" -> EVENTS;
            case "vanilla" -> ZVanilla.INSTANCE;
            case "client" -> new ZPath.Unknown("client (a server has no client)");
            case "isNull", "max", "min", "pow", "totalActions", "enableDebug" -> new GlobalFunction(name);
            default -> null;
        };
    }

    static final Recipes RECIPES = new Recipes();
    static final Furnace FURNACE = new Furnace();
    static final OreDict ORE_DICT = new OreDict();
    static final Game GAME = new Game();
    static final ItemUtils ITEM_UTILS = new ItemUtils();
    static final Formatter FORMAT = new Formatter();
    static final Logger LOGGER = new Logger();
    static final Print PRINT = new Print();
    static final LoadedMods LOADED_MODS = new LoadedMods();
    static final Server SERVER = new Server();
    static final Events EVENTS = new Events();

    // ------------------------------------------------------------------ recipes

    /** A script value as the data path's recipe value; an {@link IllegalArgumentException} for one a recipe cannot hold. */
    static ScriptParser.Value value(Z z, Object v, String what) {
        v = Z.norm(v);
        if (v == null) return new ScriptParser.Null();
        if (v instanceof ZItem i) return itemValue(z, i, what);
        if (v instanceof ZItem.Weighted w) return value(z, w.item(), what);
        if (v instanceof ZOre o) return new ScriptParser.Ore(o.name(), o.amount());
        if (v instanceof ZOr or) {
            List<ScriptParser.Value> options = new ArrayList<>();
            for (Object o : or.options()) options.add(value(z, o, what));
            return new ScriptParser.Alt(options);
        }
        if (v instanceof List<?> l) {
            List<ScriptParser.Value> items = new ArrayList<>();
            for (Object o : l) items.add(value(z, o, what));
            return new ScriptParser.ListV(items);
        }
        if (v instanceof ZLiquid l) {
            // CraftTweaker matched a liquid ingredient with any container holding it (legacyconnector:script ingredient)
            if (what.equals("result")) throw new IllegalArgumentException("a liquid is not an item: " + l);
            if (l.tag() != null) z.changes().loss("data tag on a liquid ingredient (matched by the liquid only)");
            return new ScriptParser.Liquid(l.name(), l.amount());
        }
        // a member nothing answered (an add-on's global function, ...): name it, it is already counted as unresolved
        if (v instanceof ZPath.Unknown u) throw new IllegalArgumentException(u.what() + " is not available, so its result is no item");
        throw new IllegalArgumentException("not an item: " + Z.str(v));
    }

    /** Conditions with no modern form: a stack size a modern recipe never takes more than one of. */
    private static final Set<String> LOST = Set.of("onlyStack");

    private static ScriptParser.Value itemValue(Z z, ZItem i, String what) {
        ScriptParser.Value base = new ScriptParser.Item(i.name, i.meta, i.amount);
        Map<String, Object> tag = i.tag instanceof Map<?, ?> m ? plainMap(m) : null;
        if (what.equals("result")) {
            return tag == null || tag.isEmpty() ? base : new ScriptParser.Tagged((ScriptParser.Item) base, tag);
        }
        // onlyWithTag(tag): the stack must contain that tag, as the ingredient's own tag must
        Object only = i.flags.get("onlyWithTag");
        if (only instanceof Map<?, ?> m) {
            Map<String, Object> merged = tag == null ? new java.util.LinkedHashMap<>() : new java.util.LinkedHashMap<>(tag);
            merged.putAll(plainMap(m));
            tag = merged;
        }
        if (tag != null && !tag.isEmpty()) base = new ScriptParser.Tagged((ScriptParser.Item) base, tag);
        int min = -1;
        int max = -1;
        String remainder = null;
        int damage = 0;
        ScriptParser.Value replace = null;
        String transform = null;
        List<String> conditions = new ArrayList<>();
        for (Map.Entry<String, Object> f : i.flags.entrySet()) {
            Object arg = f.getValue();
            switch (f.getKey()) {
                case "onlyDamaged" -> min = Math.max(min, 1);
                case "onlyDamageAtLeast" -> min = Math.max(min, Z.toInt(arg));
                case "onlyDamageAtMost" -> max = max < 0 ? Z.toInt(arg) : Math.min(max, Z.toInt(arg));
                case "onlyDamageBetween" -> {
                    List<?> range = (List<?>) arg;
                    min = Math.max(min, Z.toInt(range.get(0)));
                    max = Z.toInt(range.get(1));
                }
                case "reuse" -> remainder = "keep";
                case "noReturn" -> remainder = "none";
                case "giveBack" -> {
                    if (arg == null) remainder = "keep";
                    else {
                        remainder = "replace";
                        replace = value(z, arg, "result");
                    }
                }
                case "transformReplace" -> {
                    remainder = "replace";
                    replace = arg == null ? null : value(z, arg, "result");
                }
                case "transformDamage" -> {
                    remainder = "damage";
                    damage = arg == null ? 1 : Math.max(1, Z.toInt(arg));
                }
                case "onlyWithTag", "marked", "copy" -> {
                    // above, or no effect on the recipe
                }
                case "transform", "transformNew" -> {
                    // the script's transformer, called for the slot's remainder (core/scripts/ScriptCraftingRecipe)
                    String key = z.function(f.getKey(), arg);
                    if (key == null) z.changes().loss("ingredient transformer ." + f.getKey() + "() without a script function");
                    else {
                        remainder = "function";
                        transform = key;
                    }
                }
                case "only", "condition" -> {
                    // the script's condition, asked by the ingredient's test (core/scripts/ScriptIngredient)
                    String key = z.function("condition", arg);
                    if (key == null) z.changes().loss("ingredient condition ." + f.getKey() + "() without a script function");
                    else conditions.add(key);
                }
                default -> {
                    if (LOST.contains(f.getKey())) z.changes().loss("ingredient condition ." + f.getKey()
                            + "() (a stack size: a modern recipe takes one item per slot)");
                }
            }
        }
        if (min < 0 && max < 0 && remainder == null && conditions.isEmpty()) return base;
        return new ScriptParser.Conditioned(base, min, max, remainder, damage, replace, List.copyOf(conditions), transform);
    }

    /** A data tag with Rhino's wrappers removed, nested maps and lists included. */
    static Map<String, Object> plainMap(Map<?, ?> m) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<?, ?> e : m.entrySet()) out.put(String.valueOf(Z.norm(e.getKey())), plain(e.getValue()));
        return out;
    }

    static Object plain(Object v) {
        v = Z.norm(v);
        if (v instanceof ZData d) v = d.value;
        if (v instanceof Map<?, ?> m) return plainMap(m);
        if (v instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            for (Object o : l) out.add(plain(o));
            return out;
        }
        if (v != null && v.getClass().isArray()) return plain(Z.args(v));
        return v;
    }

    static ScriptRecipeJson.Items items(Z z) {
        return new ScriptRecipeJson.Items() {
            @Override public String modernId(String name, int meta) { return z.host().modernItemId(z.version(), name, meta); }
            @Override public Identifier tag(String ore) { return Identifier.parse(z.host().oreTag(ore)); }
            @Override public ScriptRecipeJson.TagForm tagged(String name, int meta, Map<String, Object> tag) {
                return z.host().tagged(z.version(), name, meta, tag);
            }
            @Override public String fluid(String liquid) { return z.host().fluidId(z.version(), liquid); }
        };
    }

    static void addRecipe(Z z, String name, JsonObject json) {
        String file = z.version() + "/" + z.path();
        String path = ScriptRecipeJson.recipePath(file, name != null ? name : "recipe_" + z.nextRecipe());
        z.changes().recipes.put(path, new ZenChanges.Recipe(file, path, json));
    }

    /** Runs a recipe statement; an unknown item drops the statement with an error line (none with {@code #ignoreBracketErrors}). */
    private static Object guarded(Z z, String kind, Runnable r) {
        try {
            r.run();
        } catch (IllegalArgumentException e) {
            if (!z.ignoreBracketErrors()) z.error(kind + ": " + e.getMessage());
        } catch (RuntimeException e) {
            // a name the modern registries reject (an ore name with a colon, ...): this statement only, the file goes on
            z.error(kind + ": " + e);
        }
        return null;
    }

    static final class Recipes implements ZenObject {
        @Override
        public String typeName() {
            return "IRecipeManager";
        }

        @Override
        public Object zcall(Z z, String member, List<Object> argsIn) {
            List<Object> args = new ArrayList<>();
            for (Object a : argsIn) args.add(Z.norm(a));
            String name = null;
            if (member.startsWith("add") && !args.isEmpty() && args.get(0) instanceof String s) {
                name = s; // CraftTweaker 4 recipe name
                args.remove(0);
            }
            String recipeName = name;
            String kind = "recipes." + member;
            switch (member) {
                case "addShaped", "addShapedMirrored", "addMirrored", "addHiddenShaped", "addShapedHidden" -> {
                    z.changes().count(kind);
                    String[] fns = functions(z, args, 2);
                    if (args.size() < 2 || !(args.get(1) instanceof List<?> grid)) return badArgs(z, kind);
                    return guarded(z, kind, () -> {
                        List<ScriptParser.Value> rows = new ArrayList<>();
                        for (Object row : grid) rows.add(value(z, row, "ingredient"));
                        JsonObject json = ScriptRecipeJson.shaped(items(z), value(z, args.get(0), "result"), rows);
                        addRecipe(z, recipeName, withFunctions(json, fns, fns[0] == null ? Map.of() : shapedMarks(grid), "legacyconnector:script_shaped"));
                    });
                }
                case "addShapeless", "addHiddenShapeless", "addShapelessHidden" -> {
                    z.changes().count(kind);
                    String[] fns = functions(z, args, 2);
                    if (args.size() < 2 || !(args.get(1) instanceof List<?> list)) return badArgs(z, kind);
                    return guarded(z, kind, () -> {
                        List<ScriptParser.Value> inputs = new ArrayList<>();
                        for (Object o : list) inputs.add(value(z, o, "ingredient"));
                        JsonObject json = ScriptRecipeJson.shapeless(items(z), value(z, args.get(0), "result"), inputs);
                        addRecipe(z, recipeName, withFunctions(json, fns, fns[0] == null ? Map.of() : shapelessMarks(list),
                                "legacyconnector:script_shapeless"));
                    });
                }
                case "remove", "removeShaped", "removeShapeless", "removeByOutput" -> {
                    z.changes().count(kind);
                    if (args.isEmpty()) return badArgs(z, kind);
                    boolean exact = member.equals("remove") && args.size() > 1 && Z.truthyStatic(args.get(1)) && args.get(0) instanceof ZItem;
                    if (args.get(0) instanceof String s) {
                        Identifier id = Identifier.tryParse(s);
                        if (id != null) z.changes().removals.ids().add(id);
                        return null;
                    }
                    return guarded(z, kind, () -> {
                        List<String> ids = outputIds(z, args.get(0));
                        if (ids.isEmpty() && !(args.get(0) instanceof ZOre)) throw new IllegalArgumentException("unknown item " + Z.str(args.get(0)));
                        switch (member) {
                            // CraftTweaker: only recipes of that shape, and with ingredients given only those whose ingredients match them
                            case "removeShaped" -> z.changes().removals.filtered().add(new ScriptRecipeJson.Filtered(new java.util.LinkedHashSet<>(ids),
                                    ScriptRecipeJson.Shape.SHAPED, args.size() > 1 && args.get(1) != null ? grid(z, args.get(1)) : null, false));
                            case "removeShapeless" -> z.changes().removals.filtered().add(new ScriptRecipeJson.Filtered(new java.util.LinkedHashSet<>(ids),
                                    ScriptRecipeJson.Shape.SHAPELESS, args.size() > 1 && args.get(1) != null ? List.of(row(z, args.get(1), false)) : null,
                                    args.size() > 2 && Z.truthyStatic(args.get(2))));
                            default -> {
                                if (exact) {
                                    // CraftTweaker's matchesExact: the result with exactly the stack's data, converted as a script result is
                                    JsonObject result = ScriptRecipeJson.result(items(z), value(z, args.get(0), "result"));
                                    for (String id : ids) z.changes().removals.exact().add(new ScriptRecipeJson.Exact(id, result));
                                } else {
                                    z.changes().removals.outputsCrafting().addAll(ids);
                                }
                            }
                        }
                    });
                }
                case "removeByRecipeName", "removeByName" -> {
                    z.changes().count(kind);
                    Identifier id = args.isEmpty() ? null : Identifier.tryParse(Z.str(args.get(0)));
                    if (id == null) return badArgs(z, kind);
                    z.changes().removals.ids().add(id);
                    return null;
                }
                case "removeByMod" -> {
                    z.changes().count(kind);
                    if (args.isEmpty()) return badArgs(z, kind);
                    z.changes().removals.modsCrafting().add(Z.str(args.get(0)).toLowerCase(java.util.Locale.ROOT));
                    return null;
                }
                case "removeAll" -> {
                    z.changes().count(kind);
                    z.changes().removals = z.changes().removals.withAllCrafting(true);
                    return null;
                }
                default -> {
                    return Z.NONE;
                }
            }
        }

        /** A removal filter's grid: one row per script row, a cell the modern ids its ingredient accepts (null: an empty cell). */
        private static List<List<java.util.Set<String>>> grid(Z z, Object grid) {
            if (!(Z.norm(grid) instanceof List<?> rows)) throw new IllegalArgumentException("ingredient grid expected, got " + Z.str(grid));
            List<List<java.util.Set<String>>> out = new ArrayList<>();
            for (Object row : rows) out.add(row(z, row, true));
            return out;
        }

        /** One row of a removal filter; {@code cells}: a null entry is an empty cell (shaped), otherwise it is skipped. */
        private static List<java.util.Set<String>> row(Z z, Object row, boolean cells) {
            if (!(Z.norm(row) instanceof List<?> list)) throw new IllegalArgumentException("ingredient list expected, got " + Z.str(row));
            List<java.util.Set<String>> out = new ArrayList<>();
            for (Object o : list) {
                Object v = Z.norm(o);
                if (v == null) {
                    if (cells) out.add(null);
                    continue;
                }
                List<String> ids = outputIds(z, v);
                if (ids.isEmpty() && !(v instanceof ZOre)) throw new IllegalArgumentException("unknown item " + Z.str(v));
                out.add(new java.util.LinkedHashSet<>(ids));
            }
            return out;
        }

        /**
         * The recipe function and action (the arguments after the grid: CraftTweaker's {@code IRecipeFunction}, then {@code IRecipeAction}),
         * kept to run per craft ({@code core/scripts/ScriptCraftingRecipe}); their keys, null where there is none.
         */
        private static String[] functions(Z z, List<Object> args, int from) {
            String[] keys = new String[2];
            for (int i = from; i < args.size() && i < from + 2; i++) {
                if (args.get(i) == null) continue;
                keys[i - from] = z.function(i == from ? "recipe" : "action", args.get(i));
                if (keys[i - from] == null) z.changes().loss("recipe " + (i == from ? "function" : "action") + " that is not a script function");
            }
            return keys;
        }

        /** The recipe with its function keys and marks, as a script recipe ({@code type}) when it was a vanilla one. */
        private static JsonObject withFunctions(JsonObject json, String[] fns, Map<String, Integer> marks, String type) {
            if (fns[0] == null && fns[1] == null) return json;
            if (json.get("type").getAsString().startsWith("minecraft:")) json.addProperty("type", type);
            if (fns[0] != null) json.addProperty("function", fns[0]);
            if (fns[1] != null) json.addProperty("action", fns[1]);
            if (!marks.isEmpty()) {
                JsonObject m = new JsonObject();
                marks.forEach(m::addProperty);
                json.add("marks", m);
            }
            return json;
        }

        /**
         * The marked cells of a shaped grid by their index in the recipe's pattern: the grid without its empty outer rows and columns,
         * as the game shrinks a pattern.
         */
        private static Map<String, Integer> shapedMarks(List<?> grid) {
            List<List<Object>> rows = new ArrayList<>();
            for (Object row : grid) {
                Object r = Z.norm(row);
                rows.add(r instanceof List<?> l ? new ArrayList<>(l.stream().map(Z::norm).toList()) : new ArrayList<>(java.util.Collections.singletonList(r)));
            }
            int top = Integer.MAX_VALUE, bottom = -1, left = Integer.MAX_VALUE, right = -1;
            for (int y = 0; y < rows.size(); y++) {
                for (int x = 0; x < rows.get(y).size(); x++) {
                    if (rows.get(y).get(x) == null) continue;
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                }
            }
            Map<String, Integer> out = new java.util.LinkedHashMap<>();
            if (bottom < 0) return out;
            int width = right - left + 1;
            for (int y = top; y <= bottom; y++) {
                for (int x = left; x <= right && x < rows.get(y).size(); x++) {
                    if (rows.get(y).get(x) instanceof ZItem i && i.mark != null) out.putIfAbsent(i.mark, (y - top) * width + (x - left));
                }
            }
            return out;
        }

        /** The marked inputs of a shapeless list by their index in the recipe's ingredients ({@code <x> * 3} takes three). */
        private static Map<String, Integer> shapelessMarks(List<?> list) {
            Map<String, Integer> out = new java.util.LinkedHashMap<>();
            int index = 0;
            for (Object o : list) {
                Object v = Z.norm(o);
                if (v instanceof ZItem i && i.mark != null) out.putIfAbsent(i.mark, index);
                index += v instanceof ZItem i ? Math.max(1, i.amount) : v instanceof ZOre ore ? Math.max(1, ore.amount()) : 1;
            }
            return out;
        }
    }

    /** The items an output filter names: an ore entry is every item it holds now (CraftTweaker matched outputs against it). */
    private static List<String> outputIds(Z z, Object v) {
        if (v instanceof ZOre o) {
            List<String> ids = new ArrayList<>();
            for (ZenHost.ItemRef r : z.host().oreItems(z.version(), o.name())) {
                String id = z.host().modernItemId(z.version(), r.name(), r.meta());
                if (id != null) ids.add(id);
            }
            return ids;
        }
        if (v instanceof ZOr or) {
            List<String> ids = new ArrayList<>();
            for (Object o : or.options()) ids.addAll(outputIds(z, o));
            return ids;
        }
        return ScriptRecipeJson.itemIds(items(z), value(z, v, "ingredient"));
    }

    /** CraftTweaker 4's global functions. */
    record GlobalFunction(String name) implements ZenObject, ZenObject.Callable {
        @Override
        public String typeName() {
            return "function";
        }

        @Override
        public Object zinvoke(Z z, List<Object> argsIn) {
            List<Object> args = new ArrayList<>();
            for (Object a : argsIn) args.add(Z.norm(a));
            z.changes().count(name + "()");
            return switch (name) {
                case "isNull" -> args.isEmpty() || args.get(0) == null || args.get(0) instanceof ZPath.Unknown;
                case "max", "min" -> {
                    if (args.size() < 2) yield null;
                    boolean integral = Z.isIntegral(args.get(0)) && Z.isIntegral(args.get(1));
                    double a = Z.toDouble(args.get(0)), b = Z.toDouble(args.get(1));
                    double r = name.equals("max") ? Math.max(a, b) : Math.min(a, b);
                    yield integral ? (Object) (int) r : Z.floating(r);
                }
                case "pow" -> args.size() < 2 ? null : Math.pow(Z.toDouble(args.get(0)), Z.toDouble(args.get(1)));
                case "totalActions" -> z.changes().calls.values().stream().mapToInt(Integer::intValue).sum();
                default -> null; // enableDebug
            };
        }
    }

    private static Object badArgs(Z z, String kind) {
        z.error(kind + ": arguments not understood");
        return null;
    }

    static final class Furnace implements ZenObject {
        @Override
        public String typeName() {
            return "IFurnaceManager";
        }

        @Override
        public Object zcall(Z z, String member, List<Object> argsIn) {
            List<Object> args = new ArrayList<>();
            for (Object a : argsIn) args.add(Z.norm(a));
            String kind = "furnace." + member;
            switch (member) {
                case "addRecipe" -> {
                    z.changes().count(kind);
                    if (args.size() < 2) return badArgs(z, kind);
                    float xp = args.size() > 2 && Z.isNumber(args.get(2)) ? (float) Z.toDouble(args.get(2)) : 0f;
                    return guarded(z, kind, () -> addRecipe(z, null,
                            ScriptRecipeJson.smelting(items(z), value(z, args.get(0), "result"), value(z, args.get(1), "ingredient"), xp)));
                }
                case "remove", "removeByOutput" -> {
                    z.changes().count(kind);
                    if (args.isEmpty()) return badArgs(z, kind);
                    return guarded(z, kind, () -> {
                        z.changes().removals.outputsSmelting().addAll(outputIds(z, args.get(0)));
                        if (args.size() > 1 && args.get(1) != null) {
                            z.changes().removals.inputsSmelting().addAll(ScriptRecipeJson.itemIds(items(z), value(z, args.get(1), "ingredient")));
                        }
                    });
                }
                case "removeByInput" -> {
                    z.changes().count(kind);
                    if (args.isEmpty()) return badArgs(z, kind);
                    return guarded(z, kind, () -> z.changes().removals.inputsSmelting()
                            .addAll(ScriptRecipeJson.itemIds(items(z), value(z, args.get(0), "ingredient"))));
                }
                case "setFuel" -> {
                    z.changes().count(kind);
                    if (args.size() < 2) return badArgs(z, kind);
                    int burn = Z.toInt(args.get(1));
                    return guarded(z, kind, () -> {
                        List<String> ids = ScriptRecipeJson.itemIds(items(z), value(z, args.get(0), "ingredient"));
                        if (ids.isEmpty()) {
                            // an ore entry with no items yet: its tag, which the ore dictionary's items end up in (a data map takes tags)
                            String tag = args.get(0) instanceof ZOre ore ? z.host().oreTag(ore.name()) : null;
                            if (tag == null) throw new IllegalArgumentException("unknown item " + Z.str(args.get(0)));
                            z.changes().fuels.put("#" + tag, Math.max(0, burn));
                        }
                        for (String id : ids) z.changes().fuels.put(id, Math.max(0, burn));
                    });
                }
                case "getFuel" -> {
                    z.changes().count(kind);
                    return 0;
                }
                default -> {
                    return Z.NONE;
                }
            }
        }
    }

    // ------------------------------------------------------------------ ore dictionary, game, item utilities

    static final class OreDict implements ZenObject {
        @Override
        public String typeName() {
            return "IOreDict";
        }

        @Override
        public Object zget(Z z, String member) {
            if (member.equals("entries")) return new ArrayList<>();
            return new ZOre(member, 1);
        }

        @Override
        public Object zindex(Z z, Object key) {
            return new ZOre(Z.str(key), 1);
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            if (member.equals("get") && !args.isEmpty()) return new ZOre(Z.str(args.get(0)), 1);
            // MineTweaker's oreDict.add("name", item) form (the data path reads it too)
            if ((member.equals("add") || member.equals("remove")) && args.size() >= 2 && Z.norm(args.get(0)) instanceof String s) {
                return new ZOre(s, 1).zcall(z, member, args.subList(1, args.size()));
            }
            return Z.NONE;
        }
    }

    static final class Game implements ZenObject {
        @Override
        public String typeName() {
            return "IGame";
        }

        @Override
        public Object zget(Z z, String member) {
            return switch (member) {
                case "items", "liquids", "blocks", "entities", "enchantments", "potions", "biomes" -> new ArrayList<>();
                default -> Z.NONE;
            };
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            switch (member) {
                case "getLiquid" -> {
                    String name = args.isEmpty() ? "" : Z.str(args.get(0));
                    if (!z.host().liquidExists(name)) z.warnOnce("unknown liquid " + name);
                    return new ZLiquid(name, 1);
                }
                case "getItem" -> {
                    return args.isEmpty() ? null : ZItem.of(z.version(), Z.str(args.get(0)), args.size() > 1 ? Z.toInt(args.get(1)) : 0);
                }
                case "setLocalization", "setLocalisation" -> {
                    // a language entry of the client's generated resource pack (LegacyZenPlugin.generateLang)
                    z.changes().count("game." + member);
                    if (args.size() < 2) return badArgs(z, "game." + member);
                    if (args.size() == 2) z.changes().languages.add(new ZenChanges.Lang(null, Z.str(args.get(0)), Z.str(args.get(1))));
                    else z.changes().languages.add(new ZenChanges.Lang(Z.str(args.get(0)).toLowerCase(java.util.Locale.ROOT),
                            Z.str(args.get(1)), Z.str(args.get(2))));
                    return null;
                }
                case "getLocalization", "localize" -> {
                    return args.isEmpty() ? "" : Z.str(args.get(args.size() - 1));
                }
                default -> {
                    return Z.NONE;
                }
            }
        }
    }

    static final class ItemUtils implements ZenObject {
        @Override
        public String typeName() {
            return "IItemUtils";
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            switch (member) {
                case "getItem" -> {
                    if (args.isEmpty()) return null;
                    String name = Z.str(args.get(0));
                    int meta = args.size() > 1 ? Z.toInt(args.get(1)) : 0;
                    if (args.size() == 1 && name.split(":").length >= 3) {
                        String[] p = name.split(":");
                        name = p[0] + ":" + p[1];
                        meta = p[2].equals("*") ? -1 : Z.toInt(p[2]);
                    }
                    if (z.host().modernItemId(z.version(), name, meta) == null) return null; // CraftTweaker returns null for an unknown name
                    return ZItem.of(z.version(), name, meta);
                }
                case "getItemsByRegexRegistryName" -> {
                    List<Object> out = new ArrayList<>();
                    for (ZenHost.ItemRef r : z.host().itemsByRegex(args.isEmpty() ? ".*" : Z.str(args.get(0)))) {
                        out.add(ZItem.of(z.version(), r.name(), r.meta()));
                    }
                    return out;
                }
                default -> {
                    return Z.NONE;
                }
            }
        }
    }

    // ------------------------------------------------------------------ text, logging, mods, server

    private static final Map<String, String> FORMAT_CODES = Map.ofEntries(Map.entry("black", "0"), Map.entry("darkBlue", "1"),
            Map.entry("darkGreen", "2"), Map.entry("darkAqua", "3"), Map.entry("darkRed", "4"), Map.entry("darkPurple", "5"),
            Map.entry("gold", "6"), Map.entry("gray", "7"), Map.entry("darkGray", "8"), Map.entry("blue", "9"), Map.entry("green", "a"),
            Map.entry("aqua", "b"), Map.entry("red", "c"), Map.entry("lightPurple", "d"), Map.entry("yellow", "e"), Map.entry("white", "f"),
            Map.entry("obfuscated", "k"), Map.entry("bold", "l"), Map.entry("strikethrough", "m"), Map.entry("underline", "n"),
            Map.entry("italic", "o"), Map.entry("reset", "r"));

    static final class Formatter implements ZenObject {
        @Override
        public String typeName() {
            return "IFormatter";
        }

        @Override
        public Object zget(Z z, String member) {
            String code = FORMAT_CODES.get(member);
            return code == null ? Z.NONE : "§" + code;
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            String code = FORMAT_CODES.get(member);
            if (code == null) return Z.NONE;
            StringBuilder sb = new StringBuilder("§").append(code);
            for (Object a : args) sb.append(Z.str(a));
            return sb.append("§r").toString();
        }
    }

    static final class Logger implements ZenObject {
        @Override
        public String typeName() {
            return "ILogger";
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            String text = args.isEmpty() ? "" : Z.str(args.get(0));
            switch (member) {
                case "logInfo", "logCommand", "logDefault", "logPlayer", "info", "log" -> z.host().log("info", "[" + z.path() + "] " + text);
                case "logWarning", "warning", "warn" -> z.host().log("warn", "[" + z.path() + "] " + text);
                case "logError", "error" -> z.host().log("error", "[" + z.path() + "] " + text);
                default -> {
                    return Z.NONE;
                }
            }
            return null;
        }
    }

    static final class Print implements ZenObject, ZenObject.Callable {
        @Override
        public String typeName() {
            return "function";
        }

        @Override
        public Object zinvoke(Z z, List<Object> args) {
            z.host().log("info", "[" + z.path() + "] " + (args.isEmpty() ? "" : Z.str(args.get(0))));
            return null;
        }
    }

    static final class LoadedMods implements ZenObject {
        @Override
        public String typeName() {
            return "ILoadedMods";
        }

        @Override
        public Object zop(Z z, String op, Object other) {
            if (op.equals("in") || op.equals("has")) return z.host().modLoaded(Z.str(other));
            return Z.NONE;
        }

        @Override
        public Object zget(Z z, String member) {
            if (member.equals("length")) return z.host().loadedMods().size();
            return z.host().modLoaded(member) ? new Mod(member) : null;
        }

        @Override
        public Object zindex(Z z, Object key) {
            return zget(z, Z.str(key));
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            if (member.equals("contains") && !args.isEmpty()) return z.host().modLoaded(Z.str(args.get(0)));
            return Z.NONE;
        }

        List<Object> all(Z z) {
            List<Object> out = new ArrayList<>();
            for (String id : z.host().loadedMods()) out.add(new Mod(id));
            return out;
        }
    }

    record Mod(String id) implements ZenObject {
        @Override
        public String typeName() {
            return "IMod";
        }

        @Override
        public Object zget(Z z, String member) {
            return switch (member) {
                case "id", "name" -> id;
                case "version" -> "";
                case "items" -> new ArrayList<>();
                default -> Z.NONE;
            };
        }

        @Override
        public String toString() {
            return id;
        }
    }

    static final class Server implements ZenObject {
        @Override
        public String typeName() {
            return "IServer";
        }

        @Override
        public Object zget(Z z, String member) {
            return member.equals("commandManager") ? this : Z.NONE;
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            switch (member) {
                case "addCommand", "addMineTweakerCommand", "registerCommand" -> {
                    z.changes().loss("server." + member + " (script commands are not translated)");
                    return null;
                }
                case "isOp", "isCommandAdded" -> {
                    return false;
                }
                default -> {
                    return Z.NONE;
                }
            }
        }
    }

    /** CraftTweaker 4 event handlers ({@code events.onPlayerLoggedIn(function...)}): world events, not recipe data. */
    static final class Events implements ZenObject {
        @Override
        public String typeName() {
            return "IEventManager";
        }

        @Override
        public Object zcall(Z z, String member, List<Object> args) {
            z.changes().loss("event handler events." + member + " (not translated)");
            return null;
        }
    }
}
