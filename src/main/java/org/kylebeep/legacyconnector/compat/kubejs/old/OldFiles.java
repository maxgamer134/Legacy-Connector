package org.kylebeep.legacyconnector.compat.kubejs.old;

import dev.latvian.mods.kubejs.script.data.GeneratedData;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * {@code kubejs/data} of a pack for 1.20.4 or before. Minecraft 1.21 reads none of its recipes, loot tables, tags and advancements, because their folders have
 * other names; a file in one of the old folders is therefore an old one whatever else the pack has, and is read through the converter the layer uses for the
 * data of old mods. Files under today's names stay as they are, and win when both are there. Nothing on disk changes.
 */
public final class OldFiles {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/KubeJS scripts");
    private static final Pattern OLD_FOLDER = Pattern.compile(
            "(?:recipes|loot_tables|advancements|structures|functions|predicates|item_modifiers|tags/(?:items|blocks|fluids|entity_types|game_events|functions))/.*"
                    + "|forge/(?:loot_modifiers|biome_modifier|structure_modifier)/.*|loot_modifiers/.*");

    private OldFiles() {
    }

    static boolean isOld(String namespace, String path) {
        return OLD_FOLDER.matcher(path).matches() && (!path.startsWith("loot_modifiers/") || namespace.equals("forge"));
    }

    public static Map<Identifier, GeneratedData> now(Map<Identifier, GeneratedData> files) {
        if (OldScripts.off()) return files;
        Map<Identifier, GeneratedData> out = null;
        int converted = 0;
        for (GeneratedData file : files.values()) {
            Identifier id = file.id();
            if (!isOld(id.getNamespace(), id.getPath())) continue;
            if (out == null) out = new HashMap<>(files);
            out.remove(id);
            for (var e : PackPaths1201.convertFile("data/" + id.getNamespace() + "/" + id.getPath(), file.data().get()).entrySet()) {
                String[] parts = e.getKey().split("/", 3);
                Identifier now = parts.length < 3 ? null : Identifier.tryBuild(parts[1], parts[2]);
                if (now == null || files.containsKey(now) && !now.equals(id)) continue;
                byte[] bytes = e.getValue();
                out.put(now, new GeneratedData(now, () -> bytes));
            }
            converted++;
        }
        if (converted > 0) LOG.info("kubejs/data: {} file(s) in the folders of Minecraft 1.20 and before are read in their 1.21.1 form", converted);
        return out == null ? files : Map.copyOf(out);
    }
}
