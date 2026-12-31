package org.kylebeep.legacyconnector.core.worldgen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;

/**
 * The mobs of monster room spawners. Forge kept one weighted list ({@code DungeonHooks}: skeleton 100, zombie 200, spider 100), to which mods of every version
 * add and from which they remove; 1.21.1 reads the {@code neoforge:monster_room_mobs} data map. Every layer's changes are added up here and become ONE
 * data map file: a data map replaces a mob's weight, it does not add to it, and of two files of the same name in one pack only one is read.
 *
 * <p>What a data pack or a modern mod says about a mob that no old mod touched stays. For one that an old mod changed this file decides: it counts from
 * Forge's list, since a data map cannot say "ten more than the others".
 */
public final class DungeonMobWeights {
    /** Forge's list before any mod, the same numbers as the data map NeoForge ships. */
    public static final Map<ResourceLocation, Integer> GAME = Map.of(ResourceLocation.withDefaultNamespace("skeleton"), 100,
            ResourceLocation.withDefaultNamespace("zombie"), 200, ResourceLocation.withDefaultNamespace("spider"), 100);
    static final String FILE = "data/neoforge/data_maps/entity_type/monster_room_mobs.json";
    /** Each version's {@code DungeonHooks}: gives what its mods changed (weight added to a mob, below zero for weight taken away). */
    private static final List<Consumer<Map<ResourceLocation, Integer>>> LAYERS = List.of(
            out -> legacyconnector.v1_7_10.net.minecraftforge.common.DungeonHooks.mcc$changes(out),
            out -> legacyconnector.v1_12_2.net.minecraftforge.common.DungeonHooks.mcc$changes(out),
            out -> org.kylebeep.legacyconnector.v1_20_1.migrate.DungeonMobs1201.changes(out));

    private DungeonMobWeights() {}

    /** A layer whose list starts with the game's three mobs: what differs from them is the mods' change. */
    public static void changes(Map<ResourceLocation, Integer> list, Map<ResourceLocation, Integer> out) {
        list.forEach((id, weight) -> out.merge(id, weight, Integer::sum));
        GAME.forEach((id, weight) -> out.merge(id, -weight, Integer::sum));
    }

    /** {@code GeneratedPack.Contributor}. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        List<Map<ResourceLocation, Integer>> all = new java.util.ArrayList<>();
        for (var layer : LAYERS) {
            Map<ResourceLocation, Integer> changes = new TreeMap<>();
            layer.accept(changes);
            all.add(changes);
        }
        JsonObject json = dataMap(together(all));
        if (json == null) return;
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(FILE, () -> bytes);
    }

    /** All versions' changes: additions add up, but a mob's weight can be taken away only once, however many versions' mods do it. */
    static Map<ResourceLocation, Integer> together(List<Map<ResourceLocation, Integer>> layers) {
        Map<ResourceLocation, Integer> added = new TreeMap<>(), taken = new TreeMap<>();
        for (var layer : layers) layer.forEach((id, change) -> {
            if (change > 0) added.merge(id, change, Integer::sum);
            else taken.merge(id, change, Math::min);
        });
        taken.forEach((id, change) -> added.merge(id, change, Integer::sum));
        return added;
    }

    /** The data map file for the changes; null when there are none, or when no mob would be left (the game cannot draw from an empty list). */
    static JsonObject dataMap(Map<ResourceLocation, Integer> changes) {
        JsonObject values = new JsonObject();
        JsonArray removed = new JsonArray();
        long left = 0;
        for (int weight : GAME.values()) left += weight;
        for (var change : new TreeMap<>(changes).entrySet()) {
            if (change.getValue() == 0) continue;
            int before = GAME.getOrDefault(change.getKey(), 0), after = Math.max(0, before + change.getValue());
            left += after - before;
            if (after > 0) {
                JsonObject entry = new JsonObject();
                entry.addProperty("weight", after);
                values.add(change.getKey().toString(), entry);
            } else if (before > 0) {
                removed.add(change.getKey().toString());
            }
        }
        if (values.isEmpty() && removed.isEmpty() || left <= 0) return null;
        JsonObject json = new JsonObject();
        json.add("values", values);
        if (!removed.isEmpty()) json.add("remove", removed);
        return json;
    }
}
