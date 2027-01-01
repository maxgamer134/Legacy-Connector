package legacyconnector.v1_7_10.net.minecraft.world.storage;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.world.WorldSavedData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.DimensionDataStorage;

/**
 * Legacy saved-data registry over a modern {@link DimensionDataStorage}: each legacy {@link WorldSavedData} is stored
 * as {@code data/legacy_<name>.dat} in the world. Without a storage (client side) data lives in memory only.
 */
public class MapStorage {
    private static final String VERSION = "1.7.10";
    private final DimensionDataStorage storage;
    /** The files of a mod's own save handler, when there is no modern storage. */
    private final org.kylebeep.legacyconnector.core.HandlerStorage files;
    private final Map<String, WorldSavedData> loadedDataMap = new HashMap<>();
    private final org.kylebeep.legacyconnector.core.SavedDataTurns turns = new org.kylebeep.legacyconnector.core.SavedDataTurns();
    /** The loaded data as a list (1.7.10 kept both; access transformers and reflection of mods read it). */
    public final java.util.List<WorldSavedData> loadedDataList = new java.util.ArrayList<>();

    public MapStorage(DimensionDataStorage storage) {
        this(storage, (org.kylebeep.legacyconnector.core.HandlerStorage) null);
    }

    private MapStorage(DimensionDataStorage storage, org.kylebeep.legacyconnector.core.HandlerStorage files) {
        this.storage = storage;
        this.files = files;
        org.kylebeep.legacyconnector.core.SavedDataFiles.migrate(storage);
    }

    private MapStorage(DimensionDataStorage storage, ISaveHandler handler) {
        this(storage, storage != null || handler == null ? null : new org.kylebeep.legacyconnector.core.HandlerStorage(handler::getMapFileFromName));
    }

    /**
     * Mods that pass a save handler (Mystcraft reads its saved ages this way at server start, before any world asks): the running server's own data folder
     * when the handler is the world's, else the files the handler names; in memory for none (client side).
     */
    public MapStorage(ISaveHandler handler) {
        this(org.kylebeep.legacyconnector.core.HandlerStorage.live(handler == null ? null : handler.getMapFileFromName("idcounts")), handler);
    }

    private String file(String name) {
        return org.kylebeep.legacyconnector.core.SavedDataFiles.file(storage, name);
    }

    /** Runs {@code read}, a look for the data {@code name} that makes it when there is none, as the only one for that name. */
    public <T> T mcc$one(String name, java.util.function.Supplier<T> read) {
        return turns.one(name, read);
    }

    private synchronized WorldSavedData known(String name) {
        return loadedDataMap.get(name);
    }

    /** The saved data, or null if none was saved yet (mods then create it and call {@link #setData}). The monitor is not held while the mod reads it. */
    public WorldSavedData loadData(Class<?> type, String name) {
        WorldSavedData known = known(name);
        return known != null || storage == null && files == null ? known : turns.one(name, () -> read(type, name));
    }

    private WorldSavedData read(Class<?> type, String name) {
        WorldSavedData known = known(name);
        if (known != null) return known;
        if (files != null) return ofHandler(type, name);
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOriginal(storage, name);
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOlder(storage, name, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1710);
        Adapter adapter = (Adapter) org.kylebeep.legacyconnector.core.LayerSavedData.load(storage, file(name), VERSION, tag -> Adapter.load(create(type, name), tag));
        if (adapter == null || adapter.legacy == null) return null;
        synchronized (this) {
            WorldSavedData meanwhile = loadedDataMap.putIfAbsent(name, adapter.legacy);
            if (meanwhile != null) return meanwhile;
            loadedDataList.add(adapter.legacy);
            return adapter.legacy;
        }
    }

    /** The data of the handler's file, as it was made when that cannot be read; null for no file. */
    private WorldSavedData ofHandler(Class<?> type, String name) {
        if (!files.has(name)) return null;
        WorldSavedData made = create(type, name);
        if (made == null) return null;
        try {
            made.readFromNBT(new NBTTagCompound(files.read(name, VERSION)));
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").error("Cannot read legacy saved data {}", name, e);
        }
        synchronized (this) {
            WorldSavedData meanwhile = loadedDataMap.putIfAbsent(name, made);
            if (meanwhile != null) return meanwhile;
            loadedDataList.add(made);
            return made;
        }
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
        if (storage != null || files != null) return;
        loadedDataMap.clear();
        loadedDataList.clear();
    }

    public void saveAllData() {
        if (storage != null) {
            storage.save();
            org.kylebeep.legacyconnector.core.HandlerStorage.written();
        } else if (files != null) {
            java.util.List<WorldSavedData> all;
            synchronized (this) {
                all = new java.util.ArrayList<>(loadedDataList);
            }
            for (WorldSavedData data : all) {
                if (!data.isDirty()) continue;
                if (mcc$written(data)) data.setDirty(false);
            }
        }
    }

    /** Writes one saved data to its file at once, changed or not (private in the game, mods open it with an access transformer). The dirty mark stays the caller's. */
    public void saveData(WorldSavedData data) {
        mcc$written(data);
    }

    /** False when the file could not be written: the data stays marked, and the next save tries again. The original forgot the change. */
    private boolean mcc$written(WorldSavedData data) {
        if (storage == null && files == null) return true;
        try {
            NBTTagCompound tag = new NBTTagCompound();
            data.writeToNBT(tag);
            if (files != null) {
                files.write(data.mapName, VERSION, tag.mcc$modern());
                return true;
            }
            org.kylebeep.legacyconnector.core.LayerSavedData.write(storage, file(data.mapName), VERSION, tag.mcc$modern());
            org.kylebeep.legacyconnector.core.HandlerStorage.written();
            return true;
        } catch (Exception e) {
            if (files == null || files.firstFailure(data == null ? null : data.mapName)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").warn("Cannot save legacy saved data {}", data == null ? null : data.mapName, e);
            return false;
        }
    }

    public int getUniqueDataId(String key) {
        return files != null ? files.nextId(key) : turns.one("idcounts", () -> next(key));
    }

    private int next(String key) {
        WorldSavedData counts = loadData(IdCounts.class, "idcounts");
        if (counts == null) {
            IdCounts fresh = new IdCounts("idcounts");
            fresh.counts.putAll(org.kylebeep.legacyconnector.core.SavedDataFiles.originalCounts(storage));
            counts = fresh;
            setData("idcounts", counts);
        }
        IdCounts own = (IdCounts) counts;
        return storage != null && org.kylebeep.legacyconnector.core.MapNumbers.KEY.equals(key) ? own.nextMap(storage) : own.next(key);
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

        synchronized int next(String key) {
            org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.adopt(counts, key, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1710);
            int id = counts.getOrDefault(key, -1) + 1;
            counts.put(key, id);
            markDirty();
            return id;
        }

        /** The game counts its own maps with the same counter. */
        synchronized int nextMap(DimensionDataStorage storage) {
            String key = org.kylebeep.legacyconnector.core.MapNumbers.KEY;
            int id = org.kylebeep.legacyconnector.core.MapNumbers.next(storage, counts.getOrDefault(key, -1));
            counts.put(key, id);
            markDirty();
            return id;
        }

        @Override
        public synchronized void readFromNBT(NBTTagCompound tag) {
            for (String k : tag.mcc$modern().getAllKeys()) counts.put(k, tag.mcc$modern().getInt(k));
        }

        @Override
        public synchronized void writeToNBT(NBTTagCompound tag) {
            counts.forEach(tag::setInteger);
        }
    }
}
