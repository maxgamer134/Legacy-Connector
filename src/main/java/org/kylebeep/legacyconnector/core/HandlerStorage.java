package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NumericTag;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.neoforged.neoforge.common.IOUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The files of a {@code MapStorage} a mod makes over a save handler of its own (1.7.10 and 1.12.2): the handler names a file for each saved data, which holds the
 * mod's fields under {@code data}, compressed; the counters are in the handler's {@code idcounts}, not compressed.
 */
public final class HandlerStorage {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SavedData");
    private static final String COUNTS = "idcounts";

    private final Function<String, File> files;
    /** The data whose last write failed. */
    private final java.util.Set<String> failing = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private Map<String, Short> counts;
    /** The file of the counters is there and is none of the old game's: it is another's, and stays as it is. */
    private boolean foreignCounts;

    /** @param files the handler's {@code getMapFileFromName}; null for a name it has no file for */
    public HandlerStorage(Function<String, File> files) {
        this.files = files;
    }

    /** The running server's own storage, when the handler's files (told by the one of its counters) are the ones in its data folder; else null. */
    public static DimensionDataStorage live(File counts) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        var overworld = server == null || counts == null ? null : server.overworld();
        if (overworld == null) return null;
        try {
            var folder = SavedDataFiles.folder(overworld.getDataStorage());
            File parent = counts.getParentFile();
            return folder != null && parent != null && parent.getCanonicalFile().equals(folder.toFile().getCanonicalFile()) ? overworld.getDataStorage() : null;
        } catch (IOException | IllegalAccessException e) {
            return null;
        }
    }

    public boolean has(String name) {
        File file = files.apply(name);
        return file != null && file.exists();
    }

    /** What the file of {@code name} holds for a mod of {@code version}. */
    public CompoundTag read(String name, String version) throws IOException {
        CompoundTag data = root(files.apply(name)).getCompound("data");
        if (!layered(data)) return data;
        return version.equals(data.getString(LayerSavedData.OWNER)) ? data.getCompound("data") : data.getCompound(LayerSavedData.OTHERS).getCompound(version);
    }

    /** Writes the file of {@code name} at once. One this layer's own storage wrote keeps the data of the other version's mods. */
    public void write(String name, String version, CompoundTag written) throws IOException {
        File file = files.apply(name);
        if (file == null) return;
        CompoundTag root = new CompoundTag();
        root.put("data", written);
        if (file.exists()) {
            try {
                CompoundTag there = root(file);
                CompoundTag data = there.getCompound("data");
                if (layered(data)) {
                    if (version.equals(data.getString(LayerSavedData.OWNER))) {
                        data.put("data", written);
                    } else {
                        CompoundTag others = data.getCompound(LayerSavedData.OTHERS);
                        others.put(version, written);
                        data.put(LayerSavedData.OTHERS, others);
                    }
                    root = there;
                }
            } catch (IOException e) {
                LOG.warn("Saved data in {} could not be read and is replaced", file, e);
            }
        }
        IOUtilities.writeNbtCompressed(root, file.toPath().toAbsolutePath());
        failing.remove(String.valueOf(name));
    }

    /** Whether this failed write is the first of {@code name} since one worked: a mod may save each tick. */
    public boolean firstFailure(String name) {
        return failing.add(String.valueOf(name));
    }

    private static CompoundTag root(File file) throws IOException {
        try {
            return NbtIo.readCompressed(file.toPath(), NbtAccounter.unlimitedHeap());
        } catch (RuntimeException e) {
            throw new IOException(e); // the game reports a broken tag so
        }
    }

    private static boolean layered(CompoundTag data) {
        return data.contains(LayerSavedData.OWNER) || data.contains(LayerSavedData.OTHERS);
    }

    /** The next number of the key, from 0 on, written at once. */
    public synchronized int nextId(String key) {
        File file = files.apply(COUNTS);
        if (counts == null) load(file);
        short id = (short) (counts.getOrDefault(key, (short) -1) + 1);
        counts.put(key, id);
        if (file == null || foreignCounts) return id;
        CompoundTag tag = new CompoundTag();
        counts.forEach(tag::putShort);
        try {
            IOUtilities.writeNbt(tag, file.toPath().toAbsolutePath());
        } catch (IOException e) {
            LOG.error("The counters in {} could not be written", file, e);
        }
        return id;
    }

    private void load(File file) {
        counts = new HashMap<>();
        if (file == null || !file.exists()) return;
        try {
            CompoundTag tag = NbtIo.read(file.toPath());
            if (tag != null) for (String key : tag.getAllKeys()) if (tag.get(key) instanceof NumericTag n) counts.put(key, n.getAsShort());
        } catch (IOException | RuntimeException e) {
            foreignCounts = true;
            LOG.warn("{} holds no counters of the old game; new ones are not written there", file, e);
        }
    }

    /**
     * Waits until the files a storage's {@code save} handed to the game's writing thread are written: the old games wrote them before {@code saveAllData}
     * returned, and mods read or copy them next. On the server's thread only, where the game itself waits for them too.
     */
    public static void written() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && !server.isSameThread()) return;
        try {
            IOUtilities.waitUntilIOWorkerComplete();
        } catch (RuntimeException e) {
            LOG.error("Saved data could not be written", e);
        }
    }
}
