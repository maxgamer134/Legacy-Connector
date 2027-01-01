package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * The numbers of maps. 1.7.10 and 1.12.2 had one counter for the game's maps and the mods' ({@code getUniqueDataId("map")}); a number names the map
 * in the packets to the client too, so a mod's map must not have that of one of the game's.
 */
public final class MapNumbers {
    /** What mods ask the counter of maps with. */
    public static final String KEY = "map";

    private MapNumbers() {}

    /** The next number of the game's own counter in {@code storage}. It passes {@code lastOfMods}, the last one mods got in a world of an earlier build. */
    public static int next(DimensionDataStorage storage, int lastOfMods) {
        synchronized (storage) { // its map takes one thread at a time (LayerSavedData)
            MapIndex index = storage.computeIfAbsent(MapIndex.factory(), MapIndex.FILE_NAME);
            int id;
            do id = index.getFreeAuxValueForMap().id(); while (id <= lastOfMods);
            return id;
        }
    }

    /** The game's counter goes on after {@code taken}, if it is not there yet. */
    static void pass(DimensionDataStorage storage, int taken) {
        if (taken < 0) return;
        synchronized (storage) {
            MapIndex index = storage.computeIfAbsent(MapIndex.factory(), MapIndex.FILE_NAME);
            if (index.usedAuxIds.getInt(KEY) >= taken) return;
            index.usedAuxIds.put(KEY, taken);
            index.setDirty();
        }
    }
}
