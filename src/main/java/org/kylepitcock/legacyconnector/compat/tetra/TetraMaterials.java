package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.neoforged.fml.ModList;
import org.kylepitcock.legacyconnector.compat.MetalCatalog;
import org.kylepitcock.legacyconnector.compat.MetalCatalog.Metal;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tetra (labelled compat, keyed by mod id {@code tetra}): Tetra builds modular tools from data-driven materials, and ships materials for the
 * vanilla metals and gems only. Every other mod's ingot and gem (legacy ore dictionary entries {@code ingotX}/{@code gemX} of every hosted
 * mod, modern items named {@code x_ingot}/{@code x_gem}, and every Tinkers' Construct 1.7.10 tool material) becomes a Tetra material the way a Tetra add-on data pack adds one: one
 * material per metal name, matching every mod's item of that name, stats taken from the metal's own tool tier (a legacy
 * {@code ToolMaterial} repaired with the ingot or named after it, else a modern tier of a {@code <metal>_pickaxe}/{@code _sword}), else
 * Tetra's copper or a mid gem. The tint is the item texture's average colour. Metals Tetra or its add-ons (Tetranomicon) already have are
 * left alone: by item, by key, and by an add-on's {@code <mod>_<name>} key whose mod's item is present.
 * Data: {@code data/tetra/materials/metal/<name>.json} or {@code gem/<name>.json} (the folders Tetra's modules take materials from); names: {@code tetra.material.<name>} in a generated lang file.
 */
public final class TetraMaterials implements GeneratedPack.Contributor {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TetraMaterials");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String MOD = "tetra";
    /** The tool tier names Tetra knows ({@code data/tetra/tiers/vanilla.json}), lowest first. */
    private static final List<String> LEVELS = List.of("wood", "gold", "stone", "iron", "diamond", "netherite");

    /** A generated material: the metal (or hide, scale, fibre) and the Tetra category folder it goes in. */
    record Entry(Metal m, String category) {}

    private static volatile List<Entry> metals;

    @Override
    public void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (!loaded()) return;
        List<Entry> all = metals(out);
        if (all.isEmpty()) return;
        if (type == PackType.SERVER_DATA) {
            // in Tetra's category folders: its modules take materials by folder ("tetra:metal/", "tetra:skin/"...), so a folder of our own was
            // offered by no tool or weapon part
            for (Entry e : all) {
                JsonObject o = TetraExtraMaterials.TEMPLATES.containsKey(e.category()) ? TetraExtraMaterials.material(e) : material(e);
                TetraStatsTable.apply(e, o); // the hand-tuned row, when there is one
                put(out, "data/tetra/materials/" + TetraExtraMaterials.folder(e.category()) + "/" + e.m().name + ".json", GSON.toJson(o));
                if (e.category().equals("gem")) {
                    // a socket of the gem too, as Tetra has for its own gems (socket_diamond, socket_emerald)
                    String hex = String.format(Locale.ROOT, "%06x", (e.m().color == null ? 0x808080 : e.m().color) & 0xFFFFFF);
                    boolean high = e.m().stats.harvestLevel() >= 3;
                    put(out, "data/tetra/materials/socket/" + e.m().name + ".json", GSON.toJson(TetraTuning.socket(o, e.m().name, hex, high)));
                }
            }
            if (all.stream().anyMatch(e -> e.category().equals("fabric"))) TetraFabricModules.patch(out);
            TetraStatsTable.report();
            LOG.info("Added {} Tetra materials for other mods' metals, gems, stones, hides, scales and fibres: {}", all.size(),
                    all.stream().map(e -> e.category() + "/" + e.m().name + " (" + e.m().stats.source() + ")").toList());
        } else {
            JsonObject lang = new JsonObject();
            Map<String, String> shown = new java.util.LinkedHashMap<>();
            for (Entry e : all) {
                Metal m = e.m();
                // names of a material whose item a progress mod still cloaks read as gibberish (TetraCloaks)
                if (!m.items.isEmpty()) TetraCloaks.record(m.name, m.items.iterator().next());
                // Tetra's own style: sentence case ("Dark oak", "Phantom membrane")
                String name = sentence(MetalCatalog.title(m.name));
                lang.addProperty("tetra.material." + m.name, name);
                lang.addProperty("tetra.material." + m.name + ".prefix", name);
                // named parts of the material (tetra-variant-names.tsv), as Tetra's "Blazing hilt" of the blaze rod; may rename the material
                TetraVariantNames.add(e, lang);
                shown.put(m.name, lang.get("tetra.material." + m.name).getAsString());
            }
            // two materials shown under one name (Middle-earth's and Pastel's topaz, three mods' "Obsidian rod"): every one but the first
            // (an unqualified key first) is qualified with its mod's name
            Map<String, List<Entry>> byName = new java.util.TreeMap<>();
            for (Entry e : all) byName.computeIfAbsent(shown.get(e.m().name).toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>()).add(e);
            for (List<Entry> same : byName.values()) {
                if (same.size() < 2) continue;
                same.sort(java.util.Comparator.comparing((Entry e) -> qualifiedKey(e.m())).thenComparing(e -> e.m().name));
                for (Entry e : same.subList(1, same.size())) {
                    String mod = modName(e.m());
                    if (mod == null) continue;
                    String n = shown.get(e.m().name);
                    n = mod + " " + Character.toLowerCase(n.charAt(0)) + n.substring(1);
                    shown.put(e.m().name, n);
                    lang.addProperty("tetra.material." + e.m().name, n);
                    lang.addProperty("tetra.material." + e.m().name + ".prefix", n);
                }
            }
            for (Entry e : all) {
                if (!e.category().equals("gem")) continue;
                String name = shown.get(e.m().name);
                lang.addProperty("tetra.material.socket_" + e.m().name, name);
                lang.addProperty("tetra.material.socket_" + e.m().name + ".prefix", name);
            }
            lang.addProperty("legacyconnector.tetra.energy", "Energy: %s / %s FE");
            lang.addProperty("tetra.stats.energized", "Energized");
            String[][] own = {
                    {"frostbite", "Frostbite", "Slows what it strikes"},
                    {"irradiated", "Irradiated", "Withers what it strikes"},
                    {"smiting", "Smiting", "Extra damage to the undead"},
                    {"vampiric", "Vampiric", "Heals the wielder a share of the damage dealt"},
                    {"jagged", "Jagged", "Hits harder but mines slower the more worn it is"},
                    {"stonebound", "Stonebound", "Mines faster but hits softer the more worn it is"},
                    {"regenerating", "Regenerating", "Repairs itself while held"},
                    {"prosperous", "Prosperous", "Fortune for the blocks it breaks"}};
            for (String[] t : own) {
                lang.addProperty("tetra.stats." + t[0], t[1]);
                lang.addProperty("tetra.stats." + t[0] + ".tooltip", t[2]);
            }
            lang.addProperty("tetra.stats.energized.tooltip", "Holds Forge Energy and spends it instead of durability while charged");
            put(out, "assets/legacyconnector_tetra/lang/en_us.json", GSON.toJson(lang));
        }
    }

    @Override
    public String toString() {
        return "tetra materials";
    }

    private static boolean loaded() {
        try {
            return ModList.get() != null && ModList.get().isLoaded(MOD);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ------------------------------------------------------------------ collection

    /** Computed once (registries and the ore dictionary are complete by the first pack); colours read from the first pack that has the textures. */
    private static synchronized List<Entry> metals(Map<String, Supplier<byte[]>> out) {
        if (metals == null) {
            try {
                metals = collect();
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Could not collect metals for Tetra materials", e);
                metals = List.of();
            }
        }
        for (Entry e : metals) {
            MetalCatalog.colorOf(e.m(), out);
        }
        return metals;
    }

    /** Stone-like names of non-metal tool materials (Tinkers' and its add-ons' rocks): Tetra's stone category. */
    private static final Pattern STONE = Pattern.compile(".*(stone|rock|rack|flint|obsidian|basalt|granite|diorite|andesite|marble|slate|"
            + "basanite|limestone).*");

    private static List<Entry> collect() {
        Existing existing = existing();
        List<Entry> out = new ArrayList<>();
        for (Metal m : MetalCatalog.collect(true).values()) {
            if (existing.keys.contains(m.name) || !tetraWorthy(m)) continue;
            String category = category(m);
            if (category == null) continue;
            // the hand-reviewed category of tetra-material-stats.tsv wins over the name guess (a gem named "...stone" is a gem)
            String tuned = TetraStatsTable.category(m.name);
            if (tuned != null && (tuned.equals("metal") || tuned.equals("gem") || tuned.equals("stone"))) category = tuned;
            m.items.removeIf(i -> existing.items.contains(BuiltInRegistries.ITEM.getKey(i).toString()));
            if (!m.items.isEmpty()) out.add(new Entry(m, category));
        }
        Set<String> taken = new HashSet<>(existing.keys);
        Set<String> used = new HashSet<>(existing.items);
        for (Entry e : out) {
            taken.add(e.m().name);
            for (Item i : e.m().items) used.add(BuiltInRegistries.ITEM.getKey(i).toString());
        }
        out.addAll(TetraExtraMaterials.collect(used, taken));
        return List.copyOf(out);
    }

    /**
     * Whether a metal gets a Tetra material: the tool-worthy ones (real stats, iron's durability or more), and every Tinkers' Construct tool
     * material of any mod whatever its durability (a material its own mod made for tools: Chromastone's 200 uses are part of its design).
     */
    private static boolean tetraWorthy(Metal m) {
        return MetalCatalog.toolWorthy(m) || m.stats != null && m.stats.source().startsWith("Tinkers material") || tuned(m);
    }

    /**
     * Whether the metal has a hand-tuned row of a tool category: a tool metal whose own tool material is named apart from its ingot
     * (Thaumcraft's VOID for ingotVoid) has no stats here, and the row was written for it.
     */
    private static boolean tuned(Metal m) {
        String c = TetraStatsTable.category(m.name);
        return c != null && !m.kind.equals("other") && (c.equals("metal") || c.equals("gem") || c.equals("stone"));
    }

    /** Tetra's folder for the material: stone for rocks (by name, whatever their item is), else metal or gem; null for other non-metals. */
    private static String category(Metal m) {
        if (STONE.matcher(m.name).matches()) return "stone";
        if (m.kind.equals("other")) return null;
        return m.gem ? "gem" : "metal";
    }

    private record Existing(Set<String> keys, Set<String> items) {}

    /** The material keys and items of the Tetra materials that exist (Tetra's own and its add-ons' data in mod jars). */
    private static Existing existing() {
        Set<String> keys = new HashSet<>(List.of("iron", "gold", "copper", "netherite", "diamond", "emerald", "amethyst", "lapis", "quartz"));
        Set<String> items = new HashSet<>();
        for (var info : ModList.get().getModFiles()) {
            try {
                Path dir = info.getFile().findResource("data", MOD, "materials");
                if (dir == null || !Files.isDirectory(dir)) continue;
                try (var walk = Files.walk(dir)) {
                    for (Path file : (Iterable<Path>) walk.filter(f -> f.toString().endsWith(".json"))::iterator) {
                        try {
                            JsonElement e = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
                            if (!e.isJsonObject()) continue;
                            JsonObject o = e.getAsJsonObject();
                            String key = o.has("key") ? o.get("key").getAsString() : null;
                            if (key != null) keys.add(key);
                            JsonObject mat = o.has("material") && o.get("material").isJsonObject() ? o.getAsJsonObject("material") : null;
                            if (mat != null && mat.has("items") && mat.get("items").isJsonArray()) {
                                for (JsonElement i : mat.getAsJsonArray("items")) {
                                    String item = i.getAsString();
                                    items.add(item);
                                    // add-ons name materials "<mod>_<name>" (Tetranomicon: twilightforest_ironwood): when that mod's item is
                                    // in the game, the plain name is taken too, so no second "ironwood" is generated beside it
                                    ResourceLocation id = ResourceLocation.tryParse(item);
                                    if (key != null && id != null && key.startsWith(id.getNamespace() + "_") && BuiltInRegistries.ITEM.containsKey(id)) {
                                        keys.add(key.substring(id.getNamespace().length() + 1));
                                    }
                                }
                            }
                        } catch (RuntimeException | java.io.IOException ignored) {
                            // a file that does not parse is no material
                        }
                    }
                }
            } catch (RuntimeException | java.io.IOException ignored) {
                // a mod file that cannot be listed has no materials for us
            }
        }
        return new Existing(keys, items);
    }

    // ------------------------------------------------------------------ output

    private static JsonObject material(Entry e) {
        Metal m = e.m();
        String category = e.category();
        boolean stone = category.equals("stone");
        MetalCatalog.Stats s = m.stats;
        int rank = LEVELS.indexOf(s.level());
        JsonObject o = new JsonObject();
        o.addProperty("key", m.name);
        o.addProperty("category", category);
        // Tetra's own: iron 5 (tier damage 2), diamond 6 (3); copper 4
        o.addProperty("primary", round(clamp(s.damage() + 3.0F, 1.0F, 15.0F)));
        // Tetra's stones: secondary 3 (stone) to 5.5 (obsidian), no tertiary
        o.addProperty("secondary", stone ? 3.0F + 0.6F * Math.max(0, rank - 2) : m.gem ? 2.9F : 3.8F);
        o.addProperty("tertiary", m.gem || stone ? 0.0F : 3.0F);
        o.addProperty("durability", Math.max(1, s.uses()));
        o.addProperty("integrityCost", rank <= 2 ? 1 : 2);
        o.addProperty("integrityGain", m.gem ? 2 : stone ? 4 : 5);
        // Tetra's own: enchantability x 6 (iron 14 -> 84, diamond 10 -> 60)
        o.addProperty("magicCapacity", Math.max(20, Math.min(150, s.enchantability() * 6)));
        o.addProperty("toolLevel", "minecraft:" + s.level());
        o.addProperty("toolEfficiency", round(clamp(s.speed(), 1.0F, 30.0F)));
        // on Tetra's scale for its level, with a trait from its stats (TetraTuning)
        TetraTuning.apply(m.name, s, category, m.traits, o);
        JsonObject tints = new JsonObject();
        String hex = String.format(Locale.ROOT, "%06x", m.color & 0xFFFFFF);
        tints.addProperty("glyph", hex);
        tints.addProperty("texture", hex);
        o.add("tints", tints);
        JsonObject material = new JsonObject();
        JsonArray items = new JsonArray();
        for (Item i : m.items) items.add(BuiltInRegistries.ITEM.getKey(i).toString());
        material.add("items", items);
        o.add("material", material);
        // the hammer a material needs, one step below its own tier as Tetra's are (iron: gold, diamond: stone, netherite: iron)
        JsonObject required = new JsonObject();
        required.addProperty("hammer_dig", "minecraft:" + (rank <= 2 ? "wood" : rank == 3 ? "gold" : rank == 4 ? "stone" : "iron"));
        o.add("requiredTools", required);
        return o;
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float round(float v) {
        return Math.round(v * 10.0F) / 10.0F;
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    /** "Crimson Stained Cloth" -> "Crimson stained cloth" (Tetra's names are sentence case). */
    static String sentence(String title) {
        return title.isEmpty() ? title : title.charAt(0) + title.substring(1).toLowerCase(java.util.Locale.ROOT);
    }

    /** Whether the material's key carries its mod's namespace (the second of two same-named items: {@code pastel_topaz}). */
    private static boolean qualifiedKey(Metal m) {
        for (net.minecraft.world.item.Item i : m.items) {
            if (m.name.startsWith(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getNamespace() + "_")) return true;
        }
        return false;
    }

    /** The display name of the mod of the material's first item (null when unknown). */
    private static String modName(Metal m) {
        if (m.items.isEmpty()) return null;
        String ns = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(m.items.iterator().next()).getNamespace();
        return net.neoforged.fml.ModList.get().getModContainerById(ns).map(c -> c.getModInfo().getDisplayName()).orElse(MetalCatalog.title(ns));
    }
}
