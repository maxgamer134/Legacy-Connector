package legacyconnector.v1_7_10.net.minecraft.world.storage;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.SavedDataStorage;

/**
 * Legacy saved-data registry over a modern {@link SavedDataStorage}: each legacy {@link WorldSavedData} is stored
 * as {@code data/legacy_<name>.dat} in the world. Without a storage (client side) data lives in memory only.
 */
public class MapStorage {
    private static final String VERSION = "1.7.10";
    private final SavedDataStorage storage;
    private final Map<String, WorldSavedData> loadedDataMap = new HashMap<>();
    /** The loaded data as a list (1.7.10 kept both; access transformers and reflection of mods read it). */
    public final java.util.List<WorldSavedData> loadedDataList = new java.util.ArrayList<>();

    public MapStorage(SavedDataStorage storage) {
        this.storage = storage;
        org.kylebeep.legacyconnector.core.SavedDataFiles.migrate(storage);
    }

    /**
     * Mods that pass the world's save handler (Mystcraft reads its saved ages this way at server start, before any world asks): the
     * running server's own data folder; in memory only without a server (client side).
     */
    public MapStorage(ISaveHandler handler) {
        this(serverStorage(handler));
    }

    private static SavedDataStorage serverStorage(ISaveHandler handler) {
        if (handler == null) return null;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var overworld = server == null ? null : server.overworld();
        if (overworld == null) return null;
        // only the save handler of the server's world (a client world's handler points nowhere)
        java.io.File dir = handler.getWorldDirectory();
        java.io.File root = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toFile();
        try {
            if (dir == null || !dir.getCanonicalFile().equals(root.getCanonicalFile())) return null;
        } catch (java.io.IOException e) {
            return null;
        }
        return overworld.getDataStorage();
    }

    private String file(String name) {
        return org.kylebeep.legacyconnector.core.SavedDataFiles.file(storage, name);
    }

    /** The saved data, or null if none was saved yet (mods then create it and call {@link #setData}). One thread at a time: two first reads made two objects of one file. */
    public synchronized WorldSavedData loadData(Class<?> type, String name) {
        WorldSavedData cached = loadedDataMap.get(name);
        if (cached != null || storage == null) return cached;
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOriginal(storage, name);
        Adapter adapter = (Adapter) org.kylebeep.legacyconnector.core.LayerSavedData.load(storage, file(name), VERSION, tag -> Adapter.load(create(type, name), tag));
        if (adapter == null || adapter.legacy == null) return null;
        loadedDataMap.put(name, adapter.legacy);
        loadedDataList.add(adapter.legacy);
        return adapter.legacy;
    }

    public synchronized void setData(String name, WorldSavedData data) {
        if (data == null) return;
        WorldSavedData previous = loadedDataMap.put(name, data);
        if (previous != null) loadedDataList.remove(previous);
        loadedDataList.add(data);
        if (storage != null) org.kylebeep.legacyconnector.core.LayerSavedData.set(storage, file(name), VERSION, new Adapter(data));
    }

    /** The client's world is gone (1.7.10 made a new storage for every client world). */
    public synchronized void mcc$forget() {
        if (storage != null) return;
        loadedDataMap.clear();
        loadedDataList.clear();
    }

    public void saveAllData() {
        if (storage != null) storage.save();
    }

    /** Writes one saved data to its file at once, changed or not (private in the game, mods open it with an access transformer). The dirty mark stays the caller's. */
    public void saveData(WorldSavedData data) {
        if (storage == null) return;
        try {
            NBTTagCompound tag = new NBTTagCompound();
            data.writeToNBT(tag);
            org.kylebeep.legacyconnector.core.LayerSavedData.write(storage, file(data.mapName), VERSION, tag.mcc$modern());
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").warn("Cannot save legacy saved data {}", data == null ? null : data.mapName, e);
        }
    }

    public synchronized int getUniqueDataId(String key) {
        WorldSavedData counts = loadData(IdCounts.class, "idcounts");
        if (counts == null) {
            IdCounts fresh = new IdCounts("idcounts");
            fresh.counts.putAll(org.kylebeep.legacyconnector.core.SavedDataFiles.originalCounts(storage));
            counts = fresh;
            setData("idcounts", counts);
        }
        return ((IdCounts) counts).next(key);
    }

    private static WorldSavedData create(Class<?> type, String name) {
        try {
            var ctor = type.getDeclaredConstructor(String.class);
            ctor.setAccessible(true);
            return (WorldSavedData) ctor.newInstance(name);
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").warn("Cannot create legacy saved data {} ({})", name, type.getName(), e);
            return null;
        }
    }

    /** This layer's part of the saved file, holding a legacy instance. */
    private record Adapter(WorldSavedData legacy) implements org.kylebeep.legacyconnector.core.LayerSavedData.Part {
        static Adapter load(WorldSavedData legacy, CompoundTag tag) {
            if (legacy == null) return null;
            legacy.readFromNBT(new NBTTagCompound(tag));
            return new Adapter(legacy);
        }

        @Override
        public CompoundTag write() {
            NBTTagCompound data = new NBTTagCompound();
            legacy.writeToNBT(data);
            legacy.setDirty(false);
            return data.mcc$modern();
        }

        @Override
        public Object source() {
            return legacy;
        }

        @Override
        public boolean dirty() {
            return legacy.isDirty();
        }
    }

    /** Legacy "idcounts" (map ids and similar counters). */
    public static final class IdCounts extends WorldSavedData {
        private final Map<String, Integer> counts = new HashMap<>();

        public IdCounts(String name) {
            super(name);
        }

        int next(String key) {
            int id = counts.getOrDefault(key, -1) + 1;
            counts.put(key, id);
            markDirty();
            return id;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            for (String k : tag.getKeySet()) counts.put(k, tag.getInteger(k));
        }

        @Override
        public void writeToNBT(NBTTagCompound tag) {
            counts.forEach(tag::setInteger);
        }
    }
}
