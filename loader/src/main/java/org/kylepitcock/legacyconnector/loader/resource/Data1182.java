package org.kylepitcock.legacyconnector.loader.resource;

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
 * Forward stage B, data side: the world generation data of a Forge 1.18.2 jar brought to 1.19.2's formats, before {@link Data1192} and
 * {@link DataConverter1201} take it on. Every rule is a format change of Minecraft 1.19, never a rule about one mod.
 *
 * <ul>
 *   <li><b>Configured structure features</b> became structures: {@code worldgen/configured_structure_feature/x.json} is
 *   {@code worldgen/structure/x.json}, {@code adapt_noise} is {@code terrain_adaptation} ({@code beard_thin} when true). A mod's own type keeps its
 *   {@code config} object, which the layer's structure type reads ({@code StructureFeature1182}). The vanilla jigsaw types (village, pillager
 *   outpost, bastion remnant) become {@code minecraft:jigsaw} with the parameters 1.18.2 hard coded for each. A file of another vanilla type is left
 *   out (counted): one structure file the registry cannot read fails the whole world generation data load. Tags of the folder move with it, their
 *   entries optional: 1.18.2 loaded worldgen tags apart from the registries and only logged a missing entry, 1.19.3+ loads them with the registry and
 *   one unbound entry (a structure the mod registered in code) stops the whole load.</li>
 *   <li><b>Structure sets</b>: a {@code concentric_rings} placement has {@code preferred_biomes} since 1.19 (empty: any biome).</li>
 * </ul>
 */
public final class Data1182 {
    private Data1182() {
    }

    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final String OLD_DIR = "/worldgen/configured_structure_feature/";
    private static final String NEW_DIR = "/worldgen/structure/";
    private static final String OLD_TAGS = "/tags/worldgen/configured_structure_feature/";
    private static final String NEW_TAGS = "/tags/worldgen/structure/";

    /** Converts a 1.18.2 jar's entries (others are kept as they are). */
    public static Map<String, byte[]> convertAll(Map<String, byte[]> entries, DataConverter1201.Stats stats) {
        Map<String, byte[]> out = new LinkedHashMap<>();
        for (var e : entries.entrySet()) {
            String name = e.getKey();
            byte[] data = e.getValue();
            if (!name.startsWith("data/") || !name.endsWith(".json")) {
                out.put(name, data);
                continue;
            }
            try {
                if (name.contains(OLD_TAGS)) {
                    out.put(name.replace(OLD_TAGS, NEW_TAGS), optionalValues(data));
                    stats.add("1182_structure_tag");
                } else if (name.contains(OLD_DIR)) {
                    byte[] converted = structure(data, stats);
                    if (converted != null) out.put(name.replace(OLD_DIR, NEW_DIR), converted);
                } else if (name.contains("/worldgen/structure_set/")) {
                    out.put(name, structureSet(data, stats));
                } else {
                    out.put(name, data);
                }
            } catch (RuntimeException ex) {
                stats.add("1182_convert_failed");
                out.put(name, data);
            }
        }
        return out;
    }

    /** A 1.18.2 configured structure feature as a 1.19 structure, or null when it cannot be one. */
    static byte[] structure(byte[] data, DataConverter1201.Stats stats) {
        JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        if (!root.isJsonObject()) return data;
        JsonObject in = root.getAsJsonObject();
        String type = in.has("type") ? in.get("type").getAsString() : "";
        if (!type.contains(":")) type = "minecraft:" + type;
        JsonObject config = in.has("config") && in.get("config").isJsonObject() ? in.getAsJsonObject("config") : new JsonObject();
        JsonObject out = new JsonObject();
        if (type.startsWith("minecraft:")) {
            JsonObject jigsaw = vanillaJigsaw(type.substring("minecraft:".length()), config);
            if (jigsaw == null) {
                stats.add("1182_structure_vanilla_type_left_out");
                return null;
            }
            out.addProperty("type", "minecraft:jigsaw");
            settings(in, out);
            jigsaw.entrySet().forEach(e -> out.add(e.getKey(), e.getValue()));
            stats.add("1182_structure_vanilla_jigsaw");
        } else {
            out.addProperty("type", type);
            settings(in, out);
            out.add("config", config);
            stats.add("1182_structure");
        }
        return GSON.toJson(out).getBytes(StandardCharsets.UTF_8);
    }

    private static void settings(JsonObject in, JsonObject out) {
        out.add("biomes", in.has("biomes") ? in.get("biomes") : new JsonArray());
        out.add("spawn_overrides", in.has("spawn_overrides") ? in.get("spawn_overrides") : new JsonObject());
        // 1.19 made the decoration step part of the structure (1.18 took it from the structure feature type); vanilla's jigsaws and most
        // structures generate in surface_structures
        out.add("step", in.has("step") ? in.get("step") : new com.google.gson.JsonPrimitive("surface_structures"));
        boolean adapt = in.has("adapt_noise") && in.get("adapt_noise").getAsBoolean();
        out.addProperty("terrain_adaptation", adapt ? "beard_thin" : "none");
    }

    /** 1.18.2's vanilla jigsaw features: start pool and size from the configuration, the rest as 1.18.2 hard coded it per type. */
    private static JsonObject vanillaJigsaw(String type, JsonObject config) {
        int startY;
        boolean heightmap;
        boolean expansionHack;
        switch (type) {
            case "village" -> { startY = 0; heightmap = true; expansionHack = true; }
            case "pillager_outpost" -> { startY = 0; heightmap = true; expansionHack = false; }
            case "bastion_remnant" -> { startY = 33; heightmap = false; expansionHack = false; }
            default -> { return null; }
        }
        if (!config.has("start_pool")) return null;
        JsonObject o = new JsonObject();
        o.add("start_pool", config.get("start_pool"));
        o.addProperty("size", config.has("size") ? config.get("size").getAsInt() : 7);
        JsonObject height = new JsonObject();
        height.addProperty("absolute", startY);
        o.add("start_height", height);
        if (heightmap) o.addProperty("project_start_to_heightmap", "WORLD_SURFACE_WG");
        o.addProperty("max_distance_from_center", 80);
        o.addProperty("use_expansion_hack", expansionHack);
        return o;
    }

    /** A tag file with every value optional ({@code {"id": ..., "required": false}}); other shapes are kept. */
    static byte[] optionalValues(byte[] data) {
        JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        if (!root.isJsonObject() || !root.getAsJsonObject().has("values") || !root.getAsJsonObject().get("values").isJsonArray()) return data;
        JsonArray values = new JsonArray();
        for (JsonElement v : root.getAsJsonObject().getAsJsonArray("values")) {
            if (v.isJsonPrimitive()) {
                JsonObject o = new JsonObject();
                o.add("id", v);
                o.addProperty("required", false);
                values.add(o);
            } else {
                if (v.isJsonObject()) v.getAsJsonObject().addProperty("required", false);
                values.add(v);
            }
        }
        root.getAsJsonObject().add("values", values);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    /** A structure set: the concentric rings placement got {@code preferred_biomes} in 1.19. */
    static byte[] structureSet(byte[] data, DataConverter1201.Stats stats) {
        JsonElement root = JsonParser.parseString(new String(data, StandardCharsets.UTF_8));
        if (!root.isJsonObject() || !root.getAsJsonObject().has("placement") || !root.getAsJsonObject().get("placement").isJsonObject()) return data;
        JsonObject placement = root.getAsJsonObject().getAsJsonObject("placement");
        String type = placement.has("type") ? placement.get("type").getAsString() : "";
        if (!type.endsWith("concentric_rings") || placement.has("preferred_biomes")) return data;
        placement.add("preferred_biomes", new JsonArray());
        stats.add("1182_structure_set_rings");
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }
}
