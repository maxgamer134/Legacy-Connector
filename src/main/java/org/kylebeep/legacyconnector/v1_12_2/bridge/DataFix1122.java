package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer;
import legacyconnector.v1_12_2.net.minecraft.util.datafix.FixTypes;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.kylebeep.legacyconnector.core.original.OriginalIds;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Where mods' data fixes meet saved data. Called from chunk threads, as the original's were. Nothing here changes the compound it is given, and
 * nothing here throws: what cannot be fixed is handed back as it was.
 */
public final class DataFix1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/DataFix");
    private static final AtomicInteger FAILURES = new AtomicInteger();
    private static final String VERSIONS = CompoundDataFixer.VERSIONS;
    /** The hosts in the world whose data a mod's fix threw on, and the version it has for that mod: written with it until the fix can run. */
    private static final java.util.concurrent.ConcurrentMap<Object, CompoundTag> HELD = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private DataFix1122() {}

    /**
     * The layer's own save of the tile entity or entity {@code host}: writes the versions its data has, also while no mod has a fix (as Forge did), for
     * data without them is taken for current when a later version of a mod brings its first fix. A mod whose fix threw keeps the version from before it.
     */
    public static void stamp(CompoundTag saved, Object host) {
        stamp(CompoundDataFixer.INSTANCE, saved, host);
    }

    static void stamp(CompoundDataFixer fixer, CompoundTag saved, Object host) {
        fixer.writeVersionData(new NBTTagCompound(saved));
        hold(saved, host == null ? null : HELD.get(host));
    }

    /** {@code host} holds other data now. */
    public static void forget(Object host) {
        HELD.remove(host);
    }

    private static void remember(Object host, CompoundTag held) {
        if (host == null) return;
        if (held == null || held.isEmpty()) HELD.remove(host);
        else HELD.put(host, held);
    }

    /** The versions of {@link CompoundDataFixer#HELD} instead of the current ones; -1 is no entry, as Forge read it. */
    private static void hold(CompoundTag saved, CompoundTag held) {
        if (held == null || held.isEmpty()) return;
        CompoundTag versions = saved.getCompound(VERSIONS).copy();
        for (String mod : held.getAllKeys()) {
            if (held.getInt(mod) < 0) versions.remove(mod);
            else versions.putInt(mod, held.getInt(mod));
        }
        saved.put(VERSIONS, versions);
    }

    /** Takes the note of the fixes that threw out of data the fixer has handed back; null without one. */
    private static CompoundTag takeHeld(CompoundTag data) {
        if (!data.contains(CompoundDataFixer.HELD, Tag.TAG_COMPOUND)) return null;
        CompoundTag held = data.getCompound(CompoundDataFixer.HELD);
        data.remove(CompoundDataFixer.HELD);
        return held;
    }

    /** The saved form of a host made from a chunk that has been through {@link #original}. */
    static void fixed(CompoundTag hosted) {
        fixed(CompoundDataFixer.INSTANCE, hosted);
    }

    static void fixed(CompoundDataFixer fixer, CompoundTag hosted) {
        CompoundTag held = takeHeld(hosted);
        if (held == null && hosted.contains("legacy", Tag.TAG_COMPOUND)) held = takeHeld(hosted.getCompound("legacy"));
        stamp(fixer, hosted, null);
        hold(hosted, held);
    }

    /**
     * A tile entity or entity of {@code chunk} that is kept because it has no host here: it has the versions of the mods that are here, whose fixes have
     * run, and for the others, its own mod mostly, the one the chunk was saved with.
     */
    public static void setAside(CompoundTag kept, CompoundTag chunk) {
        setAside(CompoundDataFixer.INSTANCE, kept, chunk);
    }

    static void setAside(CompoundDataFixer fixer, CompoundTag kept, CompoundTag chunk) {
        CompoundTag held = takeHeld(kept), versions = chunk.getCompound(VERSIONS).copy();
        if (fixer.mcc$active()) {
            stamp(fixer, kept);
            versions.merge(kept.getCompound(VERSIONS));
        }
        if (versions.isEmpty()) return; // never had any: every fix is still to run
        kept.put(VERSIONS, versions);
        hold(kept, held);
    }

    /** What else Forge wrote the versions into (a player, a chunk): nothing reads them there, so it is done for mods with fixes only. */
    public static void stamp(CompoundTag saved) {
        stamp(CompoundDataFixer.INSTANCE, saved);
    }

    static void stamp(CompoundDataFixer fixer, CompoundTag saved) {
        if (fixer.mcc$active()) fixer.writeVersionData(new NBTTagCompound(saved));
    }

    /**
     * A host made from original data that was set aside: it has the versions recorded with that data. Without any, no fix has run over it yet, which an
     * empty record says (no record at all would mean current).
     */
    static void asOf(CompoundTag hosted, CompoundTag kept) {
        hosted.put(VERSIONS, kept.getCompound(VERSIONS).copy());
        hosted.getCompound("legacy").remove(VERSIONS);
    }

    /**
     * {@code level.dat} as it is about to be written: Forge's place is {@code Data}. Only one the modern game made is stamped: an original world's
     * that is only renamed keeps the versions its data was written with.
     */
    public static void stampLevel(CompoundTag root) {
        stampLevel(CompoundDataFixer.INSTANCE, root);
    }

    static void stampLevel(CompoundDataFixer fixer, CompoundTag root) {
        if (!fixer.mcc$active() || !root.contains("Data", Tag.TAG_COMPOUND)) return;
        CompoundTag data = root.getCompound("Data");
        if (data.getInt("DataVersion") > OriginalIds.LAST_VERSION) stamp(fixer, data);
    }

    /** A chunk, player or level data of the original game, before anything is taken out of it. Its own versions count; without them every fix runs. */
    public static CompoundTag original(FixTypes type, CompoundTag old) {
        return original(CompoundDataFixer.INSTANCE, type, old);
    }

    static CompoundTag original(CompoundDataFixer fixer, FixTypes type, CompoundTag old) {
        if (!fixer.mcc$active()) return old;
        return run(fixer, type, old);
    }

    /** A tile entity's data as the layer saved it under {@code holder}, about to be read into {@code host}. */
    public static CompoundTag tile(CompoundTag legacy, CompoundTag holder, Object host) {
        return tile(CompoundDataFixer.INSTANCE, legacy, holder, TileEntityBridge1122::known, host);
    }

    static CompoundTag tile(CompoundDataFixer fixer, CompoundTag legacy, CompoundTag holder, Predicate<String> registered) {
        return tile(fixer, legacy, holder, registered, null);
    }

    /**
     * With versions: as the original. Without them (saved before the layer stamped) the data is current unless its id is one no mod registers any
     * more: running all fixes over current data is not safe (some move item damage into a tag and would reset it on a second run). Then only a
     * tile entity fix that gives it another id is taken, and nothing inside it is touched.
     */
    static CompoundTag tile(CompoundDataFixer fixer, CompoundTag legacy, CompoundTag holder, Predicate<String> registered, Object host) {
        remember(host, null);
        if (!fixer.mcc$active() || OriginalIds.untold()) return legacy;
        if (holder.contains(VERSIONS, Tag.TAG_COMPOUND)) return versioned(fixer, FixTypes.BLOCK_ENTITY, legacy, legacy, holder, host);
        fixer.mcc$skippedUnstamped();
        try {
            String id = legacy.getString("id");
            if (id.isEmpty() || registered.test(id)) return legacy;
            return fixer.mcc$renamed(FixTypes.BLOCK_ENTITY, new NBTTagCompound(legacy)).mcc$modern();
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            failed(FixTypes.BLOCK_ENTITY, e);
            return legacy;
        }
    }

    /** A hosted entity's keys, as its reader is about to get them. */
    public static CompoundTag entity(CompoundTag saved, Entity legacy) {
        CompoundDataFixer fixer = CompoundDataFixer.INSTANCE;
        if (!fixer.mcc$active() || OriginalIds.untold()) return saved;
        try {
            var key = EntityList.getKey(legacy.getClass());
            return entity(fixer, saved, key == null ? null : key.toString(), legacy);
        } catch (RuntimeException | LinkageError e) {
            failed(FixTypes.ENTITY, e);
            return saved;
        }
    }

    /** Entities saved without versions are left: their id is the current one, the host was chosen by it. */
    static CompoundTag entity(CompoundDataFixer fixer, CompoundTag saved, String legacyId) {
        return entity(fixer, saved, legacyId, null);
    }

    static CompoundTag entity(CompoundDataFixer fixer, CompoundTag saved, String legacyId, Object host) {
        remember(host, null);
        if (!fixer.mcc$active() || OriginalIds.untold()) return saved;
        if (!saved.contains(VERSIONS, Tag.TAG_COMPOUND)) {
            fixer.mcc$skippedUnstamped();
            return saved;
        }
        if (legacyId == null) return saved;
        CompoundTag in = saved.copy();
        in.putString("id", legacyId);
        CompoundTag out = versioned(fixer, FixTypes.ENTITY, in, saved, saved, host);
        if (out == saved) return saved;
        // the id is the modern save's own; the host was chosen by it
        if (saved.contains("id")) out.put("id", saved.get("id").copy());
        else out.remove("id");
        return out;
    }

    /**
     * {@code data} fixed as of {@code holder}'s versions, with the two version keys as {@code data} had them; {@code unchanged} when there is
     * nothing to do or it failed. The fixes that threw are remembered for {@code host}'s next save.
     */
    private static CompoundTag versioned(CompoundDataFixer fixer, FixTypes type, CompoundTag data, CompoundTag unchanged, CompoundTag holder, Object host) {
        try {
            if (!fixer.mcc$outdated(new NBTTagCompound(holder))) return unchanged;
            CompoundTag in = data.copy();
            Tag hadVersion = in.get("DataVersion"), hadForge = in.get(VERSIONS);
            in.putInt("DataVersion", DataFixer.VERSION); // vanilla's part is the layer's own
            in.put(VERSIONS, holder.getCompound(VERSIONS).copy());
            CompoundTag out = run(fixer, type, in);
            if (out == in) return unchanged; // it failed, or there was no fix and no walker
            remember(host, takeHeld(out));
            restore(out, "DataVersion", hadVersion);
            restore(out, VERSIONS, hadForge);
            return out;
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            failed(type, e);
            return unchanged;
        }
    }

    private static void restore(CompoundTag tag, String key, Tag had) {
        if (had == null) tag.remove(key);
        else tag.put(key, had);
    }

    /** Each fix that throws is dealt with by the fixer; this is for what goes wrong around them. */
    private static CompoundTag run(CompoundDataFixer fixer, FixTypes type, CompoundTag data) {
        try {
            return fixer.process(type, new NBTTagCompound(data)).mcc$modern();
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            failed(type, e);
            return data;
        }
    }

    private static void failed(FixTypes type, Throwable e) {
        if (FAILURES.incrementAndGet() <= 20) LOG.error("Mods' data fixes could not be run on {} data; it is left as it was", type, e);
    }
}
