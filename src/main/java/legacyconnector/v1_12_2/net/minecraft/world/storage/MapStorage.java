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

    /** The storage over one of the game's. */
    public static MapStorage mcc$view(DimensionDataStorage storage) {
        return org.kylebeep.legacyconnector.core.LevelReleases.view(STORAGES, storage, MapStorage::new);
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

    /** Shows the capabilities of the world this storage is of where Forge kept them; {@code WorldCapabilities1122} saves them, not this storage. */
    public static void mcc$capabilities(DimensionDataStorage of, legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher capabilities) {
        var data = new legacyconnector.v1_12_2.net.minecraftforge.common.util.WorldCapabilityData(capabilities);
        ((WorldSavedData) data).mcc$unsaved = true;
        MapStorage shown = org.kylebeep.legacyconnector.core.LevelReleases.view(STORAGES, of, MapStorage::new);
        synchronized (shown) {
            shown.loadedDataMap.put(legacyconnector.v1_12_2.net.minecraftforge.common.util.WorldCapabilityData.ID, data);
        }
    }

    private synchronized WorldSavedData known(String name) {
        return loadedDataMap.get(name);
    }

    /** The saved data, or null when none was saved yet (mods then create it and call {@link #setData}). The monitor is not held while the mod reads it. */
    public WorldSavedData getOrLoadData(Class<? extends WorldSavedData> clazz, String dataIdentifier) {
        WorldSavedData known = known(dataIdentifier);
        return known != null || storage == null && files == null ? current(dataIdentifier, known) : turns.one(dataIdentifier, () -> read(clazz, dataIdentifier));
    }

    /** The number of a map's name, when this storage is a world's, else -1. */
    private int mcc$map(String name) {
        return storage == null ? -1 : org.kylebeep.legacyconnector.core.StoredMaps.number(name);
    }

    /** A view of a map goes with the game's map of its name, should the game have another one by now. */
    private WorldSavedData current(String name, WorldSavedData known) {
        if (known instanceof MapData map && map.mcc$live != null && mcc$map(name) >= 0) {
            var now = org.kylebeep.legacyconnector.core.StoredMaps.game(storage, name);
            if (now != null && now != map.mcc$live) map.mcc$bind(now);
        }
        return known;
    }

    /** Data of a map that was read from the mod's file: the picture, place and markers are the game's, if both are one map. What the mod adds is the file's. */
    private void joinRead(String name, WorldSavedData read) {
        int number = read instanceof MapData ? mcc$map(name) : -1;
        if (number < 0 || !org.kylebeep.legacyconnector.core.StoredMaps.shared(storage, VERSION, number)) return;
        var now = org.kylebeep.legacyconnector.core.StoredMaps.game(storage, name);
        if (now != null) ((MapData) read).mcc$bind(now);
    }

    /** The mods stored nothing under that name: the game's own map of it, as its data was in the one store of the original; null for none. */
    private WorldSavedData ofGame(Class<?> type, String name) {
        int number = mcc$map(name);
        var map = number < 0 ? null : org.kylebeep.legacyconnector.core.StoredMaps.game(storage, name);
        if (map == null) return null;
        MapData made;
        boolean plain = type.isAssignableFrom(MapData.class);
        if (plain) {
            made = new MapData(name);
        } else if (MapData.class.isAssignableFrom(type) && create(type, name) instanceof MapData own) {
            // a class of the mod's: what it added is still in a file the original game wrote
            CompoundTag saved = org.kylebeep.legacyconnector.core.SavedDataFiles.originalMap(storage, name);
            NBTTagCompound tag = new NBTTagCompound();
            if (saved != null) {
                tag = new NBTTagCompound(saved);
            } else {
                MapData view = new MapData(name);
                view.mcc$bind(map);
                view.writeToNBT(tag);
            }
            own.readFromNBT(tag);
            made = own;
        } else {
            return null;
        }
        made.mcc$bind(map);
        synchronized (this) {
            WorldSavedData meanwhile = loadedDataMap.putIfAbsent(name, made);
            if (meanwhile != null) return meanwhile;
        }
        if (!plain) {
            org.kylebeep.legacyconnector.core.LayerSavedData.set(storage, file(name), VERSION, new Adapter(made));
            org.kylebeep.legacyconnector.core.StoredMaps.share(storage, VERSION, number);
            made.markDirty();
        }
        return made;
    }

    /** The data a mod stored under that name as a map of the game's, which the mod's object shows from then on; null when it stored no map. */
    public net.minecraft.world.level.saveddata.maps.MapItemSavedData mcc$gameMap(String name) {
        WorldSavedData known = known(name);
        if (known != null) return !(known instanceof MapData map) ? null : map.mcc$live != null ? map.mcc$live : map.mcc$join();
        // not read into an object here: the mod may have a class of its own for it
        CompoundTag tag = org.kylebeep.legacyconnector.core.LayerSavedData.peek(storage, file(name), VERSION);
        return tag == null || !org.kylebeep.legacyconnector.core.StoredMaps.isMap(tag) ? null : MapData.mcc$made(name, tag);
    }

    /** What this version's mods show the map {@code game} with, or null; nothing is read or made. */
    public MapData mcc$showing(String name, net.minecraft.world.level.saveddata.maps.MapItemSavedData game) {
        return known(name) instanceof MapData map && map.mcc$live == game ? map : null;
    }

    /** A mod stores a map under a number the game has a map for: the mod's is the game's from now on, as the original had one store. */
    private void place(String name, WorldSavedData data) {
        int number = data instanceof MapData ? mcc$map(name) : -1;
        if (number < 0) return;
        MapData map = (MapData) data;
        var game = org.kylebeep.legacyconnector.core.StoredMaps.game(storage, name);
        if (game == null) return; // it is made the game's when the game asks
        if (map.mcc$live != game) {
            if (!org.kylebeep.legacyconnector.core.StoredMaps.shared(storage, VERSION, number)) {
                // two maps with one number, in a world of an earlier build: the mod goes on with its own
                if (org.kylebeep.legacyconnector.core.LayerSavedData.has(storage, file(name), VERSION)) return;
                org.kylebeep.legacyconnector.core.StoredMaps.keepOther(storage, name, game);
            }
            org.kylebeep.legacyconnector.core.StoredMaps.set(storage, name, map.mcc$join());
        }
        org.kylebeep.legacyconnector.core.StoredMaps.share(storage, VERSION, number);
    }

    private WorldSavedData read(Class<? extends WorldSavedData> clazz, String dataIdentifier) {
        WorldSavedData known = known(dataIdentifier);
        if (known != null) return known;
        if (files != null) return ofHandler(clazz, dataIdentifier);
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOlder(storage, dataIdentifier, org.kylebeep.legacyconnector.compat.jdk.LegacyPrefixes.API_1122);
        org.kylebeep.legacyconnector.core.SavedDataFiles.adoptOriginal(storage, dataIdentifier);
        Adapter adapter = (Adapter) org.kylebeep.legacyconnector.core.LayerSavedData.load(storage, file(dataIdentifier), VERSION, tag -> Adapter.load(create(clazz, dataIdentifier), tag));
        if (adapter == null || adapter.legacy == null) return ofGame(clazz, dataIdentifier);
        if (!clazz.isInstance(adapter.legacy)) return null;
        joinRead(dataIdentifier, adapter.legacy);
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

    public void setData(String dataIdentifier, WorldSavedData data) {
        if (data == null) return;
        place(dataIdentifier, data);
        put(dataIdentifier, data);
    }

    private synchronized void put(String dataIdentifier, WorldSavedData data) {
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

    /** The counters of the original game's file are this version's from now on, not only from the first number a mod asks for. */
    public void mcc$countOn() {
        turns.one("idcounts", this::counts);
    }

    private IdCounts counts() {
        WorldSavedData counts = getOrLoadData(IdCounts.class, "idcounts");
        if (counts == null) {
            IdCounts fresh = new IdCounts("idcounts");
            org.kylebeep.legacyconnector.core.SavedDataFiles.originalCounts(storage).forEach((k, n) -> fresh.counts.put(k, n.shortValue()));
            if (!fresh.counts.isEmpty()) fresh.markDirty();
            counts = fresh;
            setData("idcounts", counts);
        }
        return (IdCounts) counts;
    }

    private int next(String key) {
        IdCounts own = counts();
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
