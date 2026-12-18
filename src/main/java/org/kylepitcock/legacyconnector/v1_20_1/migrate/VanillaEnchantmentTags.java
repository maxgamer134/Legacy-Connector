package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Vanilla's own enchantment tags ({@code data/minecraft/tags/enchantment/*.json} of the game), read from the game's data (and the mods' copies, merged as a world merges them). The legacy views answer
 * {@code isTreasureOnly}, {@code isCurse}, {@code isTradeable}, {@code isDiscoverable} from these while the generated pack is built, before any world has
 * bound tags ({@link LegacyEnchantments#contribute}): a mixin that changes the answer then moves the enchantment in or out of the tag.
 */
final class VanillaEnchantmentTags {
    private VanillaEnchantmentTags() {}

    private static final Map<String, Set<String>> TAGS = new ConcurrentHashMap<>();

    /** Whether the vanilla tag {@code minecraft:<tag>} holds the enchantment id (tag references resolved). */
    static boolean contains(String tag, String id) {
        return members(tag).contains(id);
    }

    static Set<String> members(String tag) {
        return TAGS.computeIfAbsent(tag, t -> resolve(t, new HashSet<>()));
    }

    private static Set<String> resolve(String tag, Set<String> seen) {
        Set<String> out = new HashSet<>();
        if (!seen.add(tag)) return out;
        for (JsonObject json : read(tag)) {
            if (json.has("replace") && json.get("replace").getAsBoolean()) out.clear();
            if (!json.has("values")) continue;
            for (JsonElement v : json.getAsJsonArray("values")) {
                String s = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
                if (s.startsWith("#")) {
                    String ref = s.substring(1);
                    if (ref.startsWith("minecraft:")) out.addAll(resolve(ref.substring("minecraft:".length()), seen));
                } else {
                    out.add(s.contains(":") ? s : "minecraft:" + s);
                }
            }
            if (json.has("remove")) for (JsonElement v : json.getAsJsonArray("remove")) if (v.isJsonPrimitive()) out.remove(v.getAsString());
        }
        seen.remove(tag); // a tag two others reference resolves for both
        return out;
    }

    /** Every copy of the tag file (the game's and the mods' data, which a world merges), the game's first. */
    private static java.util.List<JsonObject> read(String tag) {
        return readAll("data/minecraft/tags/enchantment/" + tag + ".json");
    }

    /** Every copy of a data file on the game's and the mods' class path, the game's first. */
    static java.util.List<JsonObject> readAll(String path) {
        java.util.List<JsonObject> out = new java.util.ArrayList<>();
        Set<String> urls = new HashSet<>();
        try {
            var mc = net.neoforged.fml.ModList.get() == null ? null : net.neoforged.fml.ModList.get().getModFileById("minecraft");
            if (mc != null) {
                java.nio.file.Path p = mc.getFile().findResource(path.split("/"));
                if (java.nio.file.Files.isRegularFile(p)) {
                    urls.add(p.toUri().toString());
                    try (var r = java.nio.file.Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                        out.add(JsonParser.parseReader(r).getAsJsonObject());
                    }
                }
            }
        } catch (Exception | LinkageError e) {
            // the class path below
        }
        for (ClassLoader l : new ClassLoader[]{net.minecraft.world.item.enchantment.Enchantment.class.getClassLoader(), Thread.currentThread().getContextClassLoader()}) {
            if (l == null) continue;
            try {
                var e = l.getResources(path);
                while (e.hasMoreElements()) {
                    java.net.URL u = e.nextElement();
                    if (!urls.add(u.toString())) continue;
                    try (InputStream in = u.openStream()) {
                        out.add(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
                    } catch (Exception ex) {
                        // the next copy
                    }
                }
            } catch (Exception e) {
                // the next loader
            }
        }
        return out;
    }
}
