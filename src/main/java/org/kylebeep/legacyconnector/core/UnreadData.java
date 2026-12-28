package org.kylebeep.legacyconnector.core;

import java.util.HashMap;
import java.util.Set;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Saved data a mod's object failed to read. The old versions lost it with the next save: 1.7.10's Entity.readFromNBT caught the exception of an extended
 * property and saved its defaults later, and both versions dropped an entity or block entity whose loading failed. Here, on purpose, it is kept: written
 * again until the object holds something else than right after it had failed.
 *
 * <p>The same when writing fails: what the object read or wrote last is saved (every save tag is new, so it would be gone).</p>
 */
public final class UnreadData {
    /** What was to be read, and what the object wrote after it had failed: null when it could not, until the first time it can. */
    private static final class Failure {
        private Tag saved;
        private Tag now;
        /** Whether {@code saved} still is the whole tag it shares with others: which keys are its own shows the first time it can write. */
        private boolean whole;

        private Failure(Tag saved, Tag now) {
            this.saved = saved;
            this.now = now;
        }
    }

    /** In a shared tag: by its name, all there was to read for an object that could not save either, so that its keys are not known. */
    private static final String BESIDE = "LegacyConnectorUnread";

    private Map<Object, Failure> failures;
    /** What each object read or wrote last: a value for {@link #write}, its own keys for {@link #writeShared}. */
    private Map<Object, Tag> good;
    private Set<Object> reported;
    private Throwable swallowed;

    /** The exception of the last write that {@link #write} answered with kept data, once; null when there was none. */
    public Throwable takeFailure() {
        Throwable e = swallowed;
        swallowed = null;
        return e;
    }

    private void good(Object key, Tag tag) {
        if (good == null) good = new HashMap<>();
        if (tag == null) good.remove(key);
        else good.put(key, tag);
    }

    /** The data kept for an object whose writer threw; without any, the exception is the caller's. */
    private Tag kept(Object key, Throwable e) {
        Tag was = good == null ? null : good.get(key);
        if (was == null) {
            if (e instanceof Error error) throw error;
            throw (RuntimeException) e;
        }
        swallowed = e;
        if (reported == null) reported = new HashSet<>();
        if (reported.add(key)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").warn("{} could not write its data; what it saved last is kept", key, e);
        return was.copy();
    }

    /** Lets the object {@code key} read {@code saved}. Returns its exception, or null. */
    public Throwable read(Object key, Tag saved, Runnable read, Supplier<Tag> write) {
        Tag before = saved.copy(); // the object may take parts out of it before it fails
        try {
            read.run();
        } catch (RuntimeException | LinkageError e) {
            Tag now = null;
            try {
                now = write.get();
            } catch (RuntimeException | LinkageError ignored) {
                // it cannot save either
            }
            failed(key, before, now == null ? null : now.copy());
            return e;
        }
        if (failures != null) failures.remove(key);
        good(key, before);
        return null;
    }

    /** What to save for the object {@code key}. */
    public Tag write(Object key, Supplier<Tag> write) {
        Failure f = failures == null ? null : failures.get(key);
        if (f == null) {
            try {
                Tag now = write.get();
                good(key, now);
                return now;
            } catch (RuntimeException | LinkageError e) {
                return kept(key, e);
            }
        }
        Tag now;
        try {
            now = write.get();
        } catch (RuntimeException | LinkageError e) {
            return f.saved.copy();
        }
        if (f.now == null && now != null) f.now = now.copy();
        if (Objects.equals(now, f.now)) return f.saved.copy();
        failures.remove(key);
        good(key, now);
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/SavedData").warn("{} could not read its saved data and holds something new now, which replaces it", key);
        return now;
    }

    /** {@link #read} for an object that reads keys of its own from a tag it shares with others: those it writes are its own. */
    public Throwable readShared(Object key, CompoundTag tag, Consumer<CompoundTag> read, Consumer<CompoundTag> write) {
        String name = String.valueOf(key);
        if (org.kylebeep.legacyconnector.core.OldNbt.contains(tag.getCompoundOrEmpty(BESIDE), name, Tag.TAG_COMPOUND)) {
            // for this object only: what the others left out since is not theirs again
            CompoundTag with = tag.getCompoundOrEmpty(BESIDE).getCompoundOrEmpty(name).copy();
            for (String k : tag.keySet()) if (!k.equals(BESIDE)) with.put(k, tag.get(k).copy());
            tag = with;
        }
        try {
            read.accept(tag);
        } catch (RuntimeException | LinkageError e) {
            CompoundTag now = new CompoundTag();
            try {
                write.accept(now);
            } catch (RuntimeException | LinkageError ignored) {
                CompoundTag all = tag.copy(); // it cannot save either: which keys are its own is not known yet
                all.remove(BESIDE);
                failed(key, all, null);
                failures.get(key).whole = true;
                return e;
            }
            failed(key, own(tag, now), now.copy());
            return e;
        }
        if (failures != null) failures.remove(key);
        // which keys are its own: what it writes now, so that a writer that fails at the first save still keeps what was read
        CompoundTag now = new CompoundTag();
        try {
            write.accept(now);
        } catch (RuntimeException | LinkageError e) {
            now = new CompoundTag();
            if (tag.contains(name)) now.put(name, tag.get(name)); // it cannot save yet: most name their data after themselves
        }
        good(key, now.isEmpty() ? null : own(tag, now));
        return null;
    }

    /** The keys {@code now} has, with what {@code tag} holds there. */
    private static CompoundTag own(CompoundTag tag, CompoundTag now) {
        CompoundTag saved = now.copy();
        for (String k : now.keySet()) if (tag.contains(k)) saved.put(k, tag.get(k).copy());
        return saved;
    }

    /** The object {@code key} is loaded again from data that has nothing for it. */
    public void forget(Object key) {
        if (failures != null) failures.remove(key);
        if (good != null) good.remove(key);
    }

    /** {@link #write} for such an object, into the shared tag. */
    public void writeShared(Object key, CompoundTag tag, Consumer<CompoundTag> write) {
        Failure f = failures == null ? null : failures.get(key);
        if (f == null) {
            Set<String> before = new HashSet<>(tag.keySet());
            try {
                write.accept(tag);
            } catch (RuntimeException | LinkageError e) {
                for (String k : new ArrayList<>(tag.keySet())) if (!before.contains(k)) tag.remove(k); // half written
                CompoundTag was = (CompoundTag) kept(key, e);
                for (String k : was.keySet()) tag.put(k, was.get(k));
                return;
            }
            CompoundTag own = new CompoundTag();
            for (String k : tag.keySet()) if (!before.contains(k)) own.put(k, tag.get(k));
            good(key, own.isEmpty() ? null : own);
            return;
        }
        if (f.whole) {
            CompoundTag now = new CompoundTag();
            try {
                write.accept(now);
            } catch (RuntimeException | LinkageError e) {
                CompoundTag beside = tag.getCompoundOrEmpty(BESIDE);
                beside.put(String.valueOf(key), f.saved.copy());
                tag.put(BESIDE, beside);
                return;
            }
            f.saved = own((CompoundTag) f.saved, now);
            f.whole = false;
        }
        CompoundTag data = (CompoundTag) write(key, () -> {
            CompoundTag own = new CompoundTag();
            write.accept(own);
            return own;
        });
        for (String k : data.keySet()) tag.put(k, data.get(k));
    }

    private void failed(Object key, Tag saved, Tag now) {
        if (failures == null) failures = new HashMap<>();
        failures.put(key, new Failure(saved, now));
    }
}
