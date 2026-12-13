package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Names of the parts made of one generated material, as Tetra names its own (the blaze rod's "Blazing hilt", the phantom membrane's
 * "Twined phantom membrane"): {@code tetra.variant.<module key>/<material key>}. The hand-written list is
 * legacyconnector/tetra-variant-names.tsv, keyed like tetra-material-stats.tsv (material name or item id), so the name follows the
 * generated key whatever it becomes in a pack.
 */
final class TetraVariantNames {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TetraNames");
    private static volatile Map<String, List<String[]>> rows;

    private TetraVariantNames() {}

    private static Map<String, List<String[]>> rows() {
        Map<String, List<String[]>> r = rows;
        if (r != null) return r;
        r = new HashMap<>();
        try (InputStream in = TetraVariantNames.class.getResourceAsStream("/legacyconnector/tetra-variant-names.tsv")) {
            if (in != null) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\\R")) {
                    if (line.isBlank() || line.startsWith("#")) continue;
                    String[] f = line.split("\t");
                    if (f.length < 3) {
                        LOG.warn("tetra-variant-names.tsv: a row with {} columns is left out: {}", f.length, line);
                        continue;
                    }
                    r.computeIfAbsent(f[0].trim(), k -> new ArrayList<>()).add(new String[] {f[1].trim(), f[2].trim()});
                }
            }
        } catch (IOException | RuntimeException e) {
            LOG.warn("tetra-variant-names.tsv could not be read: {}", e.toString());
        }
        return rows = r;
    }

    /** Adds the named parts of the entry to the lang object. */
    static void add(TetraMaterials.Entry e, JsonObject lang) {
        String key = TetraStatsTable.rowKey(e);
        List<String[]> named = rows().get(key != null ? key : e.m().name);
        // a material of several items is named under any of their ids
        for (var i = e.m().items.iterator(); named == null && i.hasNext(); ) {
            named = rows().get(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i.next()).toString());
        }
        if (named == null) return;
        for (String[] n : named) {
            for (String module : n[0].split(",")) {
                if (module.isBlank()) continue;
                if (module.trim().equals("material")) {
                    // the material's own name, where its item id makes a poor one (Thaumcraft 6's enchanted fabric is "fabric")
                    lang.addProperty("tetra.material." + e.m().name, n[1]);
                    lang.addProperty("tetra.material." + e.m().name + ".prefix", n[1]);
                } else {
                    lang.addProperty("tetra.variant." + module.trim() + "/" + e.m().name, n[1]);
                }
            }
        }
    }
}
