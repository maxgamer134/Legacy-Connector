package org.kylebeep.legacyconnector.core.scripts;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.neoforged.fml.loading.FMLPaths;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Call;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.ListV;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.MapV;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Null;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Num;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Ore;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Ref;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Str;
import org.kylebeep.legacyconnector.core.scripts.ScriptParser.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy pack scripts as modern data: the recipe statements of MineTweaker 3 (1.7.10), CraftTweaker 4 (1.12.2) and GroovyScript (1.12.2)
 * scripts become recipes and item tags of the generated data pack, and their removals a filter on the recipe list. Items are looked up as
 * the script's own version names them and fall through to modern items ({@code <create:andesite_alloy>} works in a 1.7.10 script), so a
 * legacy script reaches the whole pack. Read again on every data reload ({@code /reload} applies edited scripts).
 *
 * <p>Files: {@code legacy-scripts/1.7.10/**.zs}, {@code legacy-scripts/1.12.2/**.zs} (skipped while the original CraftTweaker 4 runs them)
 * and {@code legacy-scripts/groovy/**.groovy}. Statements: crafting (shaped, mirrored, shapeless; add, remove by output, by name, all),
 * furnace (add, remove by output or input), ore dictionary entries (add, add all, remove: item tags). Mod handlers ({@code mods.*}) and
 * anything else are listed per file and line in the log as not translated.
 */
public final class LegacyScripts {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Scripts");
    private static final String NS = "legacyconnector";

    /** What one reading produced. */
    private record Result(Map<String, JsonElement> recipes, Map<Identifier, Set<String>> tagAdds, Map<Identifier, Set<String>> tagRemoves,
                          ScriptRecipeJson.Removals removals) {}

    private static volatile Result last = empty();
    private static boolean registered;

    private LegacyScripts() {}

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        GeneratedPack.addRecipeContributor(LegacyScripts::contribute);
    }

    private static Result empty() {
        return new Result(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>(), ScriptRecipeJson.Removals.empty());
    }

    private static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Result r = read();
        last = r;
        for (var e : r.recipes().entrySet()) {
            byte[] bytes = e.getValue().toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + NS + "/recipe/scripts/" + e.getKey() + ".json", () -> bytes);
        }
        for (var e : r.tagAdds().entrySet()) {
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            JsonArray values = new JsonArray();
            for (String v : e.getValue()) {
                JsonObject o = new JsonObject();
                o.addProperty("id", v);
                o.addProperty("required", false);
                values.add(o);
            }
            tag.add("values", values);
            if (r.tagRemoves().containsKey(e.getKey())) {
                JsonArray remove = new JsonArray();
                r.tagRemoves().get(e.getKey()).forEach(remove::add);
                tag.add("remove", remove); // NeoForge tag entry removal
            }
            byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + e.getKey().getNamespace() + "/tags/item/" + e.getKey().getPath() + ".json", () -> bytes);
        }
        for (var e : r.tagRemoves().entrySet()) {
            if (r.tagAdds().containsKey(e.getKey())) continue;
            JsonObject tag = new JsonObject();
            tag.addProperty("replace", false);
            tag.add("values", new JsonArray());
            JsonArray remove = new JsonArray();
            e.getValue().forEach(remove::add);
            tag.add("remove", remove);
            byte[] bytes = tag.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + e.getKey().getNamespace() + "/tags/item/" + e.getKey().getPath() + ".json", () -> bytes);
        }
    }

    /**
     * The recipe list without what the scripts removed (the scripts' own recipes stay). Called by the recipe manager on every reload.
     */
    public static Map<Identifier, JsonElement> filterRecipes(Map<Identifier, JsonElement> recipes) {
        ScriptRecipeJson.Removals r = last.removals();
        if (r.isEmpty()) return recipes;
        Map<Identifier, JsonElement> out = new LinkedHashMap<>();
        int removed = 0;
        for (var e : recipes.entrySet()) {
            if (ScriptRecipeJson.removes(r, e.getKey(), e.getValue())) removed++;
            else out.put(e.getKey(), e.getValue());
        }
        if (removed > 0) LOG.info("Legacy scripts removed {} recipe(s)", removed);
        return out;
    }

    // ------------------------------------------------------------------ reading

    private static Result read() {
        Result r = empty();
        Path root = FMLPaths.GAMEDIR.get().resolve("legacy-scripts");
        if (!Files.isDirectory(root)) return r;
        Counter counter = new Counter();
        // With KubeJS installed the ZenScript folders run as translated KubeJS scripts (compat/kubejs), not here
        boolean zenScript = !kubeJsRunsZenScript();
        if (zenScript) readDir(root.resolve("1.7.10"), ".zs", "1.7.10", false, r, counter);
        if (zenScript && !originalCraftTweaker4Runs()) readDir(root.resolve("1.12.2"), ".zs", "1.12.2", false, r, counter);
        readDir(root.resolve("groovy"), ".groovy", "1.12.2", true, r, counter);
        boolean removedAll = counter.removeAll;
        Result done = new Result(r.recipes(), r.tagAdds(), r.tagRemoves(), r.removals().withAllCrafting(removedAll));
        if (counter.files > 0) {
            LOG.info("Legacy scripts: {} file(s), {} recipe(s) added, {} removal(s), {} ore dictionary change(s), {} statement(s) not translated",
                    counter.files, r.recipes().size(), counter.removals, counter.ore, counter.skipped);
        }
        return done;
    }

    /** The original CraftTweaker 4 (hosted 1.12.2 mod) runs the 1.12.2 scripts itself. */
    public static boolean originalCraftTweaker4Runs() {
        return org.kylebeep.legacyconnector.core.LegacyMods.shimHostedId("crafttweaker");
    }

    /**
     * True when KubeJS is installed and {@code scripts.kubejs} is on: the ZenScript folders ({@code 1.7.10}, {@code 1.12.2}) are translated
     * to KubeJS scripts and run there (compat/kubejs/LegacyZenPlugin), so this data path leaves them out. GroovyScript stays here.
     */
    public static boolean kubeJsRunsZenScript() {
        try {
            return org.kylebeep.legacyconnector.core.LegacyConfig.kubeJsScripts()
                    && org.kylebeep.legacyconnector.core.NativeMods.isLoaded("kubejs");
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    private static final class Counter {
        int files, removals, ore, skipped;
        boolean removeAll;
    }

    private static void readDir(Path dir, String ext, String version, boolean groovy, Result r, Counter counter) {
        if (!Files.isDirectory(dir)) return;
        List<Path> files;
        try (Stream<Path> s = Files.walk(dir)) {
            files = s.filter(p -> p.toString().endsWith(ext)).sorted().toList();
        } catch (IOException e) {
            LOG.warn("Could not list {}: {}", dir, e.toString());
            return;
        }
        for (Path f : files) {
            String text;
            try {
                text = Files.readString(f, StandardCharsets.UTF_8);
            } catch (IOException e) {
                LOG.warn("Could not read {}: {}", f, e.toString());
                continue;
            }
            counter.files++;
            String rel = dir.getParent().relativize(f).toString().replace('\\', '/');
            new FileReader(rel, version, r, counter).run(ScriptParser.statements(text, groovy));
        }
    }

    /** One script file: evaluates its statements in order. */
    private static final class FileReader {
        private final String file;
        private final String version;
        private final Result r;
        private final Counter counter;
        private final Map<String, Value> vars = new HashMap<>();
        private final ScriptRecipeJson.Items items;
        private int n;

        FileReader(String file, String version, Result r, Counter counter) {
            this.file = file;
            this.version = version;
            this.items = ScriptRecipeJson.game(version);
            this.r = r;
            this.counter = counter;
        }

        void run(List<ScriptParser.Statement> statements) {
            for (var st : statements) {
                Value v;
                try {
                    v = ScriptParser.parse(st.text(), vars);
                } catch (RuntimeException e) {
                    skip(st, "could not be read");
                    continue;
                }
                if (v == null) continue; // declaration or import
                try {
                    if (!apply(v)) skip(st, "not translated");
                } catch (RuntimeException e) {
                    skip(st, e.getMessage() == null ? e.toString() : e.getMessage());
                }
            }
        }

        private void skip(ScriptParser.Statement st, String why) {
            counter.skipped++;
            String text = st.text().length() > 120 ? st.text().substring(0, 120) + "..." : st.text();
            LOG.info("{}:{}: {} ({})", file, st.line(), why, text.replace('\n', ' '));
        }

        private boolean apply(Value v) {
            if (!(v instanceof Call c)) return v instanceof Num || v instanceof Str; // a bare value: nothing to do
            String target = c.target() instanceof Ref ref ? ref.path() : c.target() == null ? "" : null;
            List<Value> a = c.args();
            // ore dictionary entries: <ore:x>.add(...), ore('x').add(...), oreDict.add('x', item)
            if (c.target() instanceof Ore ore) return oreChange(ore.name(), c.name(), a);
            if ("oreDict".equals(target) && a.size() >= 2 && a.get(0) instanceof Str s) {
                return oreChange(s.text(), c.name(), a.subList(1, a.size()));
            }
            if (target != null && (target.equals("recipes") || target.equals("crafting"))) return crafting(c.name(), a);
            if (target != null && target.equals("furnace")) return furnace(c.name(), a);
            // Groovy builders: crafting.shapedBuilder().output(x)...register()
            if (c.name().equals("register")) return builder(c);
            return false;
        }

        private boolean crafting(String method, List<Value> a) {
            List<Value> args = new ArrayList<>(a);
            String name = null;
            if (!args.isEmpty() && args.get(0) instanceof Str s && method.startsWith("add")) {
                name = s.text(); // CraftTweaker 4 / GroovyScript recipe name
                args.remove(0);
            }
            switch (method) {
                case "addShaped", "addShapedMirrored", "addMirrored" -> {
                    if (args.size() < 2 || !(args.get(1) instanceof ListV grid)) return false;
                    return add(name, shaped(args.get(0), grid.items()));
                }
                case "addShapeless" -> {
                    if (args.size() < 2 || !(args.get(1) instanceof ListV list)) return false;
                    return add(name, shapeless(args.get(0), list.items()));
                }
                case "remove", "removeShaped", "removeShapeless", "removeByOutput" -> {
                    if (args.isEmpty()) return false;
                    if (args.get(0) instanceof Str s) { // GroovyScript: crafting.remove('mod:name') is a recipe id
                        Identifier id = Identifier.tryParse(s.text());
                        if (id == null) return false;
                        r.removals().ids().add(id);
                    } else {
                        for (String id : itemIds(args.get(0))) r.removals().outputsCrafting().add(id);
                    }
                    counter.removals++;
                    return true;
                }
                case "removeByRecipeName", "removeByName" -> {
                    if (args.isEmpty() || !(args.get(0) instanceof Str s) || Identifier.tryParse(s.text()) == null) return false;
                    r.removals().ids().add(Identifier.parse(s.text()));
                    counter.removals++;
                    return true;
                }
                case "removeAll" -> {
                    counter.removeAll = true;
                    counter.removals++;
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }

        private boolean furnace(String method, List<Value> a) {
            switch (method) {
                case "addRecipe", "add" -> {
                    if (a.size() < 2) return false;
                    // MineTweaker/CraftTweaker: (output, input[, xp]); GroovyScript: (input, output[, xp])
                    boolean groovy = method.equals("add");
                    Value out = groovy ? a.get(1) : a.get(0);
                    Value in = groovy ? a.get(0) : a.get(1);
                    float xp = a.size() > 2 && a.get(2) instanceof Num n ? (float) n.value() : 0f;
                    return add(null, ScriptRecipeJson.smelting(items, out, in, xp));
                }
                case "remove", "removeByOutput" -> {
                    if (a.isEmpty()) return false;
                    for (String id : itemIds(a.get(0))) r.removals().outputsSmelting().add(id);
                    if (a.size() > 1) for (String id : itemIds(a.get(1))) r.removals().inputsSmelting().add(id);
                    counter.removals++;
                    return true;
                }
                case "removeByInput" -> {
                    if (a.isEmpty()) return false;
                    for (String id : itemIds(a.get(0))) r.removals().inputsSmelting().add(id);
                    counter.removals++;
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }

        /** GroovyScript's builder chain: shapedBuilder()/shapelessBuilder() with output, matrix/shape, key, input, name. */
        private boolean builder(Call register) {
            List<Call> chain = new ArrayList<>();
            Value v = register;
            while (v instanceof Call c) {
                chain.add(0, c);
                v = c.target();
            }
            if (chain.isEmpty()) return false;
            String kind = chain.get(0).name();
            Value output = null;
            String name = null;
            List<String> rows = new ArrayList<>();
            Map<String, Value> keys = new LinkedHashMap<>();
            List<Value> inputs = new ArrayList<>();
            for (Call c : chain) {
                List<Value> a = c.args();
                switch (c.name()) {
                    case "output" -> output = a.isEmpty() ? null : a.get(0);
                    case "name" -> name = a.isEmpty() || !(a.get(0) instanceof Str s) ? null : s.text();
                    case "matrix", "shape", "row" -> {
                        for (Value x : a) {
                            if (x instanceof Str s) rows.add(s.text());
                            else if (x instanceof ListV l) for (Value y : l.items()) if (y instanceof Str s) rows.add(s.text());
                        }
                    }
                    case "key" -> {
                        if (a.size() >= 2 && a.get(0) instanceof Str s) keys.put(s.text(), a.get(1));
                        else if (a.size() == 1 && a.get(0) instanceof MapV m) keys.putAll(m.entries());
                    }
                    case "input" -> {
                        for (Value x : a) {
                            if (x instanceof ListV l) inputs.addAll(l.items());
                            else inputs.add(x);
                        }
                    }
                    default -> { /* register, mirrored, setOutputItemTransformer... */ }
                }
            }
            if (output == null) return false;
            if (kind.equals("shapedBuilder") && !rows.isEmpty()) {
                List<Value> grid = new ArrayList<>();
                for (String row : rows) {
                    List<Value> line = new ArrayList<>();
                    for (char ch : row.toCharArray()) line.add(ch == ' ' ? new Null() : keys.getOrDefault(String.valueOf(ch), new Null()));
                    grid.add(new ListV(line));
                }
                return add(name, shaped(output, grid));
            }
            if (kind.equals("shapelessBuilder") && !inputs.isEmpty()) return add(name, shapeless(output, inputs));
            return false;
        }

        private boolean oreChange(String ore, String method, List<Value> a) {
            Identifier tag = tagFor(ore);
            switch (method) {
                case "add", "addItems" -> {
                    for (Value x : a) for (String id : itemIds(x)) r.tagAdds().computeIfAbsent(tag, k -> new LinkedHashSet<>()).add(id);
                }
                case "addAll" -> {
                    for (Value x : a) if (x instanceof Ore other) r.tagAdds().computeIfAbsent(tag, k -> new LinkedHashSet<>()).add("#" + tagFor(other.name()));
                }
                case "remove", "removeItems" -> {
                    for (Value x : a) for (String id : itemIds(x)) r.tagRemoves().computeIfAbsent(tag, k -> new LinkedHashSet<>()).add(id);
                }
                default -> {
                    return false;
                }
            }
            counter.ore++;
            return true;
        }

        private boolean add(String name, JsonObject recipe) {
            if (recipe == null) return false;
            String path = ScriptRecipeJson.recipePath(file, name != null ? name : "recipe_" + (++n));
            r.recipes().put(path, recipe);
            return true;
        }

        private JsonObject shaped(Value output, List<Value> grid) {
            return ScriptRecipeJson.shaped(items, output, grid);
        }

        private JsonObject shapeless(Value output, List<Value> inputs) {
            return ScriptRecipeJson.shapeless(items, output, inputs);
        }

        /** Modern item ids for a value: an item (any meta: every listed subtype), alternatives, a list. */
        private List<String> itemIds(Value v) {
            return ScriptRecipeJson.itemIds(items, v);
        }
    }

    /** The item tag an ore dictionary name became (the layer's ore dictionary bridge decides it for every version). */
    static Identifier tagFor(String ore) {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.OreDictBridge.tagFor(ore);
    }

    /** The id {@code BuiltInRegistries} resolves an id or alias to, or null. */
    static String registered(Identifier id) {
        return BuiltInRegistries.ITEM.getOptional(id).map(item -> BuiltInRegistries.ITEM.getKey(item).toString()).orElse(null);
    }
}
