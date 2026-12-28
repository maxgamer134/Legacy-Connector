package org.kylebeep.legacyconnector.v1_11_2.bridge;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_12_2.net.minecraft.stats.StatBase;
import legacyconnector.v1_12_2.net.minecraft.util.IJsonSerializable;
import legacyconnector.v1_12_2.net.minecraft.util.JsonSerializableSet;
import net.minecraft.world.entity.player.Player;

/**
 * 1.11.2's statistic progress ({@code StatisticsManager.getProgress/setProgress}, e.g. the biomes an exploration achievement counted).
 * 1.11.2 kept one value object per player and statistic, which the mod changes in place, and wrote it to the stats file when the player
 * was saved. Here the objects are kept per player and written as JSON to the player's persisted data (kept through respawns) whenever the player is saved (and whenever
 * the value is read or set, so a change is never older than the last call).
 */
public final class StatProgress1112 {
    private static final String TAG = "legacyconnector:statProgress";
    private static final String PERSISTED = "PlayerPersisted";
    private static final Map<Player, Map<String, IJsonSerializable>> VALUES = new com.google.common.collect.MapMaker().weakKeys().makeMap(); // by identity: both sides' objects of a player are equal (same id)
    private static volatile boolean listening;

    private StatProgress1112() {
    }

    public static IJsonSerializable get(Player player, StatBase stat) {
        if (player == null || stat == null) return null;
        listen();
        var values = values(player);
        var value = values.get(stat.statId);
        if (value != null) {
            write(player, stat.statId, value);
            return value;
        }
        var data = persisted(player).getCompoundOrEmpty(TAG);
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(data, stat.statId, 8)) return null;
        try {
            var json = com.google.gson.JsonParser.parseString(data.getStringOr(stat.statId, ""));
            Class<?> clazz = stat.getSerializableClazz();
            if (clazz != null) value = (IJsonSerializable) clazz.getDeclaredConstructor().newInstance();
            else if (json.isJsonArray()) value = new JsonSerializableSet();
            else return null;
            value.fromJson(json);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
        values.put(stat.statId, value);
        return value;
    }

    public static void set(Player player, StatBase stat, IJsonSerializable value) {
        if (player == null || stat == null) return;
        listen();
        if (value == null) values(player).remove(stat.statId);
        else values(player).put(stat.statId, value);
        write(player, stat.statId, value);
    }

    private static Map<String, IJsonSerializable> values(Player player) {
        return VALUES.computeIfAbsent(player, p -> new ConcurrentHashMap<>());
    }

    /** The part of the player's data that survives respawning (NeoForge copies only this sub-tag to the new player). */
    private static net.minecraft.nbt.CompoundTag persisted(Player player) {
        var data = player.getPersistentData();
        if (!org.kylebeep.legacyconnector.core.OldNbt.contains(data, PERSISTED, 10)) data.put(PERSISTED, new net.minecraft.nbt.CompoundTag());
        return data.getCompoundOrEmpty(PERSISTED);
    }

    private static void write(Player player, String statId, IJsonSerializable value) {
        var root = persisted(player);
        var data = root.getCompoundOrEmpty(TAG);
        if (value == null) data.remove(statId);
        else data.putString(statId, value.getSerializableElement().toString());
        root.put(TAG, data);
    }

    /** Writes every value of the player when it is saved (the mod may have changed them in place since the last call). */
    private static void listen() {
        if (listening) return;
        synchronized (StatProgress1112.class) {
            if (listening) return;
            listening = true;
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
                    (net.neoforged.neoforge.event.entity.player.PlayerEvent.SaveToFile e) -> {
                        var values = VALUES.get(e.getEntity());
                        if (values != null) values.forEach((id, v) -> write(e.getEntity(), id, v));
                    });
        }
    }
}
