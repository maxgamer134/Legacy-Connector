package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * Which biomes the game's own villages start in, from the list of village biomes 1.7.10 and 1.12.2 kept ({@code BiomeManager.addVillageBiome} and
 * {@code removeVillageBiome}). A mod's biome of the overworld has villages when its mod put it there and not because it looks like the plains; one that only
 * a mod's own world type or dimension has gets none of the game's. What mods add or remove of the game's own biomes counts as well; the biomes the old
 * versions did not have, and the game's biomes nobody touched, stay as they are. A biome that 1.21.1 no longer has on its own (the forest hills) stands for
 * the one it became part of.
 */
public final class VillageBiomes {
    private static final String TAG = "has_structure/village_";
    /** The game's biomes that have villages without any mod. */
    private static final Set<String> GAME = Set.of("minecraft:plains", "minecraft:meadow", "minecraft:desert", "minecraft:savanna", "minecraft:snowy_plains",
            "minecraft:taiga");

    /** The game's biomes outside the overworld: the old Nether and End had no villages, whatever the list said. */
    private static final Set<String> ELSEWHERE = Set.of("minecraft:nether_wastes", "minecraft:soul_sand_valley", "minecraft:crimson_forest", "minecraft:warped_forest",
            "minecraft:basalt_deltas", "minecraft:the_end", "minecraft:end_highlands", "minecraft:end_midlands", "minecraft:small_end_islands", "minecraft:end_barrens",
            "minecraft:the_void");

    private VillageBiomes() {}

    /** Whether this tag ({@code has_structure/village_plains}) is decided here. */
    public static boolean decides(String tagPath) {
        return tagPath.startsWith(TAG);
    }

    /** The kind of village that suits a vanilla biome ({@code minecraft:snowy_taiga}); the old versions built plains villages wherever they had no other. */
    static String kind(String vanilla) {
        if (vanilla.contains("snowy") || vanilla.contains("frozen") || vanilla.contains("ice_spikes")) return "snowy";
        if (vanilla.contains("taiga")) return "taiga";
        if (vanilla.contains("desert")) return "desert";
        return vanilla.contains("savanna") ? "savanna" : "plains";
    }

    /**
     * The tag files.
     *
     * @param templates the mods' biomes of the overworld with the vanilla biome each is like
     * @param listed the ids of the biomes in the old list, a vanilla biome by its present id
     * @param before the vanilla biomes that list starts with
     */
    public static void contribute(Map<String, Supplier<byte[]>> out, Map<String, String> templates, Collection<String> listed, Collection<String> before) {
        Map<String, Set<String>> add = new TreeMap<>(), remove = new TreeMap<>();
        for (String id : listed) {
            if (ELSEWHERE.contains(id)) continue;
            String template = id.startsWith("minecraft:") ? GAME.contains(id) ? null : id : templates.get(id);
            if (template != null) add.computeIfAbsent(kind(template), k -> new TreeSet<>()).add(id);
        }
        for (String id : before) if (GAME.contains(id) && !listed.contains(id)) remove.computeIfAbsent(kind(id), k -> new TreeSet<>()).add(id);
        for (String kind : List.of("plains", "desert", "savanna", "snowy", "taiga")) {
            Set<String> added = add.getOrDefault(kind, Set.of()), removed = remove.getOrDefault(kind, Set.of());
            if (added.isEmpty() && removed.isEmpty()) continue;
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            json.add("values", array(added));
            if (!removed.isEmpty()) json.add("remove", array(removed));
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/minecraft/tags/worldgen/biome/" + TAG + kind + ".json", () -> bytes);
        }
    }

    private static JsonArray array(Set<String> ids) {
        JsonArray out = new JsonArray();
        for (String id : ids) {
            if (id.startsWith("minecraft:")) {
                out.add(id);
                continue;
            }
            JsonObject entry = new JsonObject(); // a biome that could not be made must not cost every other biome its villages
            entry.addProperty("id", id);
            entry.addProperty("required", false);
            out.add(entry);
        }
        return out;
    }
}
