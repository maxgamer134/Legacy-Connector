package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import org.kylepitcock.legacyconnector.compat.MetalCatalog;
import org.kylepitcock.legacyconnector.compat.MetalCatalog.Metal;

/**
 * Tetra materials for other mods' hides, scales, fibres, bones and rods (the materials of Tetra's handles, bindings, straps, grips and bone
 * heads; Tetranomicon's categories for other mods' items). Only the hand-reviewed items of legacyconnector/tetra-extra-materials.tsv become
 * materials (guessing by item name took tool parts made of bone and tools named rods); categories skin, scale, fibre, bone and rod. Their stats are Tetra's own leather, turtle
 * scute and string, scaled by the listed tier (how much goes into making it) or the item's rarity, whichever is higher, as Tetra's phantom membrane and
 * dragon sinew are worth more than string.
 */
final class TetraExtraMaterials {
    private TetraExtraMaterials() {}

    /** One category's base material (Tetra's own of that category) and how it is recognised. */
    record Template(String category, float primary, float secondary, float tertiary, int durability, int integrityGain,
                    int magic, String toolLevel, float efficiency, String requiredTool, String requiredLevel, String[] textures, String source) {}

    /** The categories, with Tetra's own material of each as the base. */
    static final Map<String, Template> TEMPLATES = new LinkedHashMap<>();

    static {
        add(new Template("scale", 3.8F, 1.5F, 3.0F, 220, 4, 88,
                null, 0.0F, "cut", "gold", new String[] {"scale", "skin", "crude", "default"}, "like Tetra's turtle scute"));
        add(new Template("skin", 3.0F, 2.0F, 4.5F, 198, 4, 90,
                null, 0.0F, "cut", "gold", new String[] {"skin", "crude", "default"}, "like Tetra's leather"));
        add(new Template("fibre", 1.0F,
                0.8F, 3.0F, 200, 3, 90, null, 0.0F, "cut", "wood", new String[] {"crude", "default"}, "like Tetra's string"));
        // woven cloth (silk): Tetra's own fabric is wool (folder fabric/, category fabric)
        add(new Template("fabric", 1.0F, 1.0F, 5.0F, 200, 4, 90, null, 0.0F, "cut", "wood", new String[] {"crude", "default"}, "like Tetra's wool"));
        // Tetranomicon's horns, teeth and tusks are bone materials: Tetra's bone (stone level, mines)
        add(new Template("bone", 5.0F, 1.9F, 4.5F, 120, 5, 108, "stone", 4.5F, "hammer_dig", "wood", new String[] {"bone", "crude"}, "like Tetra's bone"));
        // rods (handles): between Tetra's stick and blaze rod
        add(new Template("rod", 3.5F, 0.5F, 3.0F, 111, 5, 100, null, 0.0F, "hammer_dig", "wood",
                new String[] {"crude", "default"}, "like Tetra's blaze rod"));
        // planks: Tetra's oak (its own woods are one material per plank, the tag minecraft:planks falls back to oak)
        add(new Template("wood", 3.0F, 1.7F, 6.0F, 59, 4, 90, "wood", 2.0F, "axe_dig", "wood", new String[] {"crude", "wooden"}, "like Tetra's oak"));
    }

    /**
     * Categories a listed item may also have without a template: a gem, stone or metal whose item is not named {@code x_gem}/{@code x_ingot}
     * (Undergarden's utherium crystal, a shard, LOTR's item.ruby). They are written like the catalog's metals and need a tuned row.
     */
    static final Set<String> PLAIN = Set.of("metal", "gem", "stone");

    /**
     * The folder a category's materials go in. Tetra's modules take materials by folder, and its fabric folder is offered by the wool belt
     * only (tetra:fabric/wool/), so cloth (silk) goes in a fabric subfolder of its own that {@link TetraFabricModules} adds to every part
     * taking string.
     */
    static String folder(String category) {
        return category.equals("fabric") ? TetraFabricModules.FOLDER : category;
    }

    private static void add(Template t) {
        TEMPLATES.put(t.category, t);
    }

    /** The hand-reviewed list (legacyconnector/tetra-extra-materials.tsv): item id, category, tier (method rank + source difficulty). */
    record Listed(ResourceLocation item, List<ResourceLocation> also, String category, int tier) {}

    static List<Listed> listed() {
        List<Listed> out = new ArrayList<>();
        try (var in = TetraExtraMaterials.class.getResourceAsStream("/legacyconnector/tetra-extra-materials.tsv")) {
            if (in == null) return out;
            for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] f = line.split("\t");
                // one or more item ids, ',' separated: the same material from several mods (or two versions of one mod); the first one in
                // the game names it and keys its row
                List<ResourceLocation> ids = new ArrayList<>();
                for (String s : f[0].split(",")) {
                    ResourceLocation r = ResourceLocation.tryParse(s.trim());
                    if (r != null) ids.add(r);
                }
                ResourceLocation id = ids.isEmpty() ? null : ids.get(0);
                if (id == null || f.length < 4 || !TEMPLATES.containsKey(f[1].trim()) && !PLAIN.contains(f[1].trim())) continue;
                int method = switch (f[2].trim()) {
                    case "machine" -> 1;
                    case "ritual" -> 2;
                    default -> 0; // drop, craft
                };
                out.add(new Listed(id, ids.subList(1, ids.size()), f[1].trim(), Math.max(0, Math.min(4, method + Integer.parseInt(f[3].trim())))));
            }
        } catch (java.io.IOException | RuntimeException e) {
            return out;
        }
        return out;
    }

    /** The listed hides, scales, fibres, bones and rods that are in the game, keyed by item name (one material per item). */
    static List<TetraMaterials.Entry> collect(Set<String> existingItems, Set<String> taken) {
        Map<String, Metal> found = new TreeMap<>();
        Map<String, String> categories = new TreeMap<>();
        for (Listed listed : listed()) {
            // the first of the row's items that is in the game (and not taken by another material) stands for the material
            List<ResourceLocation> present = new ArrayList<>();
            for (ResourceLocation r : java.util.stream.Stream.concat(java.util.stream.Stream.of(listed.item()), listed.also().stream()).toList()) {
                if (BuiltInRegistries.ITEM.containsKey(r) && !existingItems.contains(r.toString())) present.add(r);
            }
            if (present.isEmpty()) continue;
            Listed l = new Listed(present.get(0), present.subList(1, present.size()), listed.category(), listed.tier());
            Item item = BuiltInRegistries.ITEM.get(l.item());
            Template t = TEMPLATES.get(l.category());
            boolean plain = t == null;
            ItemStack stack;
            try {
                stack = new ItemStack(item);
            } catch (RuntimeException | LinkageError e) {
                continue;
            }
            String path = key(l.item().getPath().toLowerCase(Locale.ROOT), l.category());
            // a mod whose materials stay its own (MetalCatalog.OWN_MATERIALS) is always keyed by its namespace, never shared
            boolean own = MetalCatalog.OWN_MATERIALS.contains(l.item().getNamespace());
            String name = own || taken.contains(path) || found.containsKey(path) ? l.item().getNamespace() + "_" + path : path;
            if (taken.contains(name) || found.containsKey(name)) continue;
            Metal m = MetalCatalog.metal(found, name, l.category().equals("gem"));
            if (m == null) continue;
            m.items.add(item);
            for (ResourceLocation r : l.also()) m.items.add(BuiltInRegistries.ITEM.get(r));
            categories.put(name, l.category());
            int bonus = Math.max(l.tier(), rarityBonus(stack));
            // harvest level here only carries the tier (0 plain .. 4 end of a long chain) to material()
            String step = bonus == 0 ? "wood" : bonus == 1 ? "stone" : bonus == 2 ? "iron" : bonus == 3 ? "diamond" : "netherite";
            if (plain) {
                // written by TetraMaterials.material() like a catalog metal; the tuned row replaces these values
                m.kind = l.category().equals("gem") ? "gem" : "ingot";
                String level = bonus <= 1 ? "stone" : bonus == 2 ? "iron" : bonus == 3 ? "diamond" : "netherite";
                m.stats = new MetalCatalog.Stats(bonus <= 1 ? 131 : bonus == 2 ? 250 : bonus == 3 ? 1561 : 2031, 4.0F + bonus, bonus, 12, level,
                        "listed " + l.category() + (bonus > 0 ? ", tier " + bonus : ""));
                continue;
            }
            m.stats = new MetalCatalog.Stats(Math.round(t.durability * factor(bonus)), 0.0F, 0.0F, 15, step,
                    t.source + (bonus > 0 ? ", tier " + bonus : ""));
        }
        List<TetraMaterials.Entry> out = new ArrayList<>();
        for (Metal m : found.values()) out.add(new TetraMaterials.Entry(m, categories.get(m.name)));
        return out;
    }

    /**
     * The material key of a listed item: its path, for the categories added later with Tetra's own naming (oak, amethyst, cobblestone)
     * cleaned of the form words: legacy {@code item.}/{@code tile.} prefixes, {@code _planks}, {@code _crystal}, {@code _shard}, {@code _gem}.
     * The older categories keep the plain path (their keys name lang entries already written) unless it is a legacy {@code item.x} id.
     */
    static String key(String path, String category) {
        String k = path.replaceFirst("^(item|tile)\\.", "");
        if (category.equals("wood")) k = k.replaceAll("(_wood)?_?planks?$", "").replaceAll("^planks?_?", "");
        if (category.equals("gem")) k = k.replaceAll("_(crystal|shard|gem|chunk)$", "").replaceAll("^gem_", "");
        if (category.equals("metal")) k = k.replaceAll("_?ingot$", "").replaceAll("^ingot_?", "");
        if (!category.equals("wood") && !PLAIN.contains(category) && k.equals(path)) return path;
        k = k.replaceAll("[^a-z0-9_]", "_").replaceAll("_+", "_").replaceAll("^_|_$", "");
        return k.isEmpty() ? path.replaceAll("[^a-z0-9_]", "_") : k;
    }

    private static int rarityBonus(ItemStack stack) {
        Rarity r = stack.getRarity();
        return r == Rarity.EPIC ? 3 : r == Rarity.RARE ? 2 : r == Rarity.UNCOMMON ? 1 : 0;
    }

    /** Durability multiplier by tier: Tetra's phantom membrane and dragon sinew (1150) are about 5.75 times string. */
    private static float factor(int bonus) {
        return switch (bonus) {
            case 1 -> 1.75F;
            case 2 -> 3.0F;
            case 3 -> 5.5F;
            case 4 -> 7.5F;
            default -> 1.0F;
        };
    }

    static JsonObject material(TetraMaterials.Entry e) {
        Metal m = e.m();
        Template t = TEMPLATES.get(e.category());
        int bonus = m.stats.harvestLevel();
        JsonObject o = new JsonObject();
        o.addProperty("key", m.name);
        // Tetra keeps its own rods (stick, blaze rod, end rod) in the rod/ folder with category misc ("Rod (Misc)")
        o.addProperty("category", t.category.equals("rod") ? "misc" : t.category);
        o.addProperty("primary", t.primary + 0.5F * bonus);
        o.addProperty("secondary", t.secondary + 0.2F * bonus);
        o.addProperty("tertiary", t.tertiary + 0.5F * bonus);
        o.addProperty("durability", m.stats.uses());
        o.addProperty("integrityCost", bonus >= 4 ? 3 : bonus >= 2 ? 2 : 1);
        o.addProperty("integrityGain", t.integrityGain + bonus);
        o.addProperty("magicCapacity", t.magic - 2 * bonus);
        if (t.toolLevel == null) {
            o.addProperty("toolLevel", 0);
            o.addProperty("toolEfficiency", 0);
        } else {
            o.addProperty("toolLevel", "minecraft:" + (bonus >= 4 ? "diamond" : bonus >= 2 ? "iron" : t.toolLevel));
            o.addProperty("toolEfficiency", t.efficiency + bonus);
        }
        JsonObject tints = new JsonObject();
        String hex = String.format(Locale.ROOT, "%06x", (m.color == null ? 0x808080 : m.color) & 0xFFFFFF);
        tints.addProperty("glyph", hex);
        tints.addProperty("texture", hex);
        o.add("tints", tints);
        JsonArray textures = new JsonArray();
        for (String s : t.textures) textures.add(s);
        o.add("textures", textures);
        JsonObject material = new JsonObject();
        JsonArray items = new JsonArray();
        for (Item i : m.items) items.add(BuiltInRegistries.ITEM.getKey(i).toString());
        material.add("items", items);
        o.add("material", material);
        JsonObject required = new JsonObject();
        required.addProperty(t.requiredTool, "minecraft:" + (bonus >= 4 ? "diamond" : bonus >= 2 ? "iron" : t.requiredLevel));
        o.add("requiredTools", required);
        return o;
    }
}
