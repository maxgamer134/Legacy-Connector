package org.kylebeep.legacyconnector.core.scripts;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Alt;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Conditioned;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Liquid;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Tagged;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Item;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.ListV;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Null;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Ore;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Value;

/**
 * The recipe JSON and the removal rules that legacy script statements become. Shared by the data path ({@link LegacyScripts}) and the
 * KubeJS runtime ({@code compat/kubejs}), so a script gives the same recipes whichever path runs it.
 */
public final class ScriptRecipeJson {
    private ScriptRecipeJson() {}

    /** Item and ore lookups: in the game {@link #game(String)}; tests pass their own. */
    public interface Items {
        /** The modern item id of a script item ({@code mod:name}, meta), or null when nothing has that name. */
        String modernId(String name, int meta);

        /** The item tag an ore dictionary name became. */
        Identifier tag(String ore);

        /** What a script item with that legacy data tag becomes (the layer's legacy-NBT conversion); null when it cannot be worked out. */
        default TagForm tagged(String name, int meta, Map<String, Object> tag) {
            return null;
        }

        /** The modern fluid id of a legacy liquid name, or null. */
        default String fluid(String liquid) {
            return null;
        }
    }

    /**
     * A legacy data tag in modern form. {@code result}: the components of the converted stack (a recipe result's {@code components}).
     * {@code match}: the components an ingredient requires (names, lore, enchantments the tag held); {@code data}: the rest of the tag as
     * SNBT, which an ingredient's custom data must contain (CraftTweaker matched a tag as "contains"), or null.
     */
    public record TagForm(JsonObject result, JsonObject match, String data) {}

    /** Lookups as the game resolves them for a script of {@code version} ("1.7.10" or "1.12.2"). */
    public static Items game(String version) {
        return new Items() {
            @Override public String modernId(String name, int meta) { return ItemLookup.modernId(name, meta, version); }
            @Override public Identifier tag(String ore) { return LegacyScripts.tagFor(ore); }
            @Override public TagForm tagged(String name, int meta, Map<String, Object> tag) { return ScriptStacks.tagged(version, name, meta, tag); }
            @Override public String fluid(String liquid) { return ScriptStacks.fluid(version, liquid); }
        };
    }

    /** A recipe path below {@code legacyconnector:scripts/}: the script's path without extension, then the recipe name. */
    public static String recipePath(String file, String name) {
        return (file.replaceAll("\\.(zs|groovy)$", "") + "/" + name).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]", "_");
    }

    public static JsonObject shaped(Items items, Value output, List<Value> grid) {
        List<List<Value>> rows = new ArrayList<>();
        int width = 0;
        for (Value row : grid) {
            List<Value> cells = row instanceof ListV l ? l.items() : List.of(row);
            rows.add(cells);
            width = Math.max(width, cells.size());
        }
        Map<String, Character> symbols = new LinkedHashMap<>();
        JsonObject key = new JsonObject();
        JsonArray pattern = new JsonArray();
        for (List<Value> cells : rows) {
            StringBuilder line = new StringBuilder();
            for (int i = 0; i < width; i++) {
                Value cell = i < cells.size() ? cells.get(i) : new Null();
                if (cell instanceof Null) {
                    line.append(' ');
                    continue;
                }
                String sig = cell.toString();
                Character ch = symbols.get(sig);
                if (ch == null) {
                    ch = (char) ('A' + symbols.size());
                    symbols.put(sig, ch);
                    key.add(String.valueOf(ch), ingredient(items, cell));
                }
                line.append(ch);
            }
            pattern.add(line.toString());
        }
        JsonObject j = new JsonObject();
        j.addProperty("type", "minecraft:crafting_shaped");
        j.addProperty("category", "misc");
        j.add("pattern", pattern);
        j.add("key", key);
        j.add("result", result(items, output));
        List<Value> cells = new ArrayList<>();
        rows.forEach(cells::addAll);
        return withRemainders(items, j, cells, "legacyconnector:script_shaped");
    }

    /**
     * What CraftTweaker's transformers ({@code reuse}, {@code noReturn}, {@code giveBack}, {@code transformDamage}, {@code transformReplace})
     * leave in the grid: a {@code legacyconnector:script_shaped}/{@code script_shapeless} recipe with one rule per such ingredient
     * ({@code core/scripts/ScriptCraftingRecipe}). Without one the recipe stays vanilla.
     */
    private static JsonObject withRemainders(Items items, JsonObject recipe, List<Value> cells, String type) {
        JsonArray rules = new JsonArray();
        Set<String> seen = new LinkedHashSet<>();
        for (Value cell : cells) {
            if (!(cell instanceof Conditioned c) || c.remainder() == null || !seen.add(c.toString())) continue;
            JsonObject rule = new JsonObject();
            rule.add("ingredient", ingredient(items, c));
            rule.addProperty("kind", c.remainder());
            if (c.remainder().equals("damage")) rule.addProperty("damage", Math.max(1, c.damage()));
            if (c.remainder().equals("function")) rule.addProperty("function", c.transform());
            if (c.remainder().equals("replace")) {
                if (c.replaceWith() == null || c.replaceWith() instanceof Null) rule.addProperty("kind", "none");
                else rule.add("item", result(items, c.replaceWith()));
            }
            rules.add(rule);
        }
        if (rules.isEmpty()) return recipe;
        recipe.addProperty("type", type);
        recipe.add("remainders", rules);
        return recipe;
    }

    /** How many of an ingredient a shapeless recipe takes ({@code <x> * 3}). */
    private static int countOf(Value v) {
        if (v instanceof Item i) return Math.max(1, i.count());
        if (v instanceof Ore o) return Math.max(1, o.count());
        if (v instanceof Tagged t) return countOf(t.item());
        if (v instanceof Conditioned c) return countOf(c.base());
        return 1;
    }

    public static JsonObject shapeless(Items items, Value output, List<Value> inputs) {
        JsonArray ingredients = new JsonArray();
        for (Value v : inputs) {
            int count = countOf(v);
            JsonElement ing = ingredient(items, v);
            for (int k = 0; k < count; k++) ingredients.add(ing);
        }
        JsonObject j = new JsonObject();
        j.addProperty("type", "minecraft:crafting_shapeless");
        j.addProperty("category", "misc");
        j.add("ingredients", ingredients);
        j.add("result", result(items, output));
        return withRemainders(items, j, inputs, "legacyconnector:script_shapeless");
    }

    public static JsonObject smelting(Items items, Value output, Value input, float xp) {
        JsonObject j = new JsonObject();
        j.addProperty("type", "minecraft:smelting");
        j.add("ingredient", ingredient(items, input));
        j.add("result", result(items, output));
        j.addProperty("experience", xp);
        j.addProperty("cookingtime", 200);
        return j;
    }

    public static JsonElement ingredient(Items items, Value v) {
        if (v instanceof Tagged t) {
            String id = single(items, t.item());
            TagForm form = items.tagged(t.item().name(), t.item().meta(), t.tag());
            if (form == null) throw new IllegalArgumentException("the data tag of " + describe(t.item()) + " has no component form");
            JsonObject base = plain(id);
            if (form.match() != null && form.match().size() > 0) {
                // CraftTweaker matched an ingredient's tag as "contains": other components may be present too (not strict)
                base = new JsonObject();
                base.addProperty("type", "neoforge:components");
                base.addProperty("items", id);
                base.add("components", form.match());
                base.addProperty("strict", false);
            }
            if (form.data() == null) return base;
            JsonObject j = new JsonObject();
            j.addProperty("type", "legacyconnector:script");
            j.add("base", base);
            j.addProperty("nbt", form.data());
            return j;
        }
        if (v instanceof Liquid l) {
            String fluid = items.fluid(l.name());
            if (fluid == null) {
                // no fluid of that name, but the vanilla container of it (milk without NeoForge's milk fluid)
                if (l.name().equalsIgnoreCase("milk")) return plain("minecraft:milk_bucket");
                throw new IllegalArgumentException("unknown liquid " + l.name());
            }
            JsonObject j = new JsonObject();
            j.addProperty("type", "legacyconnector:script");
            j.addProperty("fluid", fluid);
            j.addProperty("amount", Math.max(1, l.amount()));
            return j;
        }
        if (v instanceof Conditioned c) {
            JsonElement base = ingredient(items, c.base());
            if (c.minDamage() < 0 && c.maxDamage() < 0 && c.conditions().isEmpty()) return base;
            JsonObject j = new JsonObject();
            j.addProperty("type", "legacyconnector:script");
            j.add("base", base);
            if (c.minDamage() >= 0) j.addProperty("min_damage", c.minDamage());
            if (c.maxDamage() >= 0) j.addProperty("max_damage", c.maxDamage());
            if (!c.conditions().isEmpty()) {
                JsonArray keys = new JsonArray();
                c.conditions().forEach(keys::add);
                j.add("conditions", keys);
            }
            return j;
        }
        if (v instanceof Ore o) {
            JsonObject j = new JsonObject();
            j.addProperty("tag", items.tag(o.name()).toString());
            return j;
        }
        if (v instanceof Alt alt) {
            // a custom alternative (components, fluid, conditions) needs NeoForge's compound ingredient
            List<JsonElement> options = new ArrayList<>();
            for (Value x : alt.options()) options.add(ingredient(items, x));
            JsonElement e = org.kylebeep.legacyconnector.core.recipe.IngredientAlternatives.of(options);
            if (e == null) throw new IllegalArgumentException("no alternative in " + describe(v));
            return e;
        }
        List<String> ids = itemIds(items, v);
        if (ids.isEmpty()) throw new IllegalArgumentException("unknown item " + describe(v));
        if (ids.size() == 1) {
            JsonObject j = new JsonObject();
            j.addProperty("item", ids.get(0));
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

    public static JsonObject result(Items items, Value v) {
        Map<String, Object> tag = null;
        if (v instanceof Tagged t) {
            tag = t.tag();
            v = t.item();
        }
        if (!(v instanceof Item i)) throw new IllegalArgumentException("the result is not an item: " + describe(v));
        List<String> ids = itemIds(items, i);
        if (ids.isEmpty()) throw new IllegalArgumentException("unknown item " + i.name());
        JsonObject j = new JsonObject();
        j.addProperty("id", ids.get(0));
        j.addProperty("count", Math.max(1, i.count()));
        if (tag != null) {
            TagForm form = items.tagged(i.name(), i.meta(), tag);
            if (form == null) throw new IllegalArgumentException("the data tag of " + describe(i) + " has no component form");
            if (form.result() != null && form.result().size() > 0) j.add("components", form.result());
        }
        return j;
    }

    private static String single(Items items, Item i) {
        List<String> ids = itemIds(items, i);
        if (ids.isEmpty()) throw new IllegalArgumentException("unknown item " + describe(i));
        return ids.get(0);
    }

    private static JsonObject plain(String id) {
        JsonObject j = new JsonObject();
        j.addProperty("item", id);
        return j;
    }

    /** Modern item ids for a value: an item, alternatives, a list. */
    public static List<String> itemIds(Items items, Value v) {
        List<String> out = new ArrayList<>();
        if (v instanceof Item i) {
            String id = items.modernId(i.name(), i.meta());
            if (id != null) out.add(id);
        } else if (v instanceof Tagged t) {
            out.addAll(itemIds(items, t.item()));
        } else if (v instanceof Conditioned c) {
            out.addAll(itemIds(items, c.base()));
        } else if (v instanceof Alt alt) {
            for (Value x : alt.options()) out.addAll(itemIds(items, x));
        } else if (v instanceof ListV l) {
            for (Value x : l.items()) out.addAll(itemIds(items, x));
        }
        return out;
    }

    public static String describe(Value v) {
        return v instanceof Item i ? "<" + i.name() + (i.meta() > 0 ? ":" + i.meta() : "") + ">" : v.toString();
    }

    // ------------------------------------------------------------------ removals

    /** What a set of scripts removed from the recipe list (the scripts' own recipes, {@code legacyconnector:scripts/...}, stay). */
    public record Removals(Set<String> outputsCrafting, Set<String> outputsSmelting, Set<String> inputsSmelting, Set<Identifier> ids,
                           Set<String> modsCrafting, boolean allCrafting, List<Filtered> filtered, List<Exact> exact) {
        public static Removals empty() {
            return new Removals(new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>(), new LinkedHashSet<>(),
                    false, new ArrayList<>(), new ArrayList<>());
        }

        public Removals withAllCrafting(boolean all) {
            return new Removals(outputsCrafting, outputsSmelting, inputsSmelting, ids, modsCrafting, all, filtered, exact);
        }

        public boolean isEmpty() {
            return !allCrafting && outputsCrafting.isEmpty() && outputsSmelting.isEmpty() && inputsSmelting.isEmpty() && ids.isEmpty()
                    && modsCrafting.isEmpty() && filtered.isEmpty() && exact.isEmpty();
        }
    }

    /**
     * CraftTweaker's {@code recipes.remove(output, true)}: crafting recipes whose result is exactly that stack ({@code matchesExact}: the same
     * item and the same data, the count aside). {@code result}: the script stack as a recipe result ({@link #result}: id and components).
     */
    public record Exact(String output, JsonObject result) {}

    /** Two recipe results as stacks: the same item and the same components (the count aside). */
    public interface SameResult {
        boolean test(JsonObject script, JsonObject recipe);
    }

    /** Without registries: the same item id and equal {@code components} objects (absent: none). */
    public static final SameResult SAME_COMPONENTS = (a, b) -> {
        JsonElement ca = a.get("components"), cb = b.get("components");
        boolean emptyA = ca == null || ca.isJsonObject() && ca.getAsJsonObject().isEmpty();
        boolean emptyB = cb == null || cb.isJsonObject() && cb.getAsJsonObject().isEmpty();
        return emptyA ? emptyB : ca.equals(cb);
    };

    /** The crafting shape a {@link Filtered} removal is limited to. */
    public enum Shape { SHAPED, SHAPELESS }

    /**
     * CraftTweaker's {@code removeShaped(output, grid)} / {@code removeShapeless(output, inputs, wildcard)}: crafting recipes of that shape whose
     * result is one of {@code outputs}; with a {@code filter} (null: none) only those whose ingredients match it. Shaped: one list per row, a cell
     * is the item ids the script ingredient accepts or null for an empty cell. Shapeless: one row, every entry the ids one script ingredient accepts.
     */
    public record Filtered(Set<String> outputs, Shape shape, List<List<Set<String>>> filter, boolean wildcard) {}

    /** True when {@code r} removes the recipe {@code id} with the JSON {@code json} (ingredient tags unknown: a tag cell matches no filter). */
    public static boolean removes(Removals r, Identifier id, JsonElement json) {
        return removes(r, id, json, tag -> List.of());
    }

    /**
     * True when {@code r} removes the recipe {@code id} with the JSON {@code json}; {@code tagItems} answers the item ids of an item tag in
     * the tag's order (the reload's tags), for the ingredient filters.
     */
    public static boolean removes(Removals r, Identifier id, JsonElement json, Function<Identifier, List<String>> tagItems) {
        return removes(r, id, json, tagItems, SAME_COMPONENTS);
    }

    /** As above; {@code same} compares an exact removal's stack with a recipe's result. */
    public static boolean removes(Removals r, Identifier id, JsonElement json, Function<Identifier, List<String>> tagItems,
                                  SameResult same) {
        if (id.getNamespace().equals("legacyconnector") && id.getPath().startsWith("scripts/")) return false;
        if (r.ids().contains(id)) return true;
        if (json == null || !json.isJsonObject()) return false;
        JsonObject o = json.getAsJsonObject();
        String type = o.has("type") && o.get("type").isJsonPrimitive() ? o.get("type").getAsString() : "";
        String output = resultId(o);
        boolean crafting = type.startsWith("minecraft:crafting_") && !type.equals("minecraft:crafting_special_repairitem");
        if (crafting && (r.allCrafting() || output != null && r.outputsCrafting().contains(output)
                || r.modsCrafting().contains(id.getNamespace()))) return true;
        if (crafting && output != null) {
            for (Filtered f : r.filtered()) if (filteredRemoves(f, output, o, tagItems)) return true;
            JsonElement res = o.get("result");
            for (Exact e : r.exact()) {
                if (e.output().equals(output) && res != null && res.isJsonObject() && same.test(e.result(), res.getAsJsonObject())) return true;
            }
        }
        if (type.equals("minecraft:smelting")) {
            if (output != null && r.outputsSmelting().contains(output)) return true;
            if (o.has("ingredient")) for (String in : ingredientIds(o.get("ingredient"))) if (r.inputsSmelting().contains(in)) return true;
        }
        return false;
    }

    private static boolean filteredRemoves(Filtered f, String output, JsonObject o, Function<Identifier, List<String>> tagItems) {
        if (!f.outputs().contains(output)) return false;
        boolean shaped = o.has("pattern") && o.has("key");
        if (f.shape() == Shape.SHAPED) {
            if (!shaped) return false;
            return f.filter() == null || shapedMatches(f.filter(), o, tagItems);
        }
        if (shaped || !o.has("ingredients") || !o.get("ingredients").isJsonArray()) return false;
        return f.filter() == null || shapelessMatches(f.filter().get(0), f.wildcard(), o.getAsJsonArray("ingredients"), tagItems);
    }

    /**
     * CraftTweaker 4's shaped comparison: the grid's width (its longest row) and height equal the recipe's, and cell by cell an empty script
     * cell needs an empty recipe cell and any other needs a recipe ingredient whose first item it accepts (CraftTweaker tested the first stack
     * of the recipe's ingredient, unmirrored).
     */
    private static boolean shapedMatches(List<List<Set<String>>> grid, JsonObject o, Function<Identifier, List<String>> tagItems) {
        JsonArray pattern = o.getAsJsonArray("pattern");
        JsonObject key = o.getAsJsonObject("key");
        int height = pattern.size(), width = 0;
        for (JsonElement row : pattern) width = Math.max(width, row.getAsString().length());
        int gridWidth = 0;
        for (List<Set<String>> row : grid) gridWidth = Math.max(gridWidth, row.size());
        if (grid.size() != height || gridWidth != width) return false;
        for (int j = 0; j < height; j++) {
            String row = pattern.get(j).getAsString();
            List<Set<String>> cells = grid.get(j);
            for (int k = 0; k < width; k++) {
                Set<String> cell = k < cells.size() ? cells.get(k) : null;
                char c = k < row.length() ? row.charAt(k) : ' ';
                String first = c == ' ' ? "" : key.has(String.valueOf(c)) ? firstItem(key.get(String.valueOf(c)), tagItems) : "";
                if (cell == null) {
                    if (first == null || !first.isEmpty()) return false;
                } else if (first == null || first.isEmpty() || !cell.contains(first)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * CraftTweaker 4's shapeless comparison: no more script ingredients than the recipe has, exactly as many unless {@code wildcard}, and each
     * script ingredient accepts the first item of some recipe ingredient (not one to one: one recipe ingredient may answer several).
     */
    private static boolean shapelessMatches(List<Set<String>> inputs, boolean wildcard, JsonArray ingredients,
                                            Function<Identifier, List<String>> tagItems) {
        if (inputs.size() > ingredients.size()) return false;
        if (!wildcard && inputs.size() < ingredients.size()) return false;
        List<String> firsts = new ArrayList<>();
        for (JsonElement e : ingredients) firsts.add(firstItem(e, tagItems));
        for (Set<String> in : inputs) {
            boolean found = false;
            for (String first : firsts) found |= first != null && !first.isEmpty() && in.contains(first);
            if (!found) return false;
        }
        return true;
    }

    /**
     * The first item of a recipe ingredient's JSON (1.12's {@code getMatchingStacks()[0]}): an item, a tag's first item, the first alternative's;
     * "" for an ingredient with no items, null for an ingredient type this cannot read (it matches no filter cell).
     */
    static String firstItem(JsonElement e, Function<Identifier, List<String>> tagItems) {
        if (e == null || e.isJsonNull()) return "";
        if (e.isJsonArray()) return e.getAsJsonArray().isEmpty() ? "" : firstItem(e.getAsJsonArray().get(0), tagItems);
        if (!e.isJsonObject()) return null;
        JsonObject j = e.getAsJsonObject();
        if (j.has("type")) return null;
        if (j.has("item")) return j.get("item").getAsString();
        if (j.has("tag")) {
            Identifier tag = Identifier.tryParse(j.get("tag").getAsString());
            List<String> items = tag == null ? List.of() : tagItems.apply(tag);
            return items == null || items.isEmpty() ? "" : items.get(0);
        }
        return null;
    }

    private static String resultId(JsonObject o) {
        if (!o.has("result")) return null;
        JsonElement res = o.get("result");
        if (res.isJsonPrimitive()) return res.getAsString();
        if (res.isJsonObject()) {
            JsonObject ro = res.getAsJsonObject();
            if (ro.has("id")) return ro.get("id").getAsString();
            if (ro.has("item")) return ro.get("item").getAsString();
        }
        return null;
    }

    private static List<String> ingredientIds(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) out.addAll(ingredientIds(x));
        else if (e.isJsonObject() && e.getAsJsonObject().has("item")) out.add(e.getAsJsonObject().get("item").getAsString());
        return out;
    }
}
