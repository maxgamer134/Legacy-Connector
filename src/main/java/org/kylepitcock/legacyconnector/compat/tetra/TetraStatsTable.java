package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tetra (labelled compat): the hand-tuned stats of the generated materials ({@code tetra-material-stats.tsv}, method in
 * docs/wiki/Tetra-Material-Tuning.md). A row is keyed by the material name (metals, gems, stones) or by the item id (hides, scales, fibres,
 * bones, rods); its values replace the computed ones. A material without a row keeps the computed stats and is named in one log line.
 */
final class TetraStatsTable {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TetraStats");
    private static volatile Map<String, String[]> rows;
    private static final Set<String> UNTUNED = new TreeSet<>();

    private TetraStatsTable() {}

    private static Map<String, String[]> rows() {
        Map<String, String[]> r = rows;
        if (r != null) return r;
        r = new HashMap<>();
        try (InputStream in = TetraStatsTable.class.getResourceAsStream("/legacyconnector/tetra-material-stats.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] f = line.split("\t");
                    if (f.length < 15) {
                        LOG.warn("tetra-material-stats.tsv: a row with {} columns is left out: {}", f.length, line);
                        continue;
                    }
                    // a material of several items (tetra-extra-materials.tsv lists them ',' separated) is found by any of them
                    for (String key : f[0].split(",")) if (!key.isBlank()) r.putIfAbsent(key.trim(), f);
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("tetra-material-stats.tsv could not be read: {}", e.toString());
        }
        return rows = r;
    }

    /** The category column of the row keyed by this material name, or null when there is none. */
    static String category(String name) {
        String[] f = rows().get(name);
        return f == null ? null : f[1].trim();
    }

    /**
     * The key of the entry's row: the first of its items' ids that has one (listed hides, woods, gems...), else its material name; null when
     * neither has. Ids first: a listed item's key may equal a metal row's name (Shadow World's shadow planks and Tainted Magic's shadow metal).
     */
    static String rowKey(TetraMaterials.Entry e) {
        Map<String, String[]> all = rows();
        for (Item i : e.m().items) {
            String id = BuiltInRegistries.ITEM.getKey(i).toString();
            if (all.containsKey(id)) return id;
        }
        return all.containsKey(e.m().name) ? e.m().name : null;
    }

    /** Applies the row of the entry (by material name, else by one of its items' ids). @return whether a row was found */
    static boolean apply(TetraMaterials.Entry e, JsonObject o) {
        String key = rowKey(e);
        String[] f = key == null ? null : rows().get(key);
        if (f == null) {
            synchronized (UNTUNED) {
                UNTUNED.add(e.category() + "/" + e.m().name);
            }
            return false;
        }
        try {
            o.addProperty("primary", Float.parseFloat(f[2].trim()));
            o.addProperty("secondary", Float.parseFloat(f[3].trim()));
            o.addProperty("tertiary", Float.parseFloat(f[4].trim()));
            o.addProperty("durability", Integer.parseInt(f[5].trim()));
            o.addProperty("integrityCost", Integer.parseInt(f[6].trim()));
            o.addProperty("integrityGain", Integer.parseInt(f[7].trim()));
            o.addProperty("magicCapacity", Integer.parseInt(f[8].trim()));
            String level = f[9].trim();
            if (level.equals("-")) {
                o.addProperty("toolLevel", 0);
                o.addProperty("toolEfficiency", 0);
            } else {
                o.addProperty("toolLevel", level);
                o.addProperty("toolEfficiency", Float.parseFloat(f[10].trim()));
            }
            JsonObject required = new JsonObject();
            String req = f[11].trim();
            if (!req.equals("-")) {
                int colon = req.indexOf(':');
                required.addProperty(req.substring(0, colon), req.substring(colon + 1));
            }
            o.add("requiredTools", required);
            o.remove("effects");
            JsonObject effects = new JsonObject();
            for (String kv : list(f[12])) {
                String[] p = kv.split("=", 2);
                String v = p[1].trim();
                int slash = v.indexOf('/');
                if (slash < 0) {
                    effects.addProperty(p[0].trim(), Float.parseFloat(v));
                } else {
                    JsonArray pair = new JsonArray();
                    pair.add(Float.parseFloat(v.substring(0, slash)));
                    pair.add(Float.parseFloat(v.substring(slash + 1)));
                    effects.add(p[0].trim(), pair);
                }
            }
            if (effects.size() > 0) o.add("effects", effects);
            o.remove("improvements");
            JsonObject improvements = new JsonObject();
            for (String kv : list(f[13])) {
                String[] p = kv.split("=", 2);
                improvements.addProperty(p[0].trim(), Integer.parseInt(p[1].trim()));
            }
            if (improvements.size() > 0) o.add("improvements", improvements);
            JsonArray textures = new JsonArray();
            for (String t : f[14].trim().split(",")) if (!t.isBlank()) textures.add(t.trim());
            if (textures.size() > 0) o.add("textures", textures);
            return true;
        } catch (RuntimeException ex) {
            LOG.warn("tetra-material-stats.tsv: the row of {} does not parse ({}); computed stats kept", f[0], ex.toString());
            return false;
        }
    }

    /** One line naming the generated materials no row tuned (they keep the computed stats). */
    static void report() {
        synchronized (UNTUNED) {
            if (!UNTUNED.isEmpty()) {
                LOG.info("{} Tetra materials have no hand-tuned row in tetra-material-stats.tsv and keep computed stats: {}", UNTUNED.size(), UNTUNED);
            }
        }
    }

    private static String[] list(String field) {
        String v = field.trim();
        return v.isEmpty() || v.equals("-") ? new String[0] : v.split(";");
    }
}
