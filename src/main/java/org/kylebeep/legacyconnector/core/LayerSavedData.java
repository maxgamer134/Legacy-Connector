package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One file of legacy saved data. A mod installed for two Minecraft versions names its data the same in both, and the level keeps one object per name:
 * each layer (1.7.10, 1.12.2) has a part of its own here. The file stays as it was for a name only one layer uses ({@code data} holds the mod's data);
 * {@code data} belongs to the layer {@link #OWNER} names, in files written before that name was kept to the first layer that asks. The other layer's
 * part is under {@link #OTHERS}. When no mod of the owner's layer is installed any more, {@code data} goes to the layer that asks: the player replaced
 * the mod by its build for the other version. Parts nobody asked for are written back as they were read.
 *
 * <p>A mod's data that cannot be read is copied aside before anything replaces it, and a mod whose {@code writeToNBT} throws keeps what it wrote last
 * (1.7.10 and 1.12.2 caught that; here it would stop the game's whole save).</p>
 */
public final class LayerSavedData extends SavedData {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SavedData");
    static final String OWNER = "legacyconnector_layer";
    static final String OTHERS = "legacyconnector_layers";
    /** Whether mods of a layer are installed (replaced by tests). */
    static Predicate<String> installed = LegacyMods::hasFamily;

    /** A layer's live saved data object. */
    public interface Part {
        CompoundTag write();

        boolean dirty();

        /** The mod's object, for reports. */
        default Object source() {
            return this;
        }
    }

    /** By storage and file: whether something may replace a file that could not be read (there is a copy of it). */
    private static final Map<DimensionDataStorage, Map<String, Boolean>> UNREADABLE = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static void unreadable(DimensionDataStorage storage, String file) {
        // asked once: mods ask for data that was never saved every tick
        UNREADABLE.computeIfAbsent(storage, s -> new java.util.concurrent.ConcurrentHashMap<>()).computeIfAbsent(file, f -> SavedDataFiles.keepCopy(storage, f));
    }

    private static boolean refused(DimensionDataStorage storage, String file) {
        Map<String, Boolean> of = UNREADABLE.get(storage);
        return of != null && Boolean.FALSE.equals(of.get(file));
    }

    /** By storage: the files looked at for the original game's format. */
    private static final Map<DimensionDataStorage, java.util.Set<String>> LOOKED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * The games up to 1.12.2 kept a mod's fields directly under {@code data}, where {@link DimensionDataStorage} hands this class what is under {@code data}:
     * read as this class's own format, a file of a world from the original game would look empty, and the mod's new data would replace it. Such a file is
     * told by having no {@code DataVersion}, and is put into the cache before the storage reads it.
     */
    private static void original(DimensionDataStorage storage, String file) {
        if (!LOOKED.computeIfAbsent(storage, s -> java.util.concurrent.ConcurrentHashMap.newKeySet()).add(file)) return;
        CompoundTag fields = SavedDataFiles.originalData(storage, file);
        if (fields == null) return;
        CompoundTag wrapped = new CompoundTag();
        wrapped.put("data", fields);
        storage.set(file, new LayerSavedData(wrapped));
    }

    private final Map<String, Part> parts = new HashMap<>();
    private final CompoundTag others;
    private CompoundTag data;
    private String owner;
    /** Whether the file is behind because its last write failed. */
    private volatile boolean behind;
    private long turns;
    private final Object file = new Object();
    private long written;

    private LayerSavedData(CompoundTag saved) {
        data = saved.contains("data", 10) ? saved.getCompound("data") : null;
        owner = saved.contains(OWNER, 8) ? saved.getString(OWNER) : null;
        others = saved.getCompound(OTHERS);
    }

    private static LayerSavedData open(DimensionDataStorage storage, String file) {
        SavedData found;
        synchronized (storage) { // its map takes one thread at a time; no mod's code runs in here
            original(storage, file);
            found = storage.get(new Factory<SavedData>(() -> new LayerSavedData(new CompoundTag()), (tag, registries) -> new LayerSavedData(tag), null), file);
        }
        if (found == null || found instanceof LayerSavedData) return (LayerSavedData) found;
        throw new IllegalStateException("the name is used by " + found.getClass().getName());
    }

    /** The data of {@code file}, made empty when there is none. */
    private static LayerSavedData openOrCreate(DimensionDataStorage storage, String file) {
        synchronized (storage) {
            LayerSavedData all = open(storage, file);
            if (all == null) storage.set(file, all = new LayerSavedData(new CompoundTag()));
            return all;
        }
    }

    /** The part of {@code version} in {@code file}, read with {@code read} the first time; null when that layer saved none or it cannot be read. */
    public static Part load(DimensionDataStorage storage, String file, String version, Function<CompoundTag, ? extends Part> read) {
        try {
            LayerSavedData all = open(storage, file);
            if (all == null) {
                unreadable(storage, file); // no file, or one the game cannot read
                return null;
            }
            Part part = all.part(version, read);
            if (part == null && all.holds(version)) unreadable(storage, file);
            return part;
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Cannot load legacy saved data {} of {}", file, version, e);
            unreadable(storage, file);
            return null;
        }
    }

    /** What {@code version} has in {@code file}, as it is now, or null. Nobody's data becomes that layer's by asking, and no object of a mod is made. */
    public static CompoundTag peek(DimensionDataStorage storage, String file, String version) {
        LayerSavedData all;
        try {
            all = open(storage, file);
        } catch (RuntimeException | LinkageError e) {
            return null; // told where the mod asks for it
        }
        if (all == null) return null;
        Part live;
        synchronized (all) {
            live = all.parts.get(version);
            if (live == null) return all.readable(version);
        }
        boolean dirty = live.dirty();
        CompoundTag written = NbtSaveGuard.attempt(live::write, live.source(), null, "saved data");
        if (dirty) all.setDirty(); // writing took the mod's mark away
        return written;
    }

    /** Whether {@code version} has data in {@code file}. */
    public static boolean has(DimensionDataStorage storage, String file, String version) {
        LayerSavedData all;
        try {
            all = open(storage, file);
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
        if (all == null) return false;
        synchronized (all) {
            return all.parts.containsKey(version) || all.readable(version) != null;
        }
    }

    private CompoundTag readable(String version) {
        if (version.equals(owner)) return data;
        if (others.contains(version, 10)) return others.getCompound(version);
        return owner == null || !parts.containsKey(owner) && !installed.test(owner) ? data : null;
    }

    /** Makes {@code part} the data of {@code version} in {@code file}. */
    public static void set(DimensionDataStorage storage, String file, String version, Part part) {
        if (refused(storage, file)) return;
        LayerSavedData all;
        try {
            all = openOrCreate(storage, file);
        } catch (IllegalStateException e) {
            LOG.warn("Legacy saved data {} of {} is not saved: {}", file, version, e.getMessage());
            return;
        }
        all.put(version, part);
    }

    /**
     * Writes {@code file} now with {@code written} as the data of {@code version}, whether anything is marked changed or not (what the legacy
     * {@code MapStorage.saveData} did). The live object of that layer, if there is one, stays as it is, its dirty mark too; no other file is written.
     */
    public static void write(DimensionDataStorage storage, String file, String version, CompoundTag written) throws IllegalAccessException {
        if (refused(storage, file)) return;
        LayerSavedData all = openOrCreate(storage, file);
        all.write(version, written, SavedDataFiles.folder(storage).resolve(file + ".dat").toFile());
    }

    private synchronized void write(String version, CompoundTag written, java.io.File target) {
        Part live = parts.remove(version); // its own write() would clear its dirty mark
        try {
            if (owner == null) own(version);
            if (version.equals(owner)) data = written;
            else others.put(version, written);
            setDirty();
            save(target, net.minecraft.core.RegistryAccess.EMPTY); // save(tag, registries) above does not use them
        } finally {
            if (live != null) parts.put(version, live);
        }
    }

    /** The mod reads its data without this object's monitor: it may wait for a chunk. What became the data meanwhile stays it. */
    private Part part(String version, Function<CompoundTag, ? extends Part> read) {
        CompoundTag saved;
        synchronized (this) {
            Part live = parts.get(version);
            if (live != null) return live;
            saved = saved(version);
        }
        Part part = saved == null ? null : read.apply(saved);
        if (part == null) return null;
        synchronized (this) {
            Part meanwhile = parts.putIfAbsent(version, part);
            return meanwhile != null ? meanwhile : part;
        }
    }

    private synchronized boolean holds(String version) {
        return version.equals(owner) ? data != null : others.contains(version, 10);
    }

    private CompoundTag saved(String version) {
        if (version.equals(owner)) return data;
        if (others.contains(version, 10)) return others.getCompound(version);
        if (data == null || owner != null && (parts.containsKey(owner) || installed.test(owner))) return null;
        own(version);
        return data;
    }

    private void own(String version) {
        owner = version;
        setDirty(); // the next start must not depend on which layer asks first
    }

    private synchronized void put(String version, Part part) {
        if (owner == null) own(version);
        parts.put(version, part);
    }

    @Override
    public synchronized CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        parts.forEach((version, part) -> {
            CompoundTag written = NbtSaveGuard.attempt(part::write, part.source(), null, "saved data");
            if (written == null) { // the last data stays, and the next save asks again
                setDirty();
                return;
            }
            if (version.equals(owner)) data = written;
            else others.put(version, written);
        });
        if (data != null) tag.put("data", data);
        if (owner != null) tag.putString(OWNER, owner);
        if (!others.isEmpty()) tag.put(OTHERS, others.copy()); // written on another thread
        return tag;
    }

    /**
     * As the game's, but a file that could not be written is written again with the next save; the game takes the change for saved. The turn, the mark and
     * the picture are taken in one step: a save of another thread in between would make the newer picture the one that is dropped.
     */
    @Override
    public synchronized void save(java.io.File target, HolderLookup.Provider registries) {
        if (!isDirty()) return;
        long turn = ++turns;
        setDirty(false);
        CompoundTag root = new CompoundTag();
        root.put("data", save(new CompoundTag(), registries));
        net.minecraft.nbt.NbtUtils.addCurrentDataVersion(root);
        CompoundTag copied = root.copy(); // what the mods go on changing is not what the other thread writes
        net.neoforged.neoforge.common.IOUtilities.withIOWorker(() -> store(target, copied, turn));
    }

    private void store(java.io.File target, CompoundTag root, long turn) {
        synchronized (file) {
            if (turn < written) return; // a later save was faster
            written = turn;
            try {
                net.neoforged.neoforge.common.IOUtilities.writeNbtCompressed(root, target.toPath());
                behind = false;
            } catch (java.io.IOException | RuntimeException e) {
                if (!behind) LOG.error("Legacy saved data could not be written to {}; each save tries again", target, e);
                behind = true;
            }
        }
    }

    @Override
    public synchronized boolean isDirty() {
        if (behind || super.isDirty()) return true;
        for (Part part : parts.values()) if (part.dirty()) return true;
        return false;
    }
}
