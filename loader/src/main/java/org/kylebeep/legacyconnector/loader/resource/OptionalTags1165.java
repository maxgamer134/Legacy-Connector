package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tag files of 1.16.5 and older jars with a list {@code "optional"} beside {@code "values"}: Forge up to 1.16.5 read it
 * ({@code ForgeHooks.deserializeTagAdditions}) as entries that may be missing, mostly the content of other mods. Forge 1.17 dropped it for the game's own
 * {@code {"id": …, "required": false}} entries, which is what they become. {@code "remove"} beside it is still read by NeoForge.
 */
public final class OptionalTags1165 {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private OptionalTags1165() {}

    public static Map<String, byte[]> convertAll(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, byte[]> out = null;
        for (var e : entries.entrySet()) {
            String path = e.getKey();
            if (!path.startsWith("data/") || !path.endsWith(".json") || !path.contains("/tags/")) continue;
            String text = new String(e.getValue(), StandardCharsets.UTF_8);
            if (!text.contains("\"optional\"")) continue;
            JsonElement root;
            try {
                root = JsonParser.parseString(text);
            } catch (RuntimeException unreadable) {
                continue; // the game's own reader reports it
            }
            if (!root.isJsonObject() || !join(root.getAsJsonObject())) continue;
            if (out == null) out = new LinkedHashMap<>(entries);
            out.put(path, GSON.toJson(root).getBytes(StandardCharsets.UTF_8));
            stats.add("1165_optional_tag_list");
        }
        return out == null ? entries : out;
    }

    private static boolean join(JsonObject tag) {
        if (!(tag.get("optional") instanceof JsonArray optional) || !(tag.get("values") instanceof JsonArray values)) return false;
        for (JsonElement id : optional) {
            // Forge read strings and refused the file for anything else
            if (!id.isJsonPrimitive()) return false;
        }
        for (JsonElement id : optional) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", id.getAsString());
            entry.addProperty("required", false);
            values.add(entry);
        }
        tag.remove("optional");
        return true;
    }
}
