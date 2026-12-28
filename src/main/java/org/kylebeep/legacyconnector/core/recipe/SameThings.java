package org.kylebeep.legacyconnector.core.recipe;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The same thing from different mods: a legacy mod's item and another mod's (or vanilla's) item with the same English name and the same
 * plain kind (a sapling, a plant or flower, leaves, a log, planks, a food, a seed) stand for one another, as the ore dictionary let packs
 * do by hand. Each such group gets a shared item tag (and block tag for its blocks), {@code legacyconnector:same/<kind>/<name>}, and every
 * translated legacy recipe that asks for one of them by item takes any of them. Only kinds that carry no progression are joined: tools,
 * armor, machines (blocks with a block entity), anything damageable or unstackable, ores and materials (those already share ore
 * dictionary tags) never are. A group needs items of two mods, at least one of them legacy; names that do not tell a species apart
 * ("Leaves", "Seeds", "Berry") join nothing. Switch: {@code oreDictionary.sameThings} (off by default: a joined item can then match two mods' recipes).
 * <p>
 * Each legacy version tells the kind of its own items from its legacy classes ({@link #addClassifier}); modern and vanilla items are
 * told from their modern classes.
 */
public final class SameThings {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SameThings");
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    /** The plain kinds that are joined; {@link #NONE}: an item a classifier knows and that is none of them (never joined). */
    public enum Kind { SAPLING, PLANT, LEAVES, LOG, PLANKS, FOOD, SEED, NONE }

    /** Tells the kind of the items it knows; null for an item it does not know (the next classifier, then the modern one, is asked). */
    @FunctionalInterface
    public interface Classifier {
        Kind kindOf(ItemStack stack);
    }

    private static final List<Classifier> CLASSIFIERS = new CopyOnWriteArrayList<>();

    /** Names that do not tell one species from another: two mods' "Leaves" are different trees. */
    private static final Set<String> GENERIC = Set.of("leaves", "leaf", "log", "logs", "wood", "planks", "plank", "sapling", "saplings", "flower",
            "flowers", "plant", "plants", "seeds", "seed", "crop", "crops", "berry", "berries", "fruit", "fruits", "mushroom", "bush", "herb", "herbs",
            "stem", "food", "meal", "vine", "vines", "grass", "weed", "weeds", "bark", "nut", "nuts");

    private SameThings() {}

    public static void addClassifier(Classifier c) {
        CLASSIFIERS.add(c);
    }

    /** A group: its tag and the item ids in it (registry order). */
    public record Group(Identifier tag, Kind kind, String name, List<Identifier> items) {}

    /** The groups of the items registered now. */
    public static List<Group> groups() {
        Map<String, Set<Identifier>> byKey = new TreeMap<>();
        Map<String, Kind> kinds = new LinkedHashMap<>();
        Map<String, String> names = new LinkedHashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (item == Items.AIR) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            try {
                ItemStack stack = new ItemStack(item);
                Kind kind = kindOf(stack);
                if (kind == null || kind == Kind.NONE) continue;
                String name = englishName(stack);
                if (name == null) continue;
                String norm = normalize(name);
                if (norm.length() < 3 || GENERIC.contains(norm)) continue;
                String key = kind.name().toLowerCase(Locale.ROOT) + "/" + norm;
                byKey.computeIfAbsent(key, k -> new LinkedHashSet<>()).add(id);
                kinds.putIfAbsent(key, kind);
                names.putIfAbsent(key, name);
            } catch (RuntimeException | LinkageError e) {
                LOG.debug("Could not look at item {}: {}", id, e.toString());
            }
        }
        List<Group> out = new ArrayList<>();
        for (var e : byKey.entrySet()) {
            Set<String> namespaces = new LinkedHashSet<>();
            boolean legacy = false;
            for (Identifier id : e.getValue()) {
                namespaces.add(id.getNamespace());
                legacy |= org.kylebeep.legacyconnector.api.LegacyApi.versionOfNamespace(id.getNamespace()).isPresent();
            }
            if (namespaces.size() < 2 || !legacy) continue;
            out.add(new Group(Identifier.fromNamespaceAndPath("legacyconnector", "same/" + e.getKey()), kinds.get(e.getKey()),
                    names.get(e.getKey()), List.copyOf(e.getValue())));
        }
        return out;
    }

    static Kind kindOf(ItemStack stack) {
        for (Classifier c : CLASSIFIERS) {
            Kind k = c.kindOf(stack);
            if (k != null) return k;
        }
        return modernKind(stack);
    }

    /** Kinds of modern and vanilla items, from their modern classes. */
    static Kind modernKind(ItemStack stack) {
        if (stack.getMaxStackSize() <= 1 || stack.isDamageableItem()) return Kind.NONE;
        Item item = stack.getItem();
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        if (item instanceof BlockItem bi) {
            Block b = bi.getBlock();
            if (b instanceof EntityBlock) return Kind.NONE;
            if (item instanceof ItemNameBlockItem && b instanceof BushBlock) return stack.has(DataComponents.FOOD) ? Kind.FOOD : Kind.SEED;
            if (b instanceof SaplingBlock) return Kind.SAPLING;
            if (b instanceof LeavesBlock) return Kind.LEAVES;
            if (b instanceof BushBlock) return Kind.PLANT;
            if (path.endsWith("_planks")) return Kind.PLANKS;
            if (b instanceof RotatedPillarBlock && (path.endsWith("_log") || path.endsWith("_stem"))) return Kind.LOG;
            return Kind.NONE;
        }
        return stack.has(DataComponents.FOOD) ? Kind.FOOD : Kind.NONE;
    }

    /** The English name, or null when it is not translated (a bare key). */
    static String englishName(ItemStack stack) {
        String name = stack.getHoverName().getString();
        if (name == null || name.isBlank()) return null;
        if (name.equals(stack.getItem().getDescriptionId()) || (name.indexOf(' ') < 0 && name.indexOf('.') >= 0)) return null;
        return name.strip();
    }

    /** Lower case letters and digits only ("Bamboo Shoot" and "bamboo shoot" and "Bamboo-Shoot" are one name). */
    static String normalize(String name) {
        String s = name.toLowerCase(Locale.ROOT).replace("&", "and");
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) b.append(c);
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ the generated pack

    /** Recipe pack contributor (runs after the legacy recipe contributors): the shared tags, and the legacy recipes widened to them. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA || !org.kylebeep.legacyconnector.core.LegacyConfig.sameThings()) return;
        List<Group> groups = groups();
        if (groups.isEmpty()) return;
        Map<String, String> tagOf = new LinkedHashMap<>();
        for (Group g : groups) {
            Set<String> items = new LinkedHashSet<>();
            Set<String> blocks = new LinkedHashSet<>();
            for (Identifier id : g.items()) {
                items.add(id.toString());
                tagOf.put(id.toString(), g.tag().toString());
                if (BuiltInRegistries.ITEM.getValue(id) instanceof BlockItem bi) blocks.add(BuiltInRegistries.BLOCK.getKey(bi.getBlock()).toString());
            }
            putTag(out, "item", g.tag(), items);
            if (!blocks.isEmpty()) putTag(out, "block", g.tag(), blocks);
            LOG.info("Same thing from different mods, {} \"{}\": {} (tag #{})", g.kind().name().toLowerCase(Locale.ROOT), g.name(), items, g.tag());
        }
        int widened = 0;
        for (String path : new ArrayList<>(out.keySet())) {
            if (!path.startsWith("data/") || !path.contains("/recipe/") || !path.endsWith(".json")) continue;
            try {
                JsonElement json = JsonParser.parseString(new String(out.get(path).get(), StandardCharsets.UTF_8));
                if (!json.isJsonObject() || !widen(json.getAsJsonObject(), tagOf)) continue;
                byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
                out.put(path, () -> bytes);
                widened++;
            } catch (RuntimeException e) {
                LOG.debug("Could not read generated recipe {}: {}", path, e.toString());
            }
        }
        LOG.info("Same things from different mods: {} group(s) of {} item(s) share a tag; {} legacy recipe(s) take any of a group",
                groups.size(), tagOf.size(), widened);
    }

    /** Rewrites the ingredients (never the result) of a recipe: an ingredient naming a grouped item takes the group's tag. */
    public static boolean widen(JsonObject recipe, Map<String, String> tagOf) {
        boolean changed = false;
        if (recipe.has("key") && recipe.get("key").isJsonObject()) {
            JsonObject key = recipe.getAsJsonObject("key");
            for (String k : new ArrayList<>(key.keySet())) {
                JsonElement w = widenIngredient(key.get(k), tagOf);
                if (w != null) {
                    key.add(k, w);
                    changed = true;
                }
            }
        }
        if (recipe.has("ingredients") && recipe.get("ingredients").isJsonArray()) {
            JsonArray list = recipe.getAsJsonArray("ingredients");
            for (int i = 0; i < list.size(); i++) {
                JsonElement w = widenIngredient(list.get(i), tagOf);
                if (w != null) {
                    list.set(i, w);
                    changed = true;
                }
            }
        }
        if (recipe.has("ingredient")) {
            JsonElement w = widenIngredient(recipe.get("ingredient"), tagOf);
            if (w != null) {
                recipe.add("ingredient", w);
                changed = true;
            }
        }
        return changed;
    }

    /** The widened ingredient, or null when nothing changes. Item ingredients with components (a legacy subtype) stay as they are. */
    static JsonElement widenIngredient(JsonElement ing, Map<String, String> tagOf) {
        if (ing == null) return null;
        if (ing.isJsonArray()) {
            JsonArray arr = ing.getAsJsonArray();
            boolean changed = false;
            JsonArray copy = new JsonArray();
            for (JsonElement e : arr) {
                JsonElement w = widenIngredient(e, tagOf);
                copy.add(w != null ? w : e);
                changed |= w != null;
            }
            return changed ? copy : null;
        }
        if (!ing.isJsonObject()) return null;
        JsonObject o = ing.getAsJsonObject();
        if (o.has("children")) {
            JsonElement w = widenIngredient(o.get("children"), tagOf);
            if (w == null) return null;
            JsonObject copy = o.deepCopy();
            copy.add("children", w);
            return copy;
        }
        if (o.size() != 1 || !o.has("item") || !o.get("item").isJsonPrimitive()) return null;
        String tag = tagOf.get(o.get("item").getAsString());
        if (tag == null) return null;
        JsonObject t = new JsonObject();
        t.addProperty("tag", tag);
        return t;
    }

    public static void putTag(Map<String, Supplier<byte[]>> out, String kind, Identifier tag, Set<String> ids) {
        JsonObject json = new JsonObject();
        json.addProperty("replace", false);
        JsonArray values = new JsonArray();
        for (String id : ids) {
            JsonObject v = new JsonObject();
            v.addProperty("id", id);
            v.addProperty("required", false);
            values.add(v);
        }
        json.add("values", values);
        byte[] bytes = GSON.toJson(json).getBytes(StandardCharsets.UTF_8);
        out.put("data/" + tag.getNamespace() + "/tags/" + kind + "/" + tag.getPath() + ".json", () -> bytes);
    }
}
