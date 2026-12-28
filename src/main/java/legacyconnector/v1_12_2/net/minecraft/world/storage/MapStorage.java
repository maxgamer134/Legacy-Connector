package legacyconnector.v1_12_2.net.minecraft.world.storage;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.SavedDataStorage;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * 1.12.2 saved-data registry over a modern {@link SavedDataStorage}: each {@link WorldSavedData} is stored as
 * {@code data/<name>.dat} of its dimension (see SavedDataFiles). Without a storage (client side) data lives in memory only.
 */
public class MapStorage {
    private static final String VERSION = "1.12.2";
    private final SavedDataStorage storage;
    private final Map<String, WorldSavedData> loadedDataMap = new HashMap<>();

    public MapStorage(SavedDataStorage storage) {
        this.storage = storage;
        org.kylebeep.legacyconnector.core.SavedDataFiles.migrate(storage);
    }

    /** A storage a mod builds over a save handler: it keeps its data in memory (the world's own storages are the saved ones). */
    public MapStorage(ISaveHandler handler) {
        this((SavedDataStorage) null);
    }

    private static final Map<SavedDataStorage, MapStorage> STORAGES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final MapStorage CLIENT = new MapStorage((SavedDataStorage) null);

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

    /** The saved data, or null when none was saved yet (mods then create it and call {@link #setData}). */
    public synchronized WorldSavedData getOrLoadData(Class<? extends WorldSavedData> clazz, String dataIdentifier) {
        WorldSavedData cached = loadedDataMap.get(dataIdentifier);
        if (cached != null || storage == null) return cached;
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOriginal(storage, dataIdentifier);
        Adapter adapter = (Adapter) org.kylebeep.legacyconnector.core.LayerSavedData.load(storage, file(dataIdentifier), VERSION, tag -> Adapter.load(create(clazz, dataIdentifier), tag));
        if (adapter == null || adapter.legacy == null || !clazz.isInstance(adapter.legacy)) return null;
        loadedDataMap.put(dataIdentifier, adapter.legacy);
        return adapter.legacy;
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
        if (storage != null) storage.save();
    }

    /** Writes one saved data to its file at once, changed or not (private in the game, mods open it with an access transformer). The dirty mark stays the caller's. */
    public synchronized void saveData(WorldSavedData data) {
        if (storage == null) return;
        try {
            NBTTagCompound tag = new NBTTagCompound();
            NBTTagCompound written = data.writeToNBT(tag);
            org.kylebeep.legacyconnector.core.LayerSavedData.write(storage, file(data.mapName), VERSION, (written != null ? written : tag).mcc$modern());
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").warn("Cannot save legacy saved data {}", data == null ? null : data.mapName, e);
        }
    }

    public synchronized int getUniqueDataId(String key) {
        WorldSavedData counts = getOrLoadData(IdCounts.class, "idcounts");
        if (counts == null) {
            IdCounts fresh = new IdCounts("idcounts");
            org.kylebeep.legacyconnector.core.SavedDataFiles.originalCounts(storage).forEach((k, n) -> fresh.counts.put(k, n.shortValue()));
            counts = fresh;
            setData("idcounts", counts);
        }
        return ((IdCounts) counts).next(key);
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

        int next(String key) {
            short id = (short) (counts.getOrDefault(key, (short) -1) + 1);
            counts.put(key, id);
            markDirty();
            return id;
        }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            for (String k : tag.getKeySet()) counts.put(k, tag.getShort(k));
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            counts.forEach(tag::setShort);
            return tag;
        }
    }
}
