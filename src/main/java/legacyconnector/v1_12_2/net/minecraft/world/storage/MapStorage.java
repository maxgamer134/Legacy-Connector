package legacyconnector.v1_12_2.net.minecraft.world.storage;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * 1.12.2 saved-data registry over a modern {@link DimensionDataStorage}: each {@link WorldSavedData} is stored as
 * {@code data/<name>.dat} of its dimension (see SavedDataFiles). Without a storage (client side) data lives in memory only.
 */
public class MapStorage {
    private static final String VERSION = "1.12.2";
    private final DimensionDataStorage storage;
    /** The files of a mod's own save handler, when there is no modern storage. */
    private final org.kylebeep.legacyconnector.core.HandlerStorage files;
    private final Map<String, WorldSavedData> loadedDataMap = new HashMap<>();
    private final org.kylebeep.legacyconnector.core.SavedDataTurns turns = new org.kylebeep.legacyconnector.core.SavedDataTurns();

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

    /** A storage a mod makes over a save handler: the running world's own files, or the files its handler names; in memory for none. */
    public MapStorage(ISaveHandler handler) {
        this(org.kylebeep.legacyconnector.core.HandlerStorage.live(handler == null ? null : handler.getMapFileFromName("idcounts")), handler);
    }

    private static final Map<DimensionDataStorage, MapStorage> STORAGES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final MapStorage CLIENT = new MapStorage((DimensionDataStorage) null);

    /** The storage of a server level (the in-memory client one for null). */
    public static MapStorage mcc$of(net.minecraft.server.level.ServerLevel level) {
        if (level == null) return CLIENT;
        return org.kylebeep.legacyconnector.core.LevelReleases.view(STORAGES, level.getDataStorage(), MapStorage::new);
    }

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onClientLogout(() -> {
            synchronized (CLIENT) {
                CLIENT.loadedDataMap.clear();
            }
        });
        org.kylebeep.legacyconnector.core.LevelReleases.onLevelUnload(level -> {
            if (level instanceof net.minecraft.server.level.ServerLevel s) org.kylebeep.legacyconnector.core.LevelReleases.release(STORAGES, s.getDataStorage());
        });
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

    /** The saved data, or null when none was saved yet (mods then create it and call {@link #setData}). The monitor is not held while the mod reads it. */
    public WorldSavedData getOrLoadData(Class<? extends WorldSavedData> clazz, String dataIdentifier) {
        WorldSavedData known = known(dataIdentifier);
        return known != null || storage == null && files == null ? known : turns.one(dataIdentifier, () -> read(clazz, dataIdentifier));
    }

    private WorldSavedData read(Class<? extends WorldSavedData> clazz, String dataIdentifier) {
        WorldSavedData known = known(dataIdentifier);
        if (known != null) return known;
        if (files != null) return ofHandler(clazz, dataIdentifier);
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOriginal(storage, dataIdentifier);
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOlder(storage, dataIdentifier, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122);
        Adapter adapter = (Adapter) org.kylebeep.legacyconnector.core.LayerSavedData.load(storage, file(dataIdentifier), VERSION, tag -> Adapter.load(create(clazz, dataIdentifier), tag));
        if (adapter == null || adapter.legacy == null || !clazz.isInstance(adapter.legacy)) return null;
        synchronized (this) {
            WorldSavedData meanwhile = loadedDataMap.putIfAbsent(dataIdentifier, adapter.legacy);
            return meanwhile != null ? meanwhile : adapter.legacy;
        }
    }

    /** The data of the handler's file, as it was made when that cannot be read; null for no file. */
    private WorldSavedData ofHandler(Class<? extends WorldSavedData> clazz, String name) {
        if (!files.has(name)) return null;
        WorldSavedData made = create(clazz, name);
        if (made == null) return null;
        try {
            made.readFromNBT(new NBTTagCompound(files.read(name, VERSION)));
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").error("Cannot read legacy saved data {}", name, e);
        }
        synchronized (this) {
            WorldSavedData meanwhile = loadedDataMap.putIfAbsent(name, made);
            return meanwhile != null ? meanwhile : made;
        }
    }

    /** Phantom: the data to save; redirected to {@link #mcc$get$loadedDataList}. */
    @Deprecated
    public java.util.List<WorldSavedData> loadedDataList;

    /** The loaded data as the live list 1.12 saved from: data taken out of it stays known by its name but is not written again, data added is saved. */
    public static java.util.List<WorldSavedData> mcc$get$loadedDataList(MapStorage s) {
        return new java.util.AbstractList<>() {
            private java.util.List<WorldSavedData> now() {
                synchronized (s) {
                    java.util.List<WorldSavedData> out = new java.util.ArrayList<>();
                    for (WorldSavedData d : s.loadedDataMap.values()) if (!d.mcc$unsaved) out.add(d);
                    return out;
                }
            }

            @Override
            public WorldSavedData get(int index) {
                return now().get(index);
            }

            @Override
            public int size() {
                return now().size();
            }

            @Override
            public WorldSavedData remove(int index) {
                WorldSavedData d = now().get(index);
                d.mcc$unsaved = true;
                return d;
            }

            @Override
            public boolean remove(Object o) {
                int i = indexOf(o);
                if (i >= 0) remove(i);
                return i >= 0;
            }

            @Override
            public void add(int index, WorldSavedData data) {
                s.setData(data.mapName, data);
            }
        };
    }

    public synchronized void setData(String dataIdentifier, WorldSavedData data) {
        if (data == null) return;
        data.mcc$unsaved = false;
        loadedDataMap.put(dataIdentifier, data);
        if (storage != null) org.kylebeep.legacyconnector.core.LayerSavedData.set(storage, file(dataIdentifier), VERSION, new Adapter(data));
    }

    public void saveAllData() {
        if (storage != null) {
            storage.save();
            org.kylebeep.legacyconnector.core.HandlerStorage.written();
        } else if (files != null) {
            java.util.List<WorldSavedData> all;
            synchronized (this) {
                all = new java.util.ArrayList<>(loadedDataMap.values());
            }
            for (WorldSavedData data : all) {
                if (data.mcc$unsaved || !data.isDirty()) continue;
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
            NBTTagCompound written = data.writeToNBT(tag);
            CompoundTag modern = (written != null ? written : tag).mcc$modern();
            if (files != null) {
                files.write(data.mapName, VERSION, modern);
                return true;
            }
            org.kylebeep.legacyconnector.core.LayerSavedData.write(storage, file(data.mapName), VERSION, modern);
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
        WorldSavedData counts = getOrLoadData(IdCounts.class, "idcounts");
        if (counts == null) {
            IdCounts fresh = new IdCounts("idcounts");
            org.kylebeep.legacyconnector.core.SavedDataFiles.originalCounts(storage).forEach((k, n) -> fresh.counts.put(k, n.shortValue()));
            counts = fresh;
            setData("idcounts", counts);
        }
        IdCounts own = (IdCounts) counts;
        return storage != null && org.kylebeep.legacyconnector.core.MapNumbers.KEY.equals(key) ? own.nextMap(storage) : own.next(key);
    }

    private static WorldSavedData create(Class<?> type, String name) {
        try {
            var ctor = Declared.constructor(type, String.class);
            ctor.setAccessible(true);
            return (WorldSavedData) ctor.newInstance(name);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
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
            NBTTagCompound written = legacy.writeToNBT(data);
            legacy.setDirty(false);
            return (written != null ? written : data).mcc$modern();
        }

        @Override
        public Object source() {
            return legacy;
        }

        @Override
        public boolean dirty() {
            return legacy.isDirty() && !legacy.mcc$unsaved;
        }
    }

    /** Vanilla's "idcounts" (map ids and similar counters). */
    public static final class IdCounts extends WorldSavedData {
        private final Map<String, Short> counts = new HashMap<>();

        public IdCounts(String name) {
            super(name);
        }

        synchronized int next(String key) {
            org.kylebeep.legacyconnector.compat.jdk.SavedNameKeys.adopt(counts, key, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122);
            short id = (short) (counts.getOrDefault(key, (short) -1) + 1);
            counts.put(key, id);
            markDirty();
            return id;
        }

        /** The game counts its own maps with the same counter. */
        synchronized int nextMap(DimensionDataStorage storage) {
            String key = org.kylebeep.legacyconnector.core.MapNumbers.KEY;
            int id = org.kylebeep.legacyconnector.core.MapNumbers.next(storage, counts.getOrDefault(key, (short) -1));
            counts.put(key, (short) id);
            markDirty();
            return id;
        }

        @Override
        public synchronized void readFromNBT(NBTTagCompound tag) {
            for (String k : tag.mcc$modern().getAllKeys()) counts.put(k, tag.mcc$modern().getShort(k));
        }

        @Override
        public synchronized NBTTagCompound writeToNBT(NBTTagCompound tag) {
            counts.forEach(tag::setShort);
            return tag;
        }
    }
}
