package org.kylebeep.legacyconnector.loader.resource;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.TreeMap;

/**
 * What a 1.16 to 1.18.2 biome file says and 1.21.1's biome has no field for: its category (until 1.18.2), its depth, scale and surface builder (until
 * 1.17.1). Mods ask the game for all of them, so the jar carries them beside the converted file; the runtime ({@code BiomeFiles1165}) reads them.
 */
public final class BiomeFiles1165 {
    public static final String RESOURCE = "META-INF/legacyconnector/biomes-1165.tsv";
    private static final Gson GSON = new Gson();

    private BiomeFiles1165() {}

    /**
     * One line for each biome file of the jar's own data pack, but the game's biomes (their files are reduced to what they add, {@link Worldgen1165}):
     * id, category, depth, scale, surface builder (the name of a configured one the jar has no file of, or {@code {type, config}}); an empty field is
     * one the file has not. Null for a jar without such a file.
     */
    public static byte[] scan(Map<String, byte[]> entries) {
        Map<String, String> lines = new TreeMap<>();
        for (var e : entries.entrySet()) {
            String id = id(e.getKey());
            if (id == null || id.startsWith("minecraft:")) continue;
            JsonObject o = parse(e.getValue());
            if (o == null || !o.has("category") && !o.has("depth") && !o.has("scale") && !o.has("surface_builder")) continue;
            lines.put(id, id + "\t" + text(o, "category") + "\t" + number(o, "depth") + "\t" + number(o, "scale") + "\t" + surface(o.get("surface_builder"), entries));
        }
        return lines.isEmpty() ? null : (String.join("\n", lines.values()) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static String surface(JsonElement surface, Map<String, byte[]> entries) {
        if (surface instanceof JsonObject inline) return GSON.toJson(inline);
        if (surface == null || !surface.isJsonPrimitive()) return "";
        String name = surface.getAsString().indexOf(':') < 0 ? "minecraft:" + surface.getAsString() : surface.getAsString();
        int colon = name.indexOf(':');
        JsonObject file = parse(entries.get("data/" + name.substring(0, colon) + "/worldgen/configured_surface_builder/" + name.substring(colon + 1) + ".json"));
        return file != null ? GSON.toJson(file) : GSON.toJson(name);
    }

    private static String text(JsonObject o, String key) {
        return o.get(key) != null && o.get(key).isJsonPrimitive() ? o.get(key).getAsString().replaceAll("\\s", "") : "";
    }

    private static String number(JsonObject o, String key) {
        try {
            return o.get(key) != null && o.get(key).isJsonPrimitive() ? Float.toString(o.get(key).getAsFloat()) : "";
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** {@code ns:path} of {@code data/ns/worldgen/biome/path.json}, or null. */
    private static String id(String file) {
        if (!file.startsWith("data/") || !file.endsWith(".json")) return null;
        int slash = file.indexOf('/', 5);
        String folder = "/worldgen/biome/";
        if (slash < 0 || !file.startsWith(folder, slash)) return null;
        return file.substring(5, slash) + ":" + file.substring(slash + folder.length(), file.length() - ".json".length());
    }

    private static JsonObject parse(byte[] data) {
        if (data == null) return null;
        try {
            return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)) instanceof JsonObject o ? o : null;
        } catch (RuntimeException e) {
            return null; // the game reports a file it cannot read
        }
    }
}
