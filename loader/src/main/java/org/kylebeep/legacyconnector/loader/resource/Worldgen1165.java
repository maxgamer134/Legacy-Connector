package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 1.16 worldgen data of a jar (forward stage A1) in 1.21.1's form. 1.16 kept a feature's placement inside its configured feature, as a chain of
 * {@code decorated} features and decorators; 1.18 split it into a configured feature (what) and a placed feature (where), and biomes list placed
 * features. Each 1.16 configured feature {@code ns:x} becomes:
 * <ul>
 *   <li>the configured feature {@code ns:x}: the innermost feature, its configuration in 1.21's form for the vanilla feature types whose
 *       configuration changed (ore, random patches and flowers, the random selectors, trees, disks, lakes, ...; {@code UniformInt}s become int
 *       providers); a mod's feature type keeps its configuration, read by the mod's own codec;</li>
 *   <li>the placed feature {@code ns:x}: that feature with the 1.16 decorators as placement modifiers, outermost first, and the biome filter
 *       1.18 added to every biome feature.</li>
 * </ul>
 * Biome files then list placed features (1.16's ten decoration steps in 1.21's eleven), vanilla ids mapped to 1.21's placed features of the
 * same name (or the ones 1.18 split them into: {@code ore_coal} is {@code ore_coal_upper} and {@code ore_coal_lower}), and their carvers the
 * carvers 1.21 kept. Configured carvers get the fields 1.18 added, with 1.16's shape of cave and canyon.
 *
 * <p>Counted, not carried: a mod's decorator type (the feature places without it), vanilla features 1.21 has no counterpart for, the
 * {@code fossil} feature (its 1.21 configuration names structure templates 1.16 chose in code).
 */
final class Worldgen1165 {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Set<String> CONFIGURED = new HashSet<>();
    private static final Set<String> PLACED = new HashSet<>();
    private static final Set<String> CARVERS = new HashSet<>();

    static {
        try (InputStream in = Worldgen1165.class.getClassLoader().getResourceAsStream("legacyconnector/forward/1.16.5/vanilla-worldgen-1211.tsv")) {
            if (in != null) {
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] p = line.strip().split("\t");
                    if (p.length < 2) continue;
                    switch (p[0]) {
                        case "configured" -> CONFIGURED.add(p[1]);
                        case "placed" -> PLACED.add(p[1]);
                        case "carver" -> CARVERS.add(p[1]);
                        default -> { }
                    }
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Corrupt table vanilla-worldgen-1211.tsv", e);
        }
    }

    /** 1.16 vanilla ids 1.18 keeps under another name (tried after the same name). */
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("crimson_fungi", "crimson_fungus"), Map.entry("crimson_fungi_planted", "crimson_fungus_planted"),
            Map.entry("warped_fungi", "warped_fungus"), Map.entry("warped_fungi_planted", "warped_fungus_planted"),
            Map.entry("ore_debris_large", "ore_ancient_debris_large"), Map.entry("ore_debris_small", "ore_ancient_debris_small"),
            Map.entry("well", "desert_well"), Map.entry("spring_lava", "spring_lava_overworld"), Map.entry("spring_open", "spring_nether_open"),
            Map.entry("spring_closed", "spring_nether_closed"), Map.entry("swamp_tree", "swamp_oak"),
            Map.entry("flower_forest", "flower_flower_forest"));

    /** 1.16 vanilla configured carvers to 1.21's (the underwater ones were dropped by 1.18: the ordinary carvers reach water now). */
    private static final Map<String, String> CARVER_IDS = Map.of("cave", "cave", "canyon", "canyon", "nether_cave", "nether_cave");

    /** 1.16's {@code ocean_cave}: its ordinary cave at 0.0667, about half as often. 1.21 has none like it, so a jar whose biomes list it brings one. */
    private static final String OCEAN_CAVE = "legacyconnector:ocean_cave_1165";

    private Worldgen1165() {}

    /** Whether the jar's worldgen is in 1.16/1.17's form: configured features with decorators (or 1.17's growing plant, which 1.18 dropped), no placed features. */
    static boolean isOld(Map<String, byte[]> entries) {
        boolean decorated = false;
        for (var e : entries.entrySet()) {
            String k = e.getKey();
            if (k.contains("/worldgen/placed_feature/")) return false;
            if (decorated || !k.contains("/worldgen/configured_feature/") || !k.endsWith(".json")) continue;
            String text = new String(e.getValue(), StandardCharsets.UTF_8);
            if (text.contains("\"decorator\"") || text.contains("minecraft:decorated") || text.contains("minecraft:growing_plant")) decorated = true;
        }
        if (decorated || oldPacks(entries) && oldSelector(entries)) return true;
        for (var e : entries.entrySet()) {
            if (!e.getKey().contains("/worldgen/biome/")) continue;
            JsonObject o = parse(e.getValue());
            if (o != null && o.has("depth") && o.get("features") instanceof JsonArray) return true;
        }
        return false;
    }

    /** Whether a configured feature picks among others it names by id, as 1.16 and 1.17 wrote it: 1.18's name placed features, and such a pack has none. */
    private static boolean oldSelector(Map<String, byte[]> entries) {
        for (var e : entries.entrySet()) {
            if (idOf(e.getKey(), "worldgen/configured_feature") == null) continue;
            JsonObject o = parse(e.getValue());
            if (o == null || !(o.get("config") instanceof JsonObject)) continue;
            switch (withNamespace(str(o, "type"))) {
                case "minecraft:random_selector", "minecraft:simple_random_selector", "minecraft:random_boolean_selector" -> {
                    return true;
                }
                default -> { }
            }
        }
        return false;
    }

    static Map<String, byte[]> applyAll(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        if (!isOld(entries)) return oldPacks(entries) ? featurePoolElements(entries, stats) : entries;
        return featurePoolElements(features(entries, stats), stats);
    }

    /** Whether the jar's data pack says it is 1.16/1.17 data ({@code pack.mcmeta} pack format 7 or older). */
    static boolean oldPacks(Map<String, byte[]> entries) {
        JsonObject meta = parse(entries.get("pack.mcmeta"));
        if (meta == null || !(meta.get("pack") instanceof JsonObject pack) || !(pack.get("pack_format") instanceof JsonPrimitive f) || !f.isNumber()) return false;
        int format = f.getAsInt();
        return format >= 1 && format <= 7;
    }

    /**
     * 1.16/1.17 template pools: a feature pool element named a configured feature, 1.18's names a placed feature. One the jar converted to a placed
     * feature of the same id stays; any other (a mod's configured feature registered in code, a vanilla one) becomes an inline placed feature of
     * that configured feature without placement, which is what 1.16 placed there. Element weights out of 1.18's range 1..150 (which rejects the pool)
     * are made to fit: an element of weight 0, never picked in 1.16, is left out; one of a larger weight is written as several entries.
     */
    static Map<String, byte[]> featurePoolElements(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, byte[]> out = null;
        for (var e : entries.entrySet()) {
            if (idOf(e.getKey(), "worldgen/template_pool") == null) continue;
            JsonObject o = parse(e.getValue());
            if (o == null || !(o.get("elements") instanceof JsonArray elements)) continue;
            boolean changed = false;
            boolean inlined = false;
            JsonArray fitting = new JsonArray();
            for (java.util.Iterator<JsonElement> it = elements.iterator(); it.hasNext();) {
                JsonElement entry = it.next();
                fitting.add(entry);
                if (!(entry instanceof JsonObject eo)) continue;
                // 1.16 put an element in the pool's list weight times: weight 0 was never picked. 1.18 limits a weight to 1..150 and rejects the whole
                // pool (and so the world's registries) otherwise: such an element is left out, one above 150 written as several entries of
                // the same element, which fill the list the same
                if (eo.get("weight") instanceof JsonPrimitive w && w.isNumber()) {
                    int weight = w.getAsInt();
                    if (weight < 1) {
                        fitting.remove(fitting.size() - 1);
                        changed = true;
                        stats.add("worldgen_1165_pool_weight_zero_dropped");
                        continue;
                    }
                }
                if (eo.get("element") instanceof JsonObject el && featureElement(el, entries)) {
                    changed = true;
                    inlined = true;
                }
                if (eo.get("weight") instanceof JsonPrimitive w && w.isNumber() && w.getAsInt() > 150) {
                    int left = w.getAsInt();
                    eo.addProperty("weight", 150);
                    for (left -= 150; left > 0; left -= 150) {
                        JsonObject again = eo.deepCopy();
                        again.addProperty("weight", Math.min(left, 150));
                        fitting.add(again);
                    }
                    changed = true;
                    stats.add("worldgen_1165_pool_weight_split");
                }
            }
            if (!changed) continue;
            o.add("elements", fitting);
            if (out == null) out = new LinkedHashMap<>(entries);
            out.put(e.getKey(), json(o));
            if (inlined) stats.add("worldgen_1165_pool_feature_inline");
        }
        return out == null ? entries : out;
    }

    private static boolean featureElement(JsonObject el, Map<String, byte[]> entries) {
        boolean changed = false;
        String type = el.get("element_type") instanceof JsonPrimitive t ? t.getAsString() : "";
        if (type.equals("minecraft:list_pool_element") && el.get("elements") instanceof JsonArray list) {
            for (JsonElement inner : list) if (inner instanceof JsonObject io) changed |= featureElement(io, entries);
            return changed;
        }
        if (!(el.get("feature") instanceof JsonPrimitive ref) || !ref.isString()) return false;
        String id = ref.getAsString();
        if (!id.contains(":")) id = "minecraft:" + id;
        if (entries.containsKey(path(id, "placed_feature"))) return false;
        String configured = id;
        if (id.startsWith("minecraft:")) {
            configured = vanillaConfigured(id);
            if (configured == null) return false;   // no 1.21 configured feature of that id: left as it was (reported when the pool is read)
        }
        JsonObject placed = new JsonObject();
        placed.addProperty("feature", configured);
        placed.add("placement", new JsonArray());
        el.add("feature", placed);
        return true;
    }

    /** The configured features and biomes of an old jar (see {@link #applyAll}). */
    /**
     * One 1.16 configured feature (JSON text, as a 1.16 mod decodes it with the configured feature codec at run time) in 1.21.1's form: the innermost
     * feature, wrapped in the layer's {@code legacyconnector:decorated_1171} feature with the 1.16 decorators as placement modifiers when it had
     * any, or a bare id (no biome filter: the mod places it itself). Null when it is no 1.16 form (a 1.21.1 configured feature, a mod's own type) or cannot be
     * converted.
     */
    /**
     * A 1.16/1.17 configured decorator ({@code {"type": ..., "config": ...}}) that 1.16 code decodes itself (a decorator inside its own
     * decorator's configuration): its placement modifiers as a JSON array, or null when the input is not one.
     */
    static String configuredDecorator(String json) {
        JsonElement in;
        try {
            in = com.google.gson.JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return null;
        }
        if (!(in instanceof JsonObject o) || !o.has("type")) return null;
        return GSON.toJson(new Context(Map.of(), new DataConverter1201.Stats(), true).decorator(o));
    }

    static String configuredFeature(String json) {
        JsonElement in;
        try {
            in = com.google.gson.JsonParser.parseString(json);
        } catch (RuntimeException e) {
            return null;
        }
        if (!(in instanceof JsonObject o) || !isOldConfigured(o)) return null;
        Placed p = new Context(Map.of(), new DataConverter1201.Stats(), true).convert(o);
        if (p == null) return null;
        if (p.placement().isEmpty() && p.feature() instanceof JsonObject f) return GSON.toJson(f);
        JsonObject config = new JsonObject();
        config.add("feature", p.feature());
        config.add("placement", p.placement());
        JsonObject out = new JsonObject();
        out.addProperty("type", "legacyconnector:decorated_1171");
        out.add("config", config);
        return GSON.toJson(out);
    }

    /** Whether a configured feature is in 1.16's form: a decorated feature, or a vanilla type whose configuration 1.18 changed. */
    private static boolean isOldConfigured(JsonObject o) {
        String type = withNamespace(str(o, "type"));
        if (type.equals("minecraft:decorated") || type.equals("minecraft:decorated_flower")) return true;
        if (isOldVegetation(type, o.get("config"))) return true;
        return type.startsWith("minecraft:") && OLD_CONFIG_TYPES.contains(type.substring("minecraft:".length()));
    }

    /** A 1.17 vegetation patch names the tag of the blocks it replaces by the plain id, since 1.18.2 with a {@code #}. */
    private static boolean isOldVegetation(String type, JsonElement config) {
        return (type.equals("minecraft:vegetation_patch") || type.equals("minecraft:waterlogged_vegetation_patch")) && config instanceof JsonObject c
                && str(c, "replaceable") != null && !str(c, "replaceable").startsWith("#");
    }

    /** Vanilla feature types whose 1.16 configuration does not decode in 1.21.1 (the ones {@code feature} rewrites). */
    private static final Set<String> OLD_CONFIG_TYPES = Set.of("ore", "no_surface_ore", "emerald_ore", "replace_single_block", "random_patch",
            "flower", "no_bonemeal_flower", "random_selector", "simple_random_selector", "random_boolean_selector", "tree", "lake", "disk",
            "ice_patch", "huge_fungus", "nether_forest_vegetation", "twisting_vines", "simple_block", "fossil", "growing_plant");

    private static Map<String, byte[]> features(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, byte[]> out = new LinkedHashMap<>(entries);
        Context ctx = new Context(entries, stats);
        // configured features: each becomes configured + placed of the same id
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/configured_feature");
            if (id == null) continue;
            Placed p = ctx.placed(id);
            out.remove(e.getKey());
            if (p == null) {
                stats.add("worldgen_1165_feature_lost");
                continue;
            }
            if (p.feature() instanceof JsonObject inline) out.put(path(id, "configured_feature"), json(inline));
            JsonObject placed = new JsonObject();
            placed.add("feature", p.feature() instanceof JsonObject ? new JsonPrimitive(id) : p.feature());
            JsonArray mods = p.placement().deepCopy();
            if (p.feature() instanceof JsonObject inline && hasDeepslateTwinTarget(inline)) {
                extendOreHeightBelowZero(mods);
            }
            mods.add(type("minecraft:biome"));
            placed.add("placement", mods);
            out.put(path(id, "placed_feature"), json(placed));
            stats.add("worldgen_1165_feature_converted");
        }
        // configured carvers: the fields 1.18 added
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/configured_carver");
            if (id == null) continue;
            JsonObject o = parse(e.getValue());
            JsonObject c = o == null ? null : carver(o);
            if (c == null) continue;
            out.put(e.getKey(), json(c));
            stats.add("worldgen_1165_carver_converted");
        }
        // biomes: placed features, 1.21's steps, kept carvers
        for (var e : entries.entrySet()) {
            String id = idOf(e.getKey(), "worldgen/biome");
            if (id == null) continue;
            JsonObject o = parse(out.get(e.getKey()));
            if (o == null || !(o.get("features") instanceof JsonArray steps)) continue;
            o.add("features", ctx.biomeFeatures(steps));
            JsonArray named = ctx.named;
            if (o.get("carvers") instanceof JsonObject carvers) o.add("carvers", ctx.biomeCarvers(carvers, out));
            if (o.get("effects") instanceof JsonObject effects) effectSounds(effects);
            if (id.startsWith("minecraft:") && o.has("depth")) {
                out.remove(e.getKey());
                vanillaBiomeAdditions(id, steps, o, ctx, out, stats);
                continue;
            }
            out.put(e.getKey(), json(o));
            namedFeatures(id, named, out);
            stats.add("worldgen_1165_biome_converted");
        }
        return out;
    }

    /**
     * A jar's copy of a vanilla biome: until 1.18 a data pack could only add something to a biome by replacing it, so the copy is 1.16's or 1.17's biome
     * with the pack's own features, mobs and structures in it. The copy would undo everything 1.18 to 1.21 (and the game's other mods) put in that biome, so
     * it is reduced to what it adds, as biome modifiers: features that are the jar's or another mod's, and spawns of mobs that are not vanilla's. (Its
     * structure starts: {@link OldStarts1171}, {@link NoiseSettings1165}.) Anything it changes or leaves out of vanilla's is not carried. {@code converted}
     * is the biome with 1.21's steps, {@code steps} its 1.16 feature lists.
     */
    private static void vanillaBiomeAdditions(String id, JsonArray steps, JsonObject converted, Context ctx, Map<String, byte[]> out, DataConverter1201.Stats stats) {
        stats.add("worldgen_1165_vanilla_biome_reduced");
        String biome = VanillaBiomes.current(id);
        if (biome == null) return;
        JsonArray added = new JsonArray();
        for (JsonElement step : steps) {
            JsonArray own = new JsonArray();
            if (step instanceof JsonArray list) {
                for (JsonElement f : list) {
                    String fid = f.isJsonPrimitive() ? withNamespace(f.getAsString()) : null;
                    // vanilla's own biomes name their features by id; one the jar redefines under vanilla's id is in vanilla's biome already
                    if (fid == null || !fid.startsWith("minecraft:") || ctx.jarHas(fid) && vanillaPlaced(fid).isEmpty()) own.add(f);
                }
            }
            added.add(own);
        }
        JsonArray features = ctx.biomeFeatures(added);
        namedFeatures(biome, ctx.named, out);
        String name = biome.substring("minecraft:".length());
        for (int i = 0; i < features.size(); i++) {
            JsonArray list = features.get(i).getAsJsonArray();
            if (list.isEmpty()) continue;
            JsonArray ids = new JsonArray();
            for (JsonElement f : list) {
                if (f.isJsonPrimitive()) {
                    ids.add(f);
                    continue;
                }
                String placed = "legacyconnector:" + unique("biome/" + name, f);
                out.put(path(placed, "placed_feature"), json(f));
                ids.add(placed);
            }
            JsonObject modifier = type("forge:add_features");
            modifier.addProperty("biomes", biome);
            modifier.add("features", ids);
            modifier.addProperty("step", STEPS[i]);
            modifier(name, modifier, out);
        }
        if (!(converted.get("spawners") instanceof JsonObject spawners)) return;
        JsonArray mobs = new JsonArray();
        for (var category : spawners.entrySet()) {
            if (!(category.getValue() instanceof JsonArray list)) continue;
            for (JsonElement s : list) if (s instanceof JsonObject o && o.has("type") && !withNamespace(str(o, "type")).startsWith("minecraft:")) mobs.add(o);
        }
        if (mobs.isEmpty()) return;
        JsonObject modifier = type("forge:add_spawns");
        modifier.addProperty("biomes", biome);
        modifier.add("spawners", mobs);
        modifier(name, modifier, out);
    }

    /**
     * The features a biome names that no file of the jar makes: 1.16 read a biome file with the features mods had registered in code at hand, and another
     * mod's. Who has one is known when a world starts, and a biome that names one nobody has stops the world: a modifier of the layer's puts them in
     * ({@code NamedFeatures1165}).
     */
    private static void namedFeatures(String biome, JsonArray named, Map<String, byte[]> out) {
        if (named.isEmpty()) return;
        JsonObject modifier = type("legacyconnector:named_features_1165");
        modifier.addProperty("biome", biome);
        modifier.add("named", named);
        modifier(biome.substring(biome.indexOf(':') + 1), modifier, out);
    }

    /** 1.21's generation steps, in the order of a biome's feature lists. */
    private static final String[] STEPS = {"raw_generation", "lakes", "local_modifications", "underground_structures", "surface_structures", "strongholds",
            "underground_ores", "underground_decoration", "fluid_springs", "vegetal_decoration", "top_layer_modification"};

    private static void modifier(String biome, JsonObject modifier, Map<String, byte[]> out) {
        out.put("data/legacyconnector/forge/biome_modifier/" + unique("biome/" + biome, modifier) + ".json", json(modifier));
    }

    /** A name that two jars share only for the same content (the files go into one namespace). */
    private static String unique(String name, JsonElement content) {
        return name + "_" + java.util.UUID.nameUUIDFromBytes(json(content)).toString().substring(0, 13);
    }

    /**
     * The sounds of a 1.16 biome's effects: 1.16's sound codec made a sound event of the location it read ({@code new SoundEvent(location)}), so
     * {@code "music": {"sound": "mod:biome.x.music"}} named the sound's location (the {@code sounds.json} key), whatever name the mod registered the
     * event under; 1.21.1 reads a sound event registry id there, or an inline event. Each becomes the inline event of that location
     * ({@code {"sound_id": ...}}), which plays the same sound. Ambient, mood, additions and music.
     */
    static void effectSounds(JsonObject effects) {
        inlineSound(effects, "ambient_sound");
        for (String key : new String[] {"mood_sound", "additions_sound", "music"}) {
            if (effects.get(key) instanceof JsonObject sound) inlineSound(sound, "sound");
        }
    }

    private static void inlineSound(JsonObject o, String key) {
        if (!(o.get(key) instanceof com.google.gson.JsonPrimitive p) || !p.isString()) return;
        JsonObject event = new JsonObject();
        event.addProperty("sound_id", p.getAsString());
        o.add(key, event);
    }

    /** A converted feature: the configured feature (inline object, or a configured feature id) and its placement modifiers. */
    record Placed(JsonElement feature, JsonArray placement) {}

    private static final class Context {
        final Map<String, byte[]> entries;
        final DataConverter1201.Stats stats;
        final Map<String, Placed> done = new HashMap<>();
        final Set<String> busy = new HashSet<>();
        /** The ids {@link #biomeFeatures} met last that only the running game can find: step, place in the step, id. */
        JsonArray named = new JsonArray();
        /** Ids neither the jar's nor vanilla's stay as they are (a feature decoded at run time names features registered by then). */
        final boolean keepUnknownIds;

        Context(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
            this(entries, stats, false);
        }

        Context(Map<String, byte[]> entries, DataConverter1201.Stats stats, boolean keepUnknownIds) {
            this.entries = entries;
            this.stats = stats;
            this.keepUnknownIds = keepUnknownIds;
        }

        /** The jar's configured feature {@code id}, converted; null when it does not exist or cannot be. */
        Placed placed(String id) {
            if (done.containsKey(id)) return done.get(id);
            if (!busy.add(id)) return null;
            JsonObject o = parse(entries.get(path(id, "configured_feature")));
            Placed p = o == null ? null : convert(o);
            busy.remove(id);
            done.put(id, p);
            return p;
        }

        boolean jarHas(String id) {
            return entries.containsKey(path(id, "configured_feature"));
        }

        /** A 1.16 configured feature (object or id) converted: its innermost feature and the decorators around it. */
        Placed convert(JsonElement cf) {
            if (cf == null) return null;
            if (cf.isJsonPrimitive()) {
                String id = withNamespace(cf.getAsString());
                if (jarHas(id)) {
                    Placed p = placed(id);
                    if (p == null) return null;
                    // the jar's own feature: its configured feature by id when it wrote one
                    return p.feature() instanceof JsonObject ? new Placed(new JsonPrimitive(id), p.placement()) : p;
                }
                String vanilla = vanillaConfigured(id);
                if (vanilla == null && keepUnknownIds && !id.startsWith("minecraft:")) return new Placed(new JsonPrimitive(id), new JsonArray());
                if (vanilla == null) {
                    stats.add("worldgen_1165_vanilla_feature_unmapped");
                    return null;
                }
                return new Placed(new JsonPrimitive(vanilla), new JsonArray());
            }
            if (!(cf instanceof JsonObject o)) return null;
            // a placed feature already in 1.18+ form (an entry 1.16 code took from a 1.21.1 feature and wrote back): its feature and placement
            if (!o.has("type") && o.has("feature") && o.get("placement") instanceof JsonArray placement) {
                JsonElement inner = o.get("feature");
                if (!(inner instanceof JsonObject)) return new Placed(inner, placement.deepCopy());
                Placed p = convert(inner);
                if (p == null) return null;
                JsonArray mods = placement.deepCopy();
                mods.addAll(p.placement());
                return new Placed(p.feature(), mods);
            }
            String type = withNamespace(str(o, "type"));
            JsonObject config = o.get("config") instanceof JsonObject c ? c : new JsonObject();
            if (type.equals("minecraft:decorated") || type.equals("minecraft:decorated_flower")) {
                Placed inner = convert(config.get("feature"));
                if (inner == null) return null;
                JsonArray mods = decorator(config.get("decorator"));
                mods.addAll(inner.placement());
                return new Placed(inner.feature(), mods);
            }
            JsonObject feature = feature(type, config);
            if (feature == null) return null;
            return new Placed(feature, new JsonArray());
        }

        /** A configured feature where 1.21 wants a placed one (selector entries, patches): a placed feature id, or one written inline. */
        JsonElement placedRef(JsonElement cf) {
            if (cf != null && cf.isJsonPrimitive()) {
                String id = withNamespace(cf.getAsString());
                if (jarHas(id)) return placed(id) == null ? null : new JsonPrimitive(id);
                // one the mod registers in code: 1.16 read no world with an id nothing has
                if (!id.startsWith("minecraft:")) {
                    JsonObject inline = new JsonObject();
                    inline.addProperty("feature", id);
                    inline.add("placement", new JsonArray());
                    return inline;
                }
            }
            Placed p = convert(cf);
            if (p == null) return null;
            JsonObject inline = new JsonObject();
            inline.add("feature", p.feature());
            inline.add("placement", p.placement());
            return inline;
        }

        private JsonArray buildOreTargets(JsonElement rawTarget, JsonElement rawState) {
            JsonArray targets = new JsonArray();
            String twinBlockId = deepslateTwinFor(rawTarget, rawState);
            if (twinBlockId != null) {
                JsonObject stoneRule = new JsonObject();
                stoneRule.addProperty("predicate_type", "minecraft:tag_match");
                stoneRule.addProperty("tag", "minecraft:stone_ore_replaceables");
                JsonObject stoneTarget = new JsonObject();
                stoneTarget.add("target", stoneRule);
                stoneTarget.add("state", rawState);
                targets.add(stoneTarget);

                JsonObject deepRule = new JsonObject();
                deepRule.addProperty("predicate_type", "minecraft:tag_match");
                deepRule.addProperty("tag", "minecraft:deepslate_ore_replaceables");
                JsonObject deepState = new JsonObject();
                deepState.addProperty("Name", twinBlockId);
                JsonObject deepTarget = new JsonObject();
                deepTarget.add("target", deepRule);
                deepTarget.add("state", deepState);
                targets.add(deepTarget);
                return targets;
            }
            JsonObject single = new JsonObject();
            single.add("target", rawTarget);
            single.add("state", rawState);
            targets.add(single);
            return targets;
        }

        private String deepslateTwinFor(JsonElement rawTarget, JsonElement rawState) {
            if (!isOverworldStoneTarget(rawTarget)) return null;
            if (!(rawState instanceof JsonObject stateObj)) return null;
            String blockName = str(stateObj, "Name");
            if (blockName == null || !blockName.contains(":")) return null;
            String[] parts = blockName.split(":", 2);
            String ns = parts[0];
            String path = parts[1];
            if (ns.equals("minecraft") || ns.equals("neoforge")) return null;
            if (!isStoneOrePath(path)) return null;
            if (entries.containsKey("assets/" + ns + "/blockstates/" + path + "_deepslate.json")
                    || entries.containsKey("assets/" + ns + "/blockstates/deepslate_" + path + ".json")) {
                return null;
            }
            return ns + ":" + path + "_deepslate";
        }

        /** One innermost 1.16 feature in 1.21's form, or null (lost). */
        JsonObject feature(String type, JsonObject config) {
            JsonObject c = intProviders(config.deepCopy()).getAsJsonObject();
            String t = type;
            switch (type) {
                case "minecraft:ore", "minecraft:no_surface_ore" -> {
                    if (c.has("target") || c.has("state") || !c.has("targets")) {
                        c.add("targets", buildOreTargets(c.remove("target"), c.remove("state")));
                    }
                    if (!c.has("discard_chance_on_air_exposure")) {
                        c.addProperty("discard_chance_on_air_exposure", type.equals("minecraft:no_surface_ore") ? 1.0 : 0.0);
                    }
                    t = "minecraft:ore";
                }
                // 1.16's ReplaceBlockFeature (registered as emerald_ore): the state where the block is exactly the target state; 1.17 renamed it
                case "minecraft:emerald_ore", "minecraft:replace_single_block" -> {
                    if (c.has("target") && c.has("state")) {
                        JsonObject rule = new JsonObject();
                        rule.addProperty("predicate_type", "minecraft:blockstate_match");
                        rule.add("block_state", c.remove("target"));
                        JsonObject entry = new JsonObject();
                        entry.add("target", rule);
                        entry.add("state", c.remove("state"));
                        JsonArray targets = new JsonArray();
                        targets.add(entry);
                        c.add("targets", targets);
                    }
                    t = "minecraft:replace_single_block";
                }
                case "minecraft:random_patch", "minecraft:flower", "minecraft:no_bonemeal_flower" -> c = randomPatch(c);
                case "minecraft:random_selector" -> {
                    JsonArray list = new JsonArray();
                    if (c.get("features") instanceof JsonArray fs) {
                        for (JsonElement f : fs) {
                            if (!(f instanceof JsonObject entry)) continue;
                            JsonElement ref = placedRef(entry.get("feature"));
                            if (ref == null) continue;
                            JsonObject w = new JsonObject();
                            w.add("feature", ref);
                            w.add("chance", entry.get("chance"));
                            list.add(w);
                        }
                    }
                    JsonElement def = placedRef(c.get("default"));
                    if (def == null) return null;
                    c = new JsonObject();
                    c.add("features", list);
                    c.add("default", def);
                }
                case "minecraft:simple_random_selector" -> {
                    JsonArray list = new JsonArray();
                    if (c.get("features") instanceof JsonArray fs) for (JsonElement f : fs) {
                        JsonElement ref = placedRef(f);
                        if (ref != null) list.add(ref);
                    }
                    if (list.isEmpty()) return null;
                    c = new JsonObject();
                    c.add("features", list);
                }
                case "minecraft:random_boolean_selector" -> {
                    JsonElement a = placedRef(c.get("feature_true"));
                    JsonElement b = placedRef(c.get("feature_false"));
                    if (a == null || b == null) return null;
                    c = new JsonObject();
                    c.add("feature_true", a);
                    c.add("feature_false", b);
                }
                case "minecraft:tree" -> c = tree(c);
                case "minecraft:lake" -> {
                    JsonObject l = new JsonObject();
                    l.add("fluid", simpleProvider(c.get("state")));
                    l.add("barrier", simpleProvider(block("minecraft:stone")));
                    c = l;
                }
                case "minecraft:disk", "minecraft:ice_patch" -> {
                    c = disk(c);
                    // up to 1.18.2 the features asked for water, and for a snow block, themselves; the game's disk of today asks for nothing
                    t = type.equals("minecraft:disk") ? Worldgen1182.DISK : Worldgen1182.ICE_PATCH;
                }
                case "minecraft:growing_plant" -> t = "legacyconnector:growing_plant_1171"; // 1.17's, gone since 1.18
                case "minecraft:vegetation_patch", "minecraft:waterlogged_vegetation_patch" -> {
                    if (isOldVegetation(type, c)) {
                        JsonElement plants = placedRef(c.get("vegetation_feature"));
                        if (plants == null) return null;
                        c.addProperty("replaceable", "#" + str(c, "replaceable"));
                        c.add("vegetation_feature", plants);
                    }
                }
                case "minecraft:huge_fungus" -> {
                    if (!c.has("replaceable_blocks")) c.add("replaceable_blocks", type("minecraft:replaceable"));
                }
                case "minecraft:nether_forest_vegetation" -> {
                    c.addProperty("spread_width", 8);
                    c.addProperty("spread_height", 4);
                }
                case "minecraft:twisting_vines" -> {
                    c.addProperty("spread_width", 8);
                    c.addProperty("spread_height", 4);
                    c.addProperty("max_height", 8);
                }
                case "minecraft:simple_block" -> {
                    JsonObject s = new JsonObject();
                    s.add("to_place", c.get("to_place") instanceof JsonObject tp && tp.has("Name") ? simpleProvider(tp) : c.get("to_place"));
                    c = s;
                }
                case "minecraft:fossil" -> {
                    // 1.16's fossil had no configuration (the templates were built in); 1.21's vanilla fossil_upper names the same templates
                    c = fossilUpper();
                }
                default -> {
                    // unchanged since 1.16, or a mod's feature type (its own codec reads the configuration); a vanilla patch configuration
                    // under another feature type is a patch all the same
                    if (type.startsWith("minecraft:") && c.has("state_provider") && c.has("block_placer")) c = randomPatch(c);
                    // a mod's feature type on the game's 1.16 tree or disk configuration (its codec is the game's 1.21 one): that configuration's conversion
                    else if (!type.startsWith("minecraft:") && c.has("trunk_provider") && c.has("trunk_placer") && c.has("foliage_placer") && c.has("minimum_size")) c = tree(c);
                    else if (!type.startsWith("minecraft:") && c.has("state") && c.has("targets") && c.has("half_height") && !c.has("state_provider")) c = disk(c);
                }
            }
            c = stateProviders(c).getAsJsonObject();
            JsonObject f = new JsonObject();
            f.addProperty("type", t);
            f.add("config", c);
            return f;
        }

        /** 1.16 {@code RandomPatchConfiguration}: block placement and spread; 1.21's patch places a simple block feature, filtered. */
        JsonObject randomPatch(JsonObject c) {
            if (c.has("feature")) return c;   // already 1.17+ form
            JsonObject toPlace = new JsonObject();
            toPlace.add("to_place", c.get("state_provider"));
            JsonObject simple = new JsonObject();
            simple.addProperty("type", "minecraft:simple_block");
            simple.add("config", toPlace);
            JsonArray all = new JsonArray();
            JsonObject air = new JsonObject();
            air.addProperty("type", "minecraft:matching_blocks");
            air.add("blocks", new JsonPrimitive("minecraft:air"));
            if (c.has("can_replace") && c.get("can_replace").getAsBoolean()) air = type("minecraft:replaceable");
            all.add(air);
            JsonArray whitelist = blockIds(c.get("whitelist"));
            if (!whitelist.isEmpty()) {
                JsonObject below = new JsonObject();
                below.addProperty("type", "minecraft:matching_blocks");
                below.add("blocks", whitelist);
                JsonArray offset = new JsonArray();
                offset.add(0);
                offset.add(-1);
                offset.add(0);
                below.add("offset", offset);
                all.add(below);
            }
            JsonArray blacklist = blockIds(c.get("blacklist"));
            if (!blacklist.isEmpty()) {
                JsonObject in = new JsonObject();
                in.addProperty("type", "minecraft:matching_blocks");
                in.add("blocks", blacklist);
                JsonArray offset = new JsonArray();
                offset.add(0);
                offset.add(-1);
                offset.add(0);
                in.add("offset", offset);
                JsonObject not = new JsonObject();
                not.addProperty("type", "minecraft:not");
                not.add("predicate", in);
                all.add(not);
            }
            JsonObject predicate = new JsonObject();
            predicate.addProperty("type", "minecraft:all_of");
            predicate.add("predicates", all);
            JsonObject filter = new JsonObject();
            filter.addProperty("type", "minecraft:block_predicate_filter");
            filter.add("predicate", predicate);
            JsonArray placement = new JsonArray();
            placement.add(filter);
            JsonObject placed = new JsonObject();
            placed.add("feature", simple);
            placed.add("placement", placement);
            JsonObject p = new JsonObject();
            p.addProperty("tries", intOf(c, "tries", 128));
            p.addProperty("xz_spread", Math.max(intOf(c, "xspread", 7), intOf(c, "zspread", 7)));
            p.addProperty("y_spread", intOf(c, "yspread", 3));
            p.add("feature", placed);
            return p;
        }

        /** 1.16 {@code DiskConfiguration} (state, target states): 1.18's state provider and block predicate. */
        JsonObject disk(JsonObject c) {
            JsonObject d = new JsonObject();
                    JsonObject provider = new JsonObject();
                    provider.addProperty("type", "minecraft:rule_based_state_provider");
                    provider.add("fallback", simpleProvider(c.get("state")));
                    provider.add("rules", new JsonArray());
                    d.add("state_provider", provider);
                    JsonArray blocks = new JsonArray();
                    if (c.get("targets") instanceof JsonArray targets) for (JsonElement s : targets) {
                        if (s instanceof JsonObject so && so.has("Name")) blocks.add(so.get("Name"));
                    }
                    JsonObject target = new JsonObject();
                    target.addProperty("type", "minecraft:matching_blocks");
                    target.add("blocks", blocks);
                    d.add("target", target);
                    d.add("radius", c.has("radius") ? c.get("radius") : new JsonPrimitive(2));
                    d.add("half_height", c.has("half_height") ? c.get("half_height") : new JsonPrimitive(1));
            return d;
        }

        /** 1.16 {@code TreeConfiguration}: leaves are foliage, the ground block is explicit, and where the tree may stand is a decorator of the layer ({@link #ground}). */
        JsonObject tree(JsonObject c) {
            if (c.has("leaves_provider") && !c.has("foliage_provider")) c.add("foliage_provider", c.remove("leaves_provider"));
            JsonObject ground = ground(c);
            if (!c.has("dirt_provider")) c.add("dirt_provider", simpleProvider(block("minecraft:dirt")));
            if (!c.has("force_dirt")) c.addProperty("force_dirt", false);
            if (!c.has("ignore_vines")) c.addProperty("ignore_vines", false);
            if (c.get("decorators") instanceof JsonArray decorators) {
                for (JsonElement d : decorators) {
                    if (d instanceof JsonObject dec && "minecraft:leave_vine".equals(withNamespace(str(dec, "type"))) && !dec.has("probability")) {
                        dec.addProperty("probability", 0.25);
                    }
                }
                if (ground != null) decorators.add(ground);
            }
            return c;
        }

        /**
         * What the tree feature asked of the ground up to 1.17 and leaves to the placement since 1.18: a height map (1.16's codec demands one) and the water
         * depth (0 when left out), or 1.17's sapling. The runtime's {@code TreeGround1165} asks it, so the tree keeps it wherever a mod places it. A tree
         * without either is of a newer version (null).
         */
        JsonObject ground(JsonObject c) {
            JsonElement heightmap = c.remove("heightmap"), depth = c.remove("max_water_depth"), sapling = c.remove("sapling_provider");
            if (heightmap == null && sapling == null) return null;
            JsonObject ground = type("legacyconnector:tree_ground_1165");
            if (sapling != null) {
                ground.add("sapling_provider", sapling);
                return ground;
            }
            ground.add("heightmap", heightmap);
            ground.add("max_water_depth", depth == null ? new JsonPrimitive(0) : depth);
            return ground;
        }

        /** Whether the data pack is 1.17's (pack format 7): lava lakes, dark oaks and end gateways left more to other decorators then. */
        private boolean of1171() {
            return parse(entries.get("pack.mcmeta")) instanceof JsonObject meta && meta.get("pack") instanceof JsonObject pack && intOf(pack, "pack_format", 0) == 7;
        }

        /** The 1.16 decorator (and the ones it chains) as 1.21 placement modifiers, outermost first. */
        JsonArray decorator(JsonElement d) {
            JsonArray mods = new JsonArray();
            if (!(d instanceof JsonObject o)) return mods;
            String type = withNamespace(str(o, "type"));
            JsonObject c = o.get("config") instanceof JsonObject cc ? (JsonObject) intProviders(cc.deepCopy()) : new JsonObject();
            switch (type) {
                case "minecraft:decorated" -> {
                    mods.addAll(decorator(c.get("outer")));
                    mods.addAll(decorator(c.get("inner")));
                }
                case "minecraft:square" -> mods.add(type("minecraft:in_square"));
                case "minecraft:count" -> mods.add(with("minecraft:count", "count", count(c.get("count"))));
                case "minecraft:count_multilayer" -> mods.add(with("minecraft:count_on_every_layer", "count", count(c.get("count"))));
                case "minecraft:count_extra" -> {
                    JsonObject m = type("legacyconnector:count_extra_1165");
                    m.addProperty("count", intOf(c, "count", 0));
                    m.addProperty("extra_chance", (float) doubleOf(c, "extra_chance", 0));
                    m.addProperty("extra_count", intOf(c, "extra_count", 0));
                    mods.add(m);
                }
                case "minecraft:chance" -> mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(Math.max(1, intOf(c, "chance", 1)))));
                // 1.16's takes no configuration, 1.17's names its heightmap
                case "minecraft:heightmap" -> mods.add(heightmap(c.has("heightmap") ? str(c, "heightmap") : "MOTION_BLOCKING"));
                case "minecraft:heightmap_world_surface" -> mods.add(heightmap("WORLD_SURFACE_WG"));
                case "minecraft:top_solid_heightmap" -> mods.add(heightmap("OCEAN_FLOOR_WG"));
                // y between the bottom and twice the surface, and up to 32 above: the layer's placement modifiers of 1.17's two decorators
                case "minecraft:heightmap_spread_double" -> mods.add(with("legacyconnector:heightmap_spread_double_1171", "heightmap",
                        c.has("heightmap") ? c.get("heightmap") : new JsonPrimitive("MOTION_BLOCKING")));
                case "minecraft:spread_32_above" -> mods.add(type("legacyconnector:spread_32_above_1171"));
                case "minecraft:range", "minecraft:range_biased", "minecraft:range_very_biased" -> {
                    if (c.get("height") instanceof JsonObject height) {   // 1.17: a height provider, 1.21.1's own
                        mods.add(with("minecraft:height_range", "height", height));
                        break;
                    }
                    int bottom = intOf(c, "bottom_offset", 0);
                    int top = intOf(c, "top_offset", 0);
                    int max = intOf(c, "maximum", 64);
                    // y = nextInt(maximum - top_offset) + bottom_offset: the bottom offset moves the top up too
                    int highest = bottom + max - top - 1;
                    if (type.equals("minecraft:range")) {
                        mods.add(uniform(bottom, Math.max(bottom, highest)));
                        break;
                    }
                    // y = nextInt(nextInt(maximum - top_offset) + bottom_offset), very biased once more: from 0 up, the bottom offset is the inner bound
                    int inner = Math.max(1, bottom);
                    JsonObject biased = uniform(0, Math.max(inner, highest));
                    biased.getAsJsonObject("height").addProperty("type", type.equals("minecraft:range_biased") ? "minecraft:biased_to_bottom" : "minecraft:very_biased_to_bottom");
                    biased.getAsJsonObject("height").addProperty("inner", inner);
                    mods.add(biased);
                }
                case "minecraft:depth_average" -> {
                    // y = nextInt(spread) + nextInt(spread) - spread + baseline
                    int base = intOf(c, "baseline", 16);
                    int spread = intOf(c, "spread", 16);
                    JsonObject triangle = uniform(base - spread, base + Math.max(spread, 2 - spread) - 2);
                    triangle.getAsJsonObject("height").addProperty("type", "minecraft:trapezoid");
                    mods.add(triangle);
                }
                case "minecraft:count_noise" -> {
                    JsonObject m = type("minecraft:noise_threshold_count");
                    m.add("noise_level", c.get("noise_level"));
                    m.add("below_noise", c.get("below_noise"));
                    m.add("above_noise", c.get("above_noise"));
                    mods.add(m);
                }
                case "minecraft:count_noise_biased" -> {
                    JsonObject m = type("minecraft:noise_based_count");
                    m.add("noise_to_count_ratio", c.get("noise_to_count_ratio"));
                    m.add("noise_factor", c.get("noise_factor"));
                    m.add("noise_offset", c.has("noise_offset") ? c.get("noise_offset") : new JsonPrimitive(0.0));
                    mods.add(m);
                }
                case "minecraft:carving_mask" -> {
                    mods.add(with("minecraft:carving_mask", "step", c.has("step") ? c.get("step") : new JsonPrimitive("air")));
                    float p = (float) doubleOf(c, "probability", 1);
                    if (p < 1) mods.add(with("legacyconnector:probability_1171", "probability", new JsonPrimitive(p)));
                }
                case "minecraft:lava_lake" -> {
                    if (of1171()) {   // the rule alone, its configuration not read: the rest are decorators of their own
                        JsonObject rule = with("legacyconnector:below_sea_level_or_1165", "chance", new JsonPrimitive(10));
                        rule.addProperty("y", 63);
                        mods.add(rule);
                        break;
                    }
                    // one chunk in chance / 10, y = nextInt(nextInt(height - 8) + 8), at or above the sea level only one in chance / 8
                    int chance = intOf(c, "chance", 80);
                    mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(Math.max(1, chance / 10))));
                    mods.add(type("minecraft:in_square"));
                    JsonObject range = fullHeight(0, 0);
                    range.getAsJsonObject("height").addProperty("type", "minecraft:biased_to_bottom");
                    range.getAsJsonObject("height").addProperty("inner", 8);
                    mods.add(range);
                    mods.add(with("legacyconnector:below_sea_level_or_1165", "chance", new JsonPrimitive(Math.max(1, chance / 8))));
                }
                case "minecraft:water_lake" -> {
                    mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(Math.max(1, intOf(c, "chance", 4)))));
                    mods.add(type("minecraft:in_square"));
                    mods.add(fullHeight(0, 0));
                }
                case "minecraft:fire", "minecraft:glowstone" -> {
                    // nextInt(nextInt(count) + 1) positions (fire asks anew every turn), y 4 to 123
                    JsonObject m = with("legacyconnector:nested_count_1165", "count", c.has("count") ? c.get("count") : new JsonPrimitive(10));
                    if (type.equals("minecraft:fire")) m.addProperty("fire", true);
                    mods.add(m);
                    mods.add(type("minecraft:in_square"));
                    mods.add(uniform(4, 123));
                }
                // only a height, around the dimension's sea level: count and square are decorators of their own
                case "minecraft:magma" -> mods.add(type("legacyconnector:around_sea_level_1165"));
                case "minecraft:dark_oak_tree" -> {
                    // one spot in each of the chunk's sixteen squares of 4x4; 1.17 left the ground to another decorator
                    mods.add(type("legacyconnector:dark_oak_spots_1152"));
                    if (!of1171()) mods.add(heightmap("MOTION_BLOCKING"));
                }
                // 4 + nextInt(8) along both axes, at the height so far
                case "minecraft:iceberg" -> mods.add(spread(4, 11, 0, 0));
                case "minecraft:end_gateway" -> {
                    // one chunk in 700, anywhere in it (1.17 left both and the ground to other decorators), 3 + nextInt(7) above the ground
                    if (!of1171()) {
                        mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(700)));
                        mods.add(type("minecraft:in_square"));
                        mods.add(heightmap("MOTION_BLOCKING"));
                    }
                    mods.add(spread(0, 0, 3, 9));
                }
                case "minecraft:end_island" -> {
                    // one chunk in 14, one island and in one of four cases a second, y 55 to 70
                    mods.add(with("minecraft:rarity_filter", "chance", new JsonPrimitive(14)));
                    JsonArray islands = new JsonArray();
                    islands.add(weighted(1, 3));
                    islands.add(weighted(2, 1));
                    JsonObject list = new JsonObject();
                    list.addProperty("type", "minecraft:weighted_list");
                    list.add("distribution", islands);
                    mods.add(with("minecraft:count", "count", list));
                    mods.add(type("minecraft:in_square"));
                    mods.add(uniform(55, 70));
                }
                case "minecraft:emerald_ore" -> {
                    // 3 + nextInt(6) positions, y 4 to 31
                    mods.add(with("minecraft:count", "count", between(3, 8)));
                    mods.add(type("minecraft:in_square"));
                    mods.add(uniform(4, 31));
                }
                case "minecraft:water_depth_threshold" -> mods.add(with("minecraft:surface_water_depth_filter", "max_water_depth",
                        c.has("max_water_depth") ? c.get("max_water_depth") : new JsonPrimitive(0)));
                case "minecraft:cave_surface" -> {
                    // 1.17: to the floor or the ceiling of the cave, as FeatureDecorator1171 writes it
                    boolean floor = !"ceiling".equals(str(c, "surface"));
                    JsonObject scan = type("minecraft:environment_scan");
                    scan.addProperty("direction_of_search", floor ? "down" : "up");
                    scan.add("target_condition", type("minecraft:solid"));
                    scan.add("allowed_search_condition", with("minecraft:matching_blocks", "blocks", new JsonPrimitive("minecraft:air")));
                    scan.addProperty("max_steps", Math.clamp(intOf(c, "floor_to_ceiling_search_range", 12), 1, 32));
                    mods.add(scan);
                    mods.add(spread(0, 0, floor ? 1 : -1, floor ? 1 : -1));
                }
                case "minecraft:nope" -> {
                }
                default -> {
                    if (type.startsWith("minecraft:")) {
                        stats.add("worldgen_1165_decorator_lost");
                    } else {
                        // a mod's own decorator: the layer's modifier runs it with its configuration, read by the decorator's codec
                        JsonObject m = type("legacyconnector:mod_decorator_1171");
                        m.addProperty("decorator", type);
                        m.add("config", o.get("config") instanceof JsonObject raw ? raw.deepCopy() : new JsonObject());
                        mods.add(m);
                        stats.add("worldgen_1165_mod_decorator");
                    }
                }
            }
            return mods;
        }

        /** Vanilla 1.21.1's {@code fossil_upper} configuration: the spine and skull templates, rotted, with coal on the overlay. */
        static JsonObject fossilUpper() {
            JsonObject c = new JsonObject();
            JsonArray fossils = new JsonArray();
            JsonArray overlays = new JsonArray();
            for (String kind : new String[] {"spine", "skull"}) {
                for (int i = 1; i <= 4; i++) {
                    fossils.add("minecraft:fossil/" + kind + "_" + i);
                    overlays.add("minecraft:fossil/" + kind + "_" + i + "_coal");
                }
            }
            c.add("fossil_structures", fossils);
            c.add("overlay_structures", overlays);
            c.addProperty("fossil_processors", "minecraft:fossil_rot");
            c.addProperty("overlay_processors", "minecraft:fossil_coal");
            c.addProperty("max_empty_corners_allowed", 4);
            return c;
        }

        JsonArray biomeFeatures(JsonArray steps) {
            JsonArray out = new JsonArray();
            named = new JsonArray();
            int[] waiting = new int[11];
            for (int i = 0; i < 11; i++) out.add(new JsonArray());
            for (int i = 0; i < steps.size(); i++) {
                if (!(steps.get(i) instanceof JsonArray step)) continue;
                // 1.16's ten steps; 1.18 put fluid springs (index 8) before vegetation
                int to = i < 8 ? i : Math.min(10, i + 1);
                JsonArray target = out.get(to).getAsJsonArray();
                for (JsonElement f : step) {
                    if (f.isJsonPrimitive()) {
                        String id = withNamespace(f.getAsString());
                        if (jarHas(id)) {
                            if (placed(id) != null) add(target, new JsonPrimitive(id));
                            continue;
                        }
                        JsonObject written = vanillaInline(id);
                        if (written != null) {
                            add(target, written);
                            continue;
                        }
                        List<String> vanilla = vanillaPlaced(id);
                        if (vanilla.isEmpty() && !id.startsWith("minecraft:")) {
                            JsonObject one = new JsonObject();
                            one.addProperty("step", to);
                            one.addProperty("at", target.size() + waiting[to]++);
                            one.addProperty("feature", id);
                            named.add(one);
                            continue;
                        }
                        if (vanilla.isEmpty()) stats.add("worldgen_1165_vanilla_feature_unmapped");
                        for (String v : vanilla) add(target, new JsonPrimitive(v));
                    } else {
                        Placed p = convert(f);
                        if (p == null) continue;
                        JsonObject inline = new JsonObject();
                        inline.add("feature", p.feature());
                        JsonArray mods = p.placement().deepCopy();
                        mods.add(type("minecraft:biome"));
                        inline.add("placement", mods);
                        target.add(inline);
                    }
                }
            }
            return out;
        }

        JsonObject biomeCarvers(JsonObject carvers, Map<String, byte[]> out) {
            JsonObject steps = new JsonObject();
            for (var step : carvers.entrySet()) {
                JsonArray list = new JsonArray();
                if (step.getValue() instanceof JsonArray l) {
                    for (JsonElement c : l) {
                        if (c.isJsonPrimitive()) {
                            String id = withNamespace(c.getAsString());
                            if (id.startsWith("minecraft:") && !entries.containsKey(path(id, "configured_carver"))) {
                                if (id.equals("minecraft:ocean_cave")) {
                                    JsonObject config = new JsonObject(), cave = new JsonObject();
                                    config.addProperty("probability", 0.06666667F);
                                    cave.addProperty("type", "minecraft:cave");
                                    cave.add("config", config);
                                    out.put(path(OCEAN_CAVE, "configured_carver"), json(carver(cave)));
                                    add(list, new JsonPrimitive(OCEAN_CAVE));
                                    continue;
                                }
                                String v = CARVER_IDS.get(id.substring(10));
                                if (v == null || !CARVERS.contains(v)) {
                                    stats.add("worldgen_1165_vanilla_carver_dropped");
                                    continue;
                                }
                                add(list, new JsonPrimitive("minecraft:" + v));
                            } else {
                                add(list, new JsonPrimitive(id));
                            }
                        } else if (c instanceof JsonObject o) {
                            JsonObject converted = carver(o);
                            list.add(converted != null ? converted : o);
                        }
                    }
                }
                steps.add(step.getKey(), list);
            }
            return steps;
        }
    }

    /** A 1.16 configured carver with the fields 1.18 added (1.16's caves and canyons: their heights and shapes), or null to leave it. */
    static JsonObject carver(JsonObject o) {
        String type = withNamespace(str(o, "type"));
        JsonObject c = o.get("config") instanceof JsonObject cc ? cc : new JsonObject();
        if (c.has("y") || c.has("lava_level")) return null;   // already 1.18+
        double p = doubleOf(c, "probability", 0.1);
        JsonObject n = new JsonObject();
        n.addProperty("probability", p);
        String t;
        switch (type) {
            case "minecraft:cave", "minecraft:underwater_cave" -> {
                t = "minecraft:cave";
                // 1.16: y = nextInt(nextInt(120) + 8)
                JsonObject y = new JsonObject();
                y.addProperty("type", "minecraft:biased_to_bottom");
                y.add("min_inclusive", absolute(0));
                y.add("max_inclusive", absolute(127));
                y.addProperty("inner", 8);
                n.add("y", y);
                n.addProperty("yScale", 1.0);
                n.add("lava_level", aboveBottom(10));
                n.addProperty("replaceable", "#minecraft:overworld_carver_replaceables");
                n.addProperty("horizontal_radius_multiplier", 1.0);
                n.addProperty("vertical_radius_multiplier", 1.0);
                n.addProperty("floor_level", -0.7);
            }
            case "minecraft:nether_cave" -> {
                t = "minecraft:nether_cave";
                JsonObject y = new JsonObject();
                y.addProperty("type", "minecraft:uniform");
                y.add("min_inclusive", absolute(0));
                y.add("max_inclusive", absolute(127));
                n.add("y", y);
                n.addProperty("yScale", 0.5);
                n.add("lava_level", aboveBottom(10));
                n.addProperty("replaceable", "#minecraft:nether_carver_replaceables");
                n.addProperty("horizontal_radius_multiplier", 1.0);
                n.addProperty("vertical_radius_multiplier", 1.0);
                n.addProperty("floor_level", -0.7);
            }
            case "minecraft:canyon", "minecraft:underwater_canyon" -> {
                t = "minecraft:canyon";
                // 1.16: y = nextInt(nextInt(40) + 8) + 20
                JsonObject y = new JsonObject();
                y.addProperty("type", "minecraft:biased_to_bottom");
                y.add("min_inclusive", absolute(20));
                y.add("max_inclusive", absolute(67));
                y.addProperty("inner", 8);
                n.add("y", y);
                n.addProperty("yScale", 3.0);
                n.add("lava_level", aboveBottom(10));
                n.addProperty("replaceable", "#minecraft:overworld_carver_replaceables");
                n.add("vertical_rotation", uniformFloat(-0.125, 0.125));
                JsonObject shape = new JsonObject();
                shape.add("distance_factor", uniformFloat(0.75, 1.0));
                JsonObject thickness = new JsonObject();
                thickness.addProperty("type", "minecraft:trapezoid");
                thickness.addProperty("min", 0.0);
                thickness.addProperty("max", 6.0);
                thickness.addProperty("plateau", 2.0);
                shape.add("thickness", thickness);
                shape.addProperty("width_smoothness", 3);
                shape.add("horizontal_radius_factor", uniformFloat(0.75, 1.0));
                shape.addProperty("vertical_radius_default_factor", 1.0);
                shape.addProperty("vertical_radius_center_factor", 0.0);
                n.add("shape", shape);
            }
            default -> {
                return null;   // a mod's carver type: its own codec reads the configuration
            }
        }
        if (type.equals(t)) {
            // the mark by which the runtime (Carvers1165.in1165) knows 1.16's own dry carver; the underwater ones have none. The game reads these states in debug mode only
            JsonObject debug = new JsonObject(), state = new JsonObject();
            state.addProperty("Name", "minecraft:structure_void");
            debug.addProperty("debug_mode", false);
            debug.add("barrier_state", state);
            n.add("debug_settings", debug);
        }
        JsonObject out = new JsonObject();
        out.addProperty("type", t);
        out.add("config", n);
        return out;
    }

    // ---- helpers ---------------------------------------------------------------------------------------------------------------------

    /** 1.16 vanilla configured feature id to 1.21's configured feature, or null. */
    static String vanillaConfigured(String id) {
        if (!id.startsWith("minecraft:")) return null;
        String n = id.substring(10);
        if (CONFIGURED.contains(n)) return id;
        String r = RENAMED.get(n);
        return r != null && CONFIGURED.contains(r) ? "minecraft:" + r : null;
    }

    /**
     * Features a 1.16 or 1.17 biome lists whose placed feature 1.18 gave another name (the runtime's {@code VanillaFeatures1171.PLACED}, which is by field
     * name: these are the ids {@code Features} registers them under).
     */
    private static final Map<String, String> PLACED_AS = Map.ofEntries(
            Map.entry("birch_other", "trees_birch_and_oak"), Map.entry("brown_mushroom_giant", "brown_mushroom_old_growth"),
            Map.entry("red_mushroom_giant", "red_mushroom_old_growth"),
            Map.entry("dark_forest_vegetation_brown", "dark_forest_vegetation"),
            Map.entry("dark_forest_vegetation_red", "dark_forest_vegetation"), Map.entry("end_gateway", "end_gateway_return"),
            Map.entry("flower_plain_decorated", "flower_plains"), Map.entry("forest_flower_trees", "trees_flower_forest"),
            Map.entry("forest_flower_vegetation", "flower_forest_flowers"),
            Map.entry("forest_flower_vegetation_common", "forest_flowers"), Map.entry("lake_lava", "lake_lava_underground"),
            Map.entry("mushroom_field_vegetation", "mushroom_island_vegetation"), Map.entry("oak_badlands", "trees_badlands"),
            Map.entry("patch_berry_sparse", "patch_berry_common"), Map.entry("patch_berry_decorated", "patch_berry_rare"),
            Map.entry("patch_waterlilly", "patch_waterlily"), Map.entry("plain_vegetation", "trees_plains"),
            Map.entry("spruce_snowy", "trees_snowy"), Map.entry("swamp_tree", "trees_swamp"),
            Map.entry("taiga_vegetation", "trees_taiga"), Map.entry("trees_giant", "trees_old_growth_pine_taiga"),
            Map.entry("trees_giant_spruce", "trees_old_growth_spruce_taiga"), Map.entry("trees_jungle_edge", "trees_sparse_jungle"),
            Map.entry("trees_mountain", "trees_windswept_hills"), Map.entry("trees_mountain_edge", "trees_windswept_forest"),
            Map.entry("trees_shattered_savanna", "trees_windswept_savanna"), Map.entry("rooted_azalea_trees", "rooted_azalea_tree"),
            Map.entry("rare_dripstone_cluster", "dripstone_cluster"), Map.entry("small_dripstone", "pointed_dripstone"),
            Map.entry("rare_small_dripstone", "pointed_dripstone"),
            // 1.17's trial stones, two veins of 64 up to y 79: 1.18's lower half alone
            Map.entry("prototype_ore_granite", "ore_granite_lower"), Map.entry("prototype_ore_diorite", "ore_diorite_lower"),
            Map.entry("prototype_ore_andesite", "ore_andesite_lower"));

    /**
     * 1.16's overworld ores by the id a biome lists: block, vein size, veins a chunk, lowest and highest y. The same numbers, and for the same reason, as
     * {@code VanillaFeatures1171.ORES}, which answers a biome made in code: 1.18's split features place other amounts at other heights. A {@code min} of null
     * is the world's bottom; the blocks are those of 1.21.1's configured feature of that name.
     */
    private record Ore(String block, String deepslate, int size, int count, Integer min, int max) {
        JsonObject placed() {
            StringBuilder targets = new StringBuilder();
            if (deepslate == null) targets.append(target("base_stone_overworld", block));
            else targets.append(target("stone_ore_replaceables", block)).append(',').append(target("deepslate_ore_replaceables", deepslate));
            String height = block.equals("lapis_ore") ? "trapezoid" : "uniform"; // 1.16's depth_average 16 +- 16
            return com.google.gson.JsonParser.parseString("{\"feature\":{\"type\":\"minecraft:ore\",\"config\":{\"size\":" + size
                    + ",\"discard_chance_on_air_exposure\":0.0,\"targets\":[" + targets + "]}},\"placement\":[{\"type\":\"minecraft:count\",\"count\":" + count
                    + "},{\"type\":\"minecraft:in_square\"},{\"type\":\"minecraft:height_range\",\"height\":{\"type\":\"minecraft:" + height + "\",\"min_inclusive\":"
                    + (min == null ? "{\"above_bottom\":0}" : "{\"absolute\":" + min + "}") + ",\"max_inclusive\":{\"absolute\":" + max
                    + "}}},{\"type\":\"minecraft:biome\"}]}").getAsJsonObject();
        }

        private static String target(String tag, String block) {
            String properties = block.endsWith("redstone_ore") ? ",\"Properties\":{\"lit\":\"false\"}" : block.equals("infested_deepslate") ? ",\"Properties\":{\"axis\":\"y\"}" : "";
            return "{\"target\":{\"predicate_type\":\"minecraft:tag_match\",\"tag\":\"minecraft:" + tag + "\"},\"state\":{\"Name\":\"minecraft:" + block + "\"" + properties + "}}";
        }
    }

    private static final Map<String, Ore> ORES = Map.ofEntries(
            Map.entry("ore_granite", new Ore("granite", null, 33, 10, 0, 79)),
            Map.entry("ore_diorite", new Ore("diorite", null, 33, 10, 0, 79)),
            Map.entry("ore_andesite", new Ore("andesite", null, 33, 10, 0, 79)),
            Map.entry("ore_coal", new Ore("coal_ore", "deepslate_coal_ore", 17, 20, 0, 127)),
            Map.entry("ore_iron", new Ore("iron_ore", "deepslate_iron_ore", 9, 20, null, 63)),
            Map.entry("ore_gold", new Ore("gold_ore", "deepslate_gold_ore", 9, 2, null, 31)),
            Map.entry("ore_gold_extra", new Ore("gold_ore", "deepslate_gold_ore", 9, 20, 32, 79)),
            Map.entry("ore_redstone", new Ore("redstone_ore", "deepslate_redstone_ore", 8, 8, null, 15)),
            Map.entry("ore_diamond", new Ore("diamond_ore", "deepslate_diamond_ore", 8, 1, null, 15)),
            Map.entry("ore_lapis", new Ore("lapis_ore", "deepslate_lapis_ore", 7, 1, null, 30)),
            Map.entry("ore_infested", new Ore("infested_stone", "infested_deepslate", 9, 7, null, 63)));

    /**
     * A vanilla feature of 1.16 or 1.17 that 1.21.1 has no placed feature for, written out as the runtime makes it for code ({@code VanillaFeatures1171}):
     * the water lakes (one chunk in four, without a rim), the mountains' double lava springs, and 1.17's two blobs of deepslate. Null for any other.
     */
    static JsonObject vanillaInline(String id) {
        Ore ore = id.startsWith("minecraft:ore_") ? ORES.get(id.substring(10)) : null;
        if (ore != null) return ore.placed();
        String placed = switch (id) {
            case "minecraft:lake_water" -> """
                    {"feature":{"type":"minecraft:lake","config":{
                      "fluid":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:water","Properties":{"level":"0"}}},
                      "barrier":{"type":"minecraft:simple_state_provider","state":{"Name":"minecraft:air"}}}},
                     "placement":[{"type":"minecraft:rarity_filter","chance":4},{"type":"minecraft:in_square"},
                      {"type":"minecraft:height_range","height":{"type":"minecraft:uniform","min_inclusive":{"absolute":0},"max_inclusive":{"absolute":255}}},
                      {"type":"minecraft:biome"}]}""";
            case "minecraft:spring_lava_double" -> """
                    {"feature":"minecraft:spring_lava_overworld",
                     "placement":[{"type":"minecraft:count","count":40},{"type":"minecraft:in_square"},
                      {"type":"minecraft:height_range","height":{"type":"minecraft:very_biased_to_bottom","inner":8,"min_inclusive":{"above_bottom":0},
                       "max_inclusive":{"below_top":8}}},
                      {"type":"minecraft:biome"}]}""";
            case "minecraft:ore_deepslate" -> """
                    {"feature":{"type":"minecraft:ore","config":{"size":64,"discard_chance_on_air_exposure":0.0,"targets":[
                      {"target":{"predicate_type":"minecraft:tag_match","tag":"minecraft:base_stone_overworld"},
                       "state":{"Name":"minecraft:deepslate","Properties":{"axis":"y"}}}]}},
                     "placement":[{"type":"minecraft:count","count":2},{"type":"minecraft:in_square"},
                      {"type":"minecraft:height_range","height":{"type":"minecraft:uniform","min_inclusive":{"absolute":0},"max_inclusive":{"absolute":16}}},
                      {"type":"minecraft:biome"}]}""";
            default -> null;
        };
        return placed == null ? null : com.google.gson.JsonParser.parseString(placed).getAsJsonObject();
    }

    /** 1.16 vanilla configured feature id in a biome to 1.21's placed features: the same name, the one 1.18 gave it, or the parts it split it into. */
    static List<String> vanillaPlaced(String id) {
        List<String> out = new ArrayList<>();
        if (!id.startsWith("minecraft:")) return out;
        String n = id.substring(10);
        // 1.17's trial features of the deeper world are what 1.18 places under the plain name
        if (!PLACED.contains(n) && !PLACED_AS.containsKey(n) && n.startsWith("prototype_")) n = n.substring("prototype_".length());
        String as = PLACED.contains(n) ? null : PLACED_AS.get(n);
        if (as != null && PLACED.contains(as)) n = as;
        if (!PLACED.contains(n) && RENAMED.containsKey(n)) n = RENAMED.get(n);
        if (PLACED.contains(n)) {
            out.add("minecraft:" + n);
            return out;
        }
        for (String suffix : new String[] {"_upper", "_middle", "_lower", "_small", "_large", "_buried", "_normal", "_overworld", "_checked"}) {
            if (PLACED.contains(n + suffix)) out.add("minecraft:" + n + suffix);
        }
        return out;
    }

    /** {@code UniformInt} ({@code {"base", "spread"}}) of 1.16 anywhere in the tree as 1.21's uniform int provider. */
    static JsonElement intProviders(JsonElement e) {
        if (e instanceof JsonObject o) {
            if (o.size() == 2 && o.has("base") && o.has("spread") && o.get("base").isJsonPrimitive() && o.get("spread").isJsonPrimitive()) {
                int base = o.get("base").getAsInt();
                int spread = o.get("spread").getAsInt();
                if (spread == 0) return new JsonPrimitive(base);
                JsonObject u = new JsonObject();
                u.addProperty("type", "minecraft:uniform");
                u.addProperty("min_inclusive", base);
                u.addProperty("max_inclusive", base + spread);
                return u;
            }
            for (var entry : new ArrayList<>(o.entrySet())) o.add(entry.getKey(), intProviders(entry.getValue()));
            return o;
        }
        if (e instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, intProviders(a.get(i)));
        }
        return e;
    }

    /** 1.16's flower providers 1.18 removed, as weighted lists of the same flowers. */
    static JsonElement stateProviders(JsonElement e) {
        if (e instanceof JsonObject o) {
            String type = o.has("type") && o.get("type").isJsonPrimitive() ? withNamespace(o.get("type").getAsString()) : "";
            if (type.equals("minecraft:plain_flower_provider") || type.equals("minecraft:forest_flower_provider")) {
                String[] flowers = type.equals("minecraft:plain_flower_provider")
                        ? new String[] {"dandelion", "dandelion", "poppy", "oxeye_daisy", "cornflower", "azure_bluet", "orange_tulip", "red_tulip",
                                "pink_tulip", "white_tulip"}
                        : new String[] {"dandelion", "poppy", "allium", "azure_bluet", "red_tulip", "orange_tulip", "white_tulip", "pink_tulip",
                                "oxeye_daisy", "cornflower", "lily_of_the_valley"};
                Map<String, Integer> counts = new LinkedHashMap<>();
                for (String f : flowers) counts.merge(f, 1, Integer::sum);
                JsonArray entries = new JsonArray();
                for (var f : counts.entrySet()) {
                    JsonObject w = new JsonObject();
                    w.add("data", block("minecraft:" + f.getKey()));
                    w.addProperty("weight", f.getValue());
                    entries.add(w);
                }
                JsonObject p = new JsonObject();
                p.addProperty("type", "minecraft:weighted_state_provider");
                p.add("entries", entries);
                return p;
            }
            for (var entry : new ArrayList<>(o.entrySet())) o.add(entry.getKey(), stateProviders(entry.getValue()));
            return o;
        }
        if (e instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) a.set(i, stateProviders(a.get(i)));
        }
        return e;
    }

    /** A 1.16 count (its {@code UniformInt} could start below 0, read as none); 1.21's counts must be 0 to 256. */
    private static JsonElement count(JsonElement count) {
        if (count instanceof JsonPrimitive p && p.isNumber()) return new JsonPrimitive(Math.max(0, Math.min(256, p.getAsInt())));
        if (count instanceof JsonObject o && o.get("min_inclusive") instanceof JsonPrimitive min && min.getAsInt() < 0) {
            JsonObject clamped = new JsonObject();
            clamped.addProperty("type", "minecraft:clamped");
            clamped.add("source", o);
            clamped.addProperty("min_inclusive", 0);
            clamped.addProperty("max_inclusive", 256);
            return clamped;
        }
        return count;
    }

    private static JsonArray blockIds(JsonElement states) {
        JsonArray out = new JsonArray();
        if (states instanceof JsonArray a) for (JsonElement s : a) {
            if (s instanceof JsonObject o && o.has("Name") && !out.contains(o.get("Name"))) out.add(o.get("Name"));
        }
        return out;
    }

    private static JsonObject simpleProvider(JsonElement state) {
        JsonObject p = new JsonObject();
        p.addProperty("type", "minecraft:simple_state_provider");
        p.add("state", state instanceof JsonObject ? state : block("minecraft:stone"));
        return p;
    }

    private static JsonObject block(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("Name", id);
        return o;
    }

    private static JsonObject type(String type) {
        JsonObject o = new JsonObject();
        o.addProperty("type", type);
        return o;
    }

    private static JsonObject with(String type, String key, JsonElement value) {
        JsonObject o = type(type);
        o.add(key, value == null ? new JsonPrimitive(1) : value);
        return o;
    }

    private static JsonObject heightmap(String heightmap) {
        JsonObject o = type("minecraft:heightmap");
        o.addProperty("heightmap", heightmap);
        return o;
    }

    private static JsonElement between(int least, int most) {
        if (least == most) return new JsonPrimitive(least);
        JsonObject o = type("minecraft:uniform");
        o.addProperty("min_inclusive", least);
        o.addProperty("max_inclusive", most);
        return o;
    }

    /** A position moved by {@code xzMin} to {@code xzMax} along both axes and {@code yMin} to {@code yMax} up. */
    private static JsonObject spread(int xzMin, int xzMax, int yMin, int yMax) {
        JsonObject o = with("minecraft:random_offset", "xz_spread", between(xzMin, xzMax));
        o.add("y_spread", between(yMin, yMax));
        return o;
    }

    private static JsonObject fullHeight(int bottom, int top) {
        JsonObject h = new JsonObject();
        h.addProperty("type", "minecraft:uniform");
        h.add("min_inclusive", aboveBottom(bottom));
        JsonObject below = new JsonObject();
        below.addProperty("below_top", top);
        h.add("max_inclusive", below);
        return with("minecraft:height_range", "height", h);
    }

    /** Any height from {@code lowest} to {@code highest}. */
    private static JsonObject uniform(int lowest, int highest) {
        JsonObject h = new JsonObject();
        h.addProperty("type", "minecraft:uniform");
        h.add("min_inclusive", absolute(lowest));
        h.add("max_inclusive", absolute(highest));
        return with("minecraft:height_range", "height", h);
    }

    private static JsonObject absolute(int y) {
        JsonObject o = new JsonObject();
        o.addProperty("absolute", y);
        return o;
    }

    private static JsonObject aboveBottom(int y) {
        JsonObject o = new JsonObject();
        o.addProperty("above_bottom", y);
        return o;
    }

    private static JsonObject uniformFloat(double min, double max) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:uniform");
        o.addProperty("min_inclusive", min);
        o.addProperty("max_exclusive", max);
        return o;
    }

    private static JsonObject weighted(int data, int weight) {
        JsonObject o = new JsonObject();
        o.addProperty("data", data);
        o.addProperty("weight", Math.max(1, weight));
        return o;
    }

    private static void add(JsonArray list, JsonElement e) {
        if (!list.contains(e)) list.add(e);
    }

    private static final Set<String> NON_STONE_ORE_TOKENS = Set.of(
            "deepslate", "nether", "end", "endstone", "blackstone", "basalt", "sand", "sandstone", "gravel", "dirt",
            "obsidian", "tuff", "soul", "crimson", "warped", "magma", "ice", "snow", "clay", "terracotta", "mud",
            "netherrack", "hell",
            "block", "brick", "bricks", "slab", "stair", "stairs", "wall", "fence", "door", "trapdoor", "button",
            "pressure", "plate", "berry", "berries", "bush", "shrub", "sapling", "leaves", "log", "wood", "planks",
            "fluid", "liquid", "molten", "tank", "machine", "generator", "miner", "crusher", "washer", "processor",
            "furnace", "smelter", "chest", "crate", "barrel", "frame", "casing", "coil", "cable", "pipe", "wire",
            "lamp", "lantern", "torch", "sign", "banner", "carpet", "bed", "head", "skull", "flower", "crop",
            "plant", "vine", "moss", "mushroom", "ingot", "nugget", "dust", "raw", "chunk", "crushed", "shard",
            "crystal", "gem", "cluster", "bud", "budding", "storage", "compact", "compressed", "pillar", "tile",
            "tiles", "chiseled", "polished", "cut", "smooth", "infested");

    private static boolean isStoneOrePath(String path) {
        if (path == null || path.isEmpty()) return false;
        String[] tokens = path.toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+");
        boolean hasOre = false;
        for (String t : tokens) {
            if (t.isEmpty()) continue;
            if (t.equals("ore") || t.equals("ores")) hasOre = true;
            if (NON_STONE_ORE_TOKENS.contains(t)) return false;
        }
        return hasOre;
    }

    private static boolean isOverworldStoneTarget(JsonElement rawTarget) {
        if (!(rawTarget instanceof JsonObject o)) return false;
        String pred = withNamespace(str(o, "predicate_type"));
        if (pred.equals("minecraft:tag_match")) {
            String tag = withNamespace(str(o, "tag"));
            return tag.equals("minecraft:base_stone_overworld")
                    || tag.equals("minecraft:stone_ore_replaceables")
                    || tag.equals("minecraft:natural_stone");
        }
        if (pred.equals("minecraft:block_match")) {
            return withNamespace(str(o, "block")).equals("minecraft:stone");
        }
        return false;
    }

    private static boolean hasDeepslateTwinTarget(JsonObject configured) {
        if (!"minecraft:ore".equals(withNamespace(str(configured, "type")))) return false;
        if (!(configured.get("config") instanceof JsonObject cfg)) return false;
        if (!(cfg.get("targets") instanceof JsonArray targets)) return false;
        for (JsonElement el : targets) {
            if (!(el instanceof JsonObject entry)) continue;
            if (!(entry.get("target") instanceof JsonObject rule)) continue;
            if ("minecraft:deepslate_ore_replaceables".equals(withNamespace(str(rule, "tag")))) return true;
        }
        return false;
    }

    private static void extendOreHeightBelowZero(JsonArray mods) {
        double scale = 1.0;
        boolean extended = false;
        for (JsonElement el : mods) {
            if (!(el instanceof JsonObject mod)) continue;
            if (!"minecraft:height_range".equals(withNamespace(str(mod, "type")))) continue;
            if (!(mod.get("height") instanceof JsonObject h)) continue;
            if (!(h.get("min_inclusive") instanceof JsonObject minObj) || !minObj.has("absolute")) continue;
            if (!(h.get("max_inclusive") instanceof JsonObject maxObj) || !maxObj.has("absolute")) continue;
            int min = minObj.get("absolute").getAsInt();
            int max = maxObj.get("absolute").getAsInt();
            if (min < 0 || min > 32 || max <= min || max > 128) continue;
            JsonObject bottom = new JsonObject();
            bottom.addProperty("above_bottom", 0);
            h.add("min_inclusive", bottom);
            scale = Math.max(1.0, Math.min(4.0, (max - (-64)) / (double) Math.max(1, max - min)));
            extended = true;
        }
        if (!extended || scale <= 1.01) return;
        for (JsonElement el : mods) {
            if (!(el instanceof JsonObject mod)) continue;
            if (!"minecraft:count".equals(withNamespace(str(mod, "type")))) continue;
            JsonElement count = mod.get("count");
            if (count instanceof JsonPrimitive p && p.isNumber()) {
                int scaled = Math.max(1, (int) Math.round(p.getAsInt() * scale));
                mod.addProperty("count", scaled);
            }
        }
    }

    static String withNamespace(String id) {
        if (id == null) return "";
        return id.contains(":") ? id : "minecraft:" + id;
    }

    private static String str(JsonObject o, String key) {
        return o.get(key) instanceof JsonPrimitive p && p.isString() ? p.getAsString() : null;
    }

    private static int intOf(JsonObject o, String key, int def) {
        JsonElement e = o.get(key);
        if (e instanceof JsonPrimitive p && p.isNumber()) return p.getAsInt();
        if (e instanceof JsonObject u && u.has("min_inclusive") && u.get("min_inclusive").isJsonPrimitive()) return u.get("min_inclusive").getAsInt();
        return def;
    }

    private static double doubleOf(JsonObject o, String key, double def) {
        return o.get(key) instanceof JsonPrimitive p && p.isNumber() ? p.getAsDouble() : def;
    }

    private static String idOf(String path, String dir) {
        if (!path.startsWith("data/") || !path.endsWith(".json")) return null;
        String[] parts = path.split("/", 3);
        if (parts.length < 3) return null;
        String rest = parts[2];
        if (!rest.startsWith(dir + "/")) return null;
        return parts[1] + ":" + rest.substring(dir.length() + 1, rest.length() - 5);
    }

    private static String path(String id, String dir) {
        String[] p = id.split(":", 2);
        return "data/" + p[0] + "/worldgen/" + dir + "/" + p[1] + ".json";
    }

    private static JsonObject parse(byte[] data) {
        if (data == null) return null;
        try {
            String text = new String(data, StandardCharsets.UTF_8);
            if (text.startsWith("﻿")) text = text.substring(1);
            JsonElement e = JsonParser.parseString(text);
            return e instanceof JsonObject o ? o : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static byte[] json(JsonElement e) {
        return GSON.toJson(e).getBytes(StandardCharsets.UTF_8);
    }
}
