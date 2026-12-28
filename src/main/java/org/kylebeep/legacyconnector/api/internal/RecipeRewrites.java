package org.kylebeep.legacyconnector.api.internal;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.core.recipe.SameThings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@link org.kylebeep.legacyconnector.api.LegacyRecipes}: addon groups and result swaps, applied to the translated legacy recipes of the
 * generated recipe pack by a recipe contributor that runs after the legacy ones (it is added on the first call, after mod construction).
 */
public final class RecipeRewrites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/AddonRecipes");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    /** Tag -> item ids, in declaration order. */
    private static final Map<Identifier, Set<Identifier>> GROUPS = new LinkedHashMap<>();
    /** Item id -> the id recipes make instead. */
    private static final Map<String, String> RESULTS = new LinkedHashMap<>();
    private static boolean registered;
    /** Item -> the other items of its groups, built on first use after a change ({@link #sameAs}). */
    private static volatile Map<Item, List<Item>> sameAs;
    private static volatile boolean anyResult;

    private RecipeRewrites() {}

    public static synchronized void sameThing(Identifier tag, Collection<Identifier> items) {
        if (tag == null || items == null) throw new IllegalArgumentException("tag and items are required");
        GROUPS.computeIfAbsent(tag, t -> new LinkedHashSet<>()).addAll(items);
        sameAs = null;
        register();
    }

    public static synchronized void resultAs(Identifier from, Identifier to) {
        if (from == null || to == null) throw new IllegalArgumentException("from and to are required");
        if (!from.equals(to)) RESULTS.putIfAbsent(from.toString(), to.toString());
        anyResult = !RESULTS.isEmpty();
        register();
    }

    /**
     * The other items of {@code item}'s group ({@link #sameThing}; the first declared when it is in two), in declaration order; empty when
     * it is in none. For recipes
     * whose matching runs the legacy mod's own code (1.12.2's legacy-backed recipes), which the rewritten ingredients do not reach.
     */
    public static List<Item> sameAs(Item item) {
        Map<Item, List<Item>> map = sameAs;
        if (map == null) map = buildSameAs();
        List<Item> others = map.get(item);
        return others == null ? List.of() : others;
    }

    private static synchronized Map<Item, List<Item>> buildSameAs() {
        if (sameAs != null) return sameAs;
        Map<Item, Set<Item>> out = new java.util.HashMap<>();
        for (Set<Identifier> group : GROUPS.values()) {
            List<Item> items = new ArrayList<>();
            for (Identifier id : group) {
                if (BuiltInRegistries.ITEM.containsKey(id)) items.add(BuiltInRegistries.ITEM.getValue(id));
            }
            // an item in two groups takes the first one declared, as its recipe ingredients do
            for (Item a : items) {
                if (out.containsKey(a)) continue;
                Set<Item> others = new LinkedHashSet<>(items);
                others.remove(a);
                out.put(a, others);
            }
        }
        Map<Item, List<Item>> frozen = new java.util.HashMap<>();
        out.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
        sameAs = Map.copyOf(frozen);
        return sameAs;
    }

    /** Whether any group is declared. */
    public static boolean anyGroup() {
        return !GROUPS.isEmpty();
    }

    /**
     * {@code made} with its item swapped as {@link #resultAs} declares (count kept, components dropped, as in the rewritten recipe), or
     * {@code made} itself: for legacy-backed recipes, whose result the mod's own code makes.
     */
    public static ItemStack swapped(ItemStack made) {
        if (!anyResult || made == null || made.isEmpty()) return made;
        String to;
        synchronized (RecipeRewrites.class) {
            to = RESULTS.get(BuiltInRegistries.ITEM.getKey(made.getItem()).toString());
        }
        if (to == null) return made;
        Identifier id = Identifier.parse(to);
        if (!BuiltInRegistries.ITEM.containsKey(id)) return made;
        return new ItemStack(BuiltInRegistries.ITEM.getValue(id), made.getCount());
    }

    private static void register() {
        if (registered) return;
        registered = true;
        GeneratedPack.addRecipeContributor(RecipeRewrites::contribute);
    }

    static synchronized void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || (GROUPS.isEmpty() && RESULTS.isEmpty())) return;
        Map<String, String> tagOf = new LinkedHashMap<>();
        for (var g : GROUPS.entrySet()) {
            Set<String> items = new LinkedHashSet<>();
            Set<String> blocks = new LinkedHashSet<>();
            for (Identifier id : g.getValue()) {
                if (!BuiltInRegistries.ITEM.containsKey(id)) continue;
                items.add(id.toString());
                tagOf.putIfAbsent(id.toString(), g.getKey().toString());
                if (BuiltInRegistries.ITEM.getValue(id) instanceof BlockItem bi) blocks.add(BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString());
            }
            if (items.isEmpty()) continue;
            SameThings.putTag(out, "item", g.getKey(), items);
            if (!blocks.isEmpty()) SameThings.putTag(out, "block", g.getKey(), blocks);
        }
        Map<String, String> results = new LinkedHashMap<>();
        for (var e : RESULTS.entrySet()) {
            if (BuiltInRegistries.ITEM.containsKey(Identifier.parse(e.getValue()))) results.put(e.getKey(), e.getValue());
        }
        int widened = 0;
        int swapped = 0;
        for (String path : new ArrayList<>(out.keySet())) {
            if (!path.startsWith("data/") || !path.contains("/recipe/") || !path.endsWith(".json")) continue;
            try {
                JsonElement json = JsonParser.parseString(new String(out.get(path).get(), StandardCharsets.UTF_8));
                if (!json.isJsonObject()) continue;
                JsonObject recipe = json.getAsJsonObject();
                boolean w = !tagOf.isEmpty() && SameThings.widen(recipe, tagOf);
                boolean s = !results.isEmpty() && swapResult(recipe, results);
                if (!w && !s) continue;
                byte[] bytes = GSON.toJson(recipe).getBytes(StandardCharsets.UTF_8);
                out.put(path, () -> bytes);
                if (w) widened++;
                if (s) swapped++;
            } catch (RuntimeException e) {
                LOG.debug("Could not read generated recipe {}: {}", path, e.toString());
            }
        }
        LOG.info("Addon recipe changes: {} shared group(s) of {} item(s), {} legacy recipe(s) take a group; {} result swap(s), {} recipe(s) changed",
                GROUPS.size(), tagOf.size(), widened, results.size(), swapped);
    }

    /** Replaces the result's item ({@code result.id}) by its swap; the result's components are dropped. */
    static boolean swapResult(JsonObject recipe, Map<String, String> results) {
        if (!recipe.has("result") || !recipe.get("result").isJsonObject()) return false;
        JsonObject result = recipe.getAsJsonObject("result");
        if (!result.has("id") || !result.get("id").isJsonPrimitive()) return false;
        String to = results.get(result.get("id").getAsString());
        if (to == null) return false;
        result.addProperty("id", to);
        result.remove("components");
        return true;
    }

    /** Tests: forget every declaration. */
    static synchronized void reset() {
        GROUPS.clear();
        RESULTS.clear();
    }
}
