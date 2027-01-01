package org.kylebeep.legacyconnector.loader;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The one reader of {@code mcmod.info} and of mixin configs. The game reads both leniently (FML's {@code MetadataCollection.from} with
 * {@code JsonParser.parse}, Mixin's {@code MixinConfig.create} with {@code Gson.fromJson}): comments, single quotes, names without quotes, line breaks
 * inside a text and a comma after the last entry are all accepted, and mods ship such files. A search of the text for {@code "package"} misses some of
 * them and finds what is commented out.
 */
public final class LenientJson {
    private LenientJson() {}

    /** A mixin config: its package ({@code a.b}, no dot at the end) and the classes it lists for both sides, the client and the server, as {@code a/b/C}. */
    public record MixinConfig(String mixinPackage, List<String> classes) {}

    /** The JSON object of a text, or null when it holds none. */
    public static JsonObject object(String text) {
        try {
            return JsonParser.parseString(text) instanceof JsonObject o ? o : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The mixin config a file holds, or null: an object with a package and a class list or a refmap. */
    public static MixinConfig mixinConfig(byte[] data) {
        String text = new String(data, StandardCharsets.UTF_8);
        if (!text.contains("package")) return null; // most JSON files of a jar are none; not worth parsing
        JsonObject o = object(text);
        if (o == null || !(o.get("package") instanceof JsonElement p) || !p.isJsonPrimitive() || !(o.has("mixins") || o.has("client") || o.has("server") || o.has("refmap"))) return null;
        String name = p.getAsString();
        if (name.endsWith(".")) name = name.substring(0, name.length() - 1);
        List<String> classes = new ArrayList<>();
        for (String side : List.of("mixins", "client", "server")) {
            if (o.get(side) instanceof JsonArray list) {
                for (JsonElement m : list) if (m.isJsonPrimitive()) classes.add((name + "." + m.getAsString()).replace('.', '/'));
            }
        }
        return new MixinConfig(name, classes);
    }

    /** The mod entries of an {@code mcmod.info}: a bare list, or {@code modList} (some write {@code modlist}) of an object. Throws when the file cannot be read. */
    public static List<JsonObject> modInfos(String text) {
        JsonElement root = JsonParser.parseString(text);
        JsonElement list = root;
        if (root instanceof JsonObject o) list = o.has("modList") ? o.get("modList") : o.get("modlist");
        List<JsonObject> out = new ArrayList<>();
        if (list instanceof JsonArray a) for (JsonElement e : a) if (e instanceof JsonObject mod) {
            dropNulls(mod);
            if (mod.has("modid")) out.add(mod);
        }
        return out;
    }

    /** What an extra comma leaves behind ({@code "authors": ["a",]} reads as "a" and null), and a field written as null, which says nothing either. */
    private static void dropNulls(JsonElement e) {
        if (e instanceof JsonObject o) {
            o.entrySet().removeIf(field -> field.getValue().isJsonNull());
            for (var field : o.entrySet()) dropNulls(field.getValue());
        } else if (e instanceof JsonArray a) {
            for (int i = a.size() - 1; i >= 0; i--) if (a.get(i).isJsonNull()) a.remove(i);
            for (JsonElement item : a) dropNulls(item);
        }
    }
}
