package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.datasync.EntityDataManager;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.LoggerFactory;

/**
 * The legacy {@link EntityDataManager} of a hosted entity travels to clients inside one modern synced value (a compound holding the
 * legacy wire form of every entry), so mod entities' renderers on the client see the values their server side sets.
 */
final class DataSync1122 {
    private DataSync1122() {}

    private static final java.util.Set<Class<?>> FAILED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** All entries of the legacy data manager, or null when it has none or cannot be written. */
    static CompoundTag encode(Entity legacy) {
        EntityDataManager dm = legacy.getDataManager();
        return dm == null || dm.isEmpty() ? null : encode(legacy, dm, dm.mcc$revisions());
    }

    private static CompoundTag encode(Entity legacy, EntityDataManager dm, int[] revisions) {
        var raw = io.netty.buffer.Unpooled.buffer();
        try {
            dm.writeEntries(new PacketBuffer(raw));
            byte[] bytes = new byte[raw.readableBytes()];
            raw.readBytes(bytes);
            CompoundTag tag = new CompoundTag();
            tag.putByteArray("d", bytes);
            tag.putIntArray("r", revisions);
            return tag;
        } catch (Exception | LinkageError e) {
            if (FAILED.add(legacy.getClass())) {
                LoggerFactory.getLogger("LegacyConnector/Entities").warn("Cannot send the data of {} to clients: {}", legacy.getClass().getName(), e.toString());
            }
            return null;
        } finally {
            raw.release();
        }
    }

    /** Server, every tick: the encoded entries when the legacy data changed since the last call (else null). */
    static CompoundTag changed(Entity legacy) {
        EntityDataManager dm = legacy.getDataManager();
        if (dm == null || !dm.isDirty()) return null;
        return dm.isEmpty() ? null : encode(legacy, dm, dm.mcc$markSent());
    }

    /** Client: applies the values received from the server that changed there and tells the legacy entity about them. */
    static void apply(Entity legacy, CompoundTag tag) {
        if (tag == null || !tag.contains("d")) return;
        EntityDataManager dm = legacy.getDataManager();
        if (dm == null) return;
        var raw = io.netty.buffer.Unpooled.wrappedBuffer(tag.getByteArray("d").orElseGet(() -> new byte[0]));
        try {
            var entries = EntityDataManager.readEntries(new PacketBuffer(raw));
            if (entries == null) return;
            // every value travels (a client that starts tracking needs them all); as in 1.12 only those the server changed are set and announced
            var fresh = dm.mcc$changedSince(tag.contains("r") ? tag.getIntArray("r").orElseGet(() -> new int[0]) : null);
            if (fresh != null) entries.removeIf(e -> !fresh.contains(e.getKey().getId()));
            dm.setEntryValues(entries);
            for (var e : entries) {
                try {
                    legacy.notifyDataManagerChange(e.getKey());
                    int old = e.getKey().getId() - legacyconnector.v1_12_2.net.minecraft.entity.DataWatcher.BASE;
                    if (old >= 0) legacy.onDataWatcherUpdate(old);
                } catch (RuntimeException | LinkageError ex) {
                    // a mod reacting to a value it cannot handle yet
                }
            }
            var watcher = legacy.mcc$dataWatcher;
            if (watcher != null && !entries.isEmpty()) watcher.mcc$received();
        } catch (Exception | LinkageError e) {
            if (FAILED.add(legacy.getClass())) {
                LoggerFactory.getLogger("LegacyConnector/Entities").warn("Cannot read the data of {} from the server: {}", legacy.getClass().getName(), e.toString());
            }
        } finally {
            raw.release();
        }
    }
}
