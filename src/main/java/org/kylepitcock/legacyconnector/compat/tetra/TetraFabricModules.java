package org.kylepitcock.legacyconnector.compat.tetra;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Supplier;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lets cloth (silk) be used where string is. Tetra's fabric folder holds only its wool, and the only part offering it is the wool belt
 * (tetra:fabric/wool/), so a fabric material of ours would fit nothing. Our cloth goes in its own subfolder ({@link #FOLDER}), and every
 * module of the installed Tetra whose materials list offers tetra:fibre/ is written again with that subfolder beside it (the generated pack sits
 * above Tetra's data). Wool is left as Tetra has it; the module files come from the Tetra jar in the game, so they follow its updates.
 */
final class TetraFabricModules {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TetraFabric");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Our cloth's folder under data/tetra/materials, without the trailing slash. */
    static final String FOLDER = "fabric/cloth";
    private static final String FIBRE = "tetra:fibre/";
    private static final String CLOTH = "tetra:" + FOLDER + "/";

    private TetraFabricModules() {}

    /** Writes the patched module files of the installed Tetra into the generated data. */
    static void patch(Map<String, Supplier<byte[]>> out) {
        IModFileInfo info = ModList.get().getModFileById("tetra");
        if (info == null) return;
        int patched = 0;
        try {
            Path dir = info.getFile().findResource("data", "tetra", "modules");
            if (dir == null || !Files.isDirectory(dir)) return;
            try (var walk = Files.walk(dir)) {
                for (Path file : (Iterable<Path>) walk.filter(f -> f.toString().endsWith(".json"))::iterator) {
                    try {
                        JsonElement root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8));
                        if (!addCloth(root)) continue;
                        String rel = dir.relativize(file).toString().replace('\\', '/');
                        byte[] bytes = GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
                        out.put("data/tetra/modules/" + rel, () -> bytes);
                        patched++;
                    } catch (RuntimeException | IOException e) {
                        // a module file that does not parse is left as Tetra has it
                    }
                }
            }
        } catch (RuntimeException | IOException e) {
            LOG.warn("Tetra's modules could not be read, cloth materials fit no part: {}", e.toString());
            return;
        }
        LOG.info("Tetra parts that take string also take cloth now: {} module files", patched);
    }

    /** Adds our cloth folder to every "materials" list offering fibre. @return whether anything was added */
    private static boolean addCloth(JsonElement e) {
        boolean changed = false;
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> m : e.getAsJsonObject().entrySet()) {
                if (m.getKey().equals("materials") && m.getValue().isJsonArray()) {
                    JsonArray list = m.getValue().getAsJsonArray();
                    boolean fibre = false, cloth = false;
                    for (JsonElement x : list) {
                        if (!x.isJsonPrimitive()) continue;
                        fibre |= x.getAsString().equals(FIBRE);
                        cloth |= x.getAsString().equals(CLOTH);
                    }
                    if (fibre && !cloth) {
                        list.add(CLOTH);
                        changed = true;
                    }
                } else {
                    changed |= addCloth(m.getValue());
                }
            }
        } else if (e.isJsonArray()) {
            for (JsonElement x : e.getAsJsonArray()) changed |= addCloth(x);
        }
        return changed;
    }
}
