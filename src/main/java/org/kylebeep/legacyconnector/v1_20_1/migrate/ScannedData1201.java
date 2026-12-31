package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * What a 1.20.1 mixin into {@code SimpleJsonResourceReloadListener.scanDirectory} sees of a data folder (the loader's {@code ScanHooks1201} calls this
 * around its handlers): the folder's 1.20.1 name, for 1.21.1 reads {@code loot_table} where such a hook waits for {@code loot_tables}. The files read are
 * 1.21.1's; one the hook adds or changes is written as 1.20.1 had it and goes through the data converter, as the same file of a jar does. Recipes are
 * shown in the legacy shape ({@link LegacyRecipeJson1201}).
 */
public final class ScannedData1201 {
    private ScannedData1201() {}

    private record Scan(Map<ResourceLocation, JsonElement> all, String folder, Map<ResourceLocation, Long> before) {}

    /** The hooks running on this thread, the innermost first (a hook may scan a folder itself). */
    private static final ThreadLocal<Deque<Scan>> RUNNING = ThreadLocal.withInitial(ArrayDeque::new);

    /** The folder's name for the hook. */
    public static String folder(String folder) {
        return folder == null ? null : PackPaths1201.oldFolder(folder);
    }

    /** The files for the hook; {@code folder} is the name {@link #folder} gave. */
    public static Map<ResourceLocation, JsonElement> enter(Map<ResourceLocation, JsonElement> all, String folder, String owner) {
        if (all == null || folder == null) return all;
        if (folder.equals("recipes")) return LegacyRecipeJson1201.enter(all, owner);
        if (PackPaths1201.toModern(folder + "/").equals(folder + "/")) return all; // a folder of a mod's own, the same in both versions
        Map<ResourceLocation, Long> before = new HashMap<>();
        all.forEach((id, json) -> before.put(id, LegacyRecipeJson1201.fingerprint(json)));
        RUNNING.get().push(new Scan(all, folder, before));
        return all;
    }

    /** Before the hook returns: what it added or changed becomes 1.21.1 data. */
    public static void exit(Map<ResourceLocation, JsonElement> all) {
        if (all instanceof LegacyRecipeJson1201.View) {
            LegacyRecipeJson1201.exit(all);
            return;
        }
        Deque<Scan> running = RUNNING.get();
        if (running.stream().noneMatch(s -> s.all() == all)) return;
        Scan scan = running.pop();
        while (scan.all() != all) scan = running.pop(); // a hook that ended with an exception never came here
        if (running.isEmpty()) RUNNING.remove();
        Map<ResourceLocation, JsonElement> now = new HashMap<>();
        for (Map.Entry<ResourceLocation, JsonElement> e : all.entrySet()) {
            Long was = scan.before().get(e.getKey());
            if (e.getValue() != null && (was == null || was != LegacyRecipeJson1201.fingerprint(e.getValue()))) {
                now.put(e.getKey(), converted(scan.folder(), e.getKey(), e.getValue()));
            }
        }
        all.putAll(now);
    }

    private static JsonElement converted(String folder, ResourceLocation id, JsonElement json) {
        String path = "data/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ".json";
        Map<String, byte[]> files = PackPaths1201.convertFile(path, json.toString().getBytes(StandardCharsets.UTF_8));
        if (files.isEmpty()) return json;
        try {
            return JsonParser.parseString(new String(files.values().iterator().next(), StandardCharsets.UTF_8));
        } catch (RuntimeException notJson) {
            return json;
        }
    }
}
