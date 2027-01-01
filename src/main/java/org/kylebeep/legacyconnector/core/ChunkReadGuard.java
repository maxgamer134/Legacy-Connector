package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.kylebeep.legacyconnector.api.internal.InPlaceMods;
import org.kylebeep.legacyconnector.core.problems.LegacyProblems;
import org.kylebeep.legacyconnector.v1_20_1.migrate.EventBuses1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ModOwners1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A hosted mod's listener that throws while a chunk is read from the disk. The game, like Minecraft 1.20.1 before it, takes the whole chunk for unreadable
 * then, makes the land there anew and saves it over what was built (an {@code Error} stops the server). The chunk itself was read already when the event
 * comes, so it is used, and the listeners after the one that threw are asked all the same. Up to 1.12.2 the exception stopped the server, and the save stayed
 * as it was; hosted, such a mod would start empty and write that over its data. A modern mod's exception would cost the land as well, so it is treated
 * alike, after the bus's own handler had it; its {@code Error} stays the server's end, which loses nothing.
 *
 * <p>So the data of the mod that failed is written again in place of its empty start, until it has something new there. The old data is set aside under
 * {@link #ASIDE} then and stays in the save. Its data is what its listener asked for, and what it writes itself. Of a chunk whose mods all read well, and of
 * what another mod asked for, nothing is kept: that mod may have taken its last thing away. What both asked for, or nobody asked for, and nobody writes again (a second entry
 * the failed mod did not come to) is set aside as well: it is not lost, and does not come back to the game by itself.
 *
 * <p>What goes wrong in the guard itself is told in the log and costs no chunk either ({@link #safely}): every listener is asked then, and the chunk is saved
 * as the game saves it.
 */
public final class ChunkReadGuard {
    /** A hosted version's event of a chunk that is read, or written. */
    public interface Reads {}

    public interface Writes {}

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SavedData");
    static final String ASIDE = "legacyconnector:unread_chunk_data";

    /** What was saved, and what the failed mod wrote in the first save since ({@code asked}: there was one; null: nothing). */
    private static final class Kept {
        private final Tag saved;
        private Tag now;
        private boolean asked;
        private Claim claim = Claim.NONE;

        private Kept(Tag saved) {
            this.saved = saved;
        }
    }

    /** Whose saved data is: {@code MAYBE} when the listener that broke off asks for several mods, as a library's does, or another one asked for it too. */
    private enum Claim { NONE, MAYBE, FAILED }

    private static final class OfChunk {
        private final Set<String> failed = new HashSet<>();
        private final Map<String, Kept> kept = new HashMap<>();
        private CompoundTag aside;
        /** The chunk as it is now: an unfinished one becomes another object when it is finished. Once it is gone, so is the need for this. */
        private WeakReference<ChunkAccess> chunk;
    }

    /** The event of a chunk that is read, and what the listener whose turn it is has asked the data for. */
    private static final class Reading {
        private final Object level;
        private final ChunkAccess chunk;
        private Map<String, Tag> saved = Map.of();
        private final Set<String> asked = ConcurrentHashMap.newKeySet();
        /** What listeners asked for that read well. */
        private final Set<String> others = new HashSet<>();
        private volatile boolean over;

        private Reading(Object level, ChunkAccess chunk) {
            this.level = level;
            this.chunk = chunk;
        }

        private void next() {
            others.addAll(asked);
            asked.clear();
        }
    }

    /** The entries of the event's data, which tell what is asked for. */
    private static final class Entries extends HashMap<String, Tag> {
        private final transient Reading reading;
        private final String in;

        private Entries(Map<String, Tag> entries, Reading reading, String in) {
            super(entries);
            this.reading = reading;
            this.in = in;
        }

        private void asked(Object key) {
            if (reading != null && !reading.over && reading.saved.containsKey(in + key)) reading.asked.add(in + key);
        }

        @Override
        public Tag get(Object key) {
            asked(key);
            return super.get(key);
        }

        @Override
        public boolean containsKey(Object key) {
            asked(key);
            return super.containsKey(key);
        }

        @Override
        public Tag remove(Object key) {
            asked(key);
            return super.remove(key);
        }
    }

    private static final class Watched extends CompoundTag {
        private Watched(Map<String, Tag> entries) {
            super(entries);
        }

        /** {@code root} with the same entries; what a listener puts into it or takes out is seen by the next one, as ever. */
        private static CompoundTag of(CompoundTag root, Reading reading) {
            Entries entries = new Entries(root.tags, reading, "");
            if (root.tags.get(ChunkLevelTag.LEVEL) instanceof CompoundTag level) {
                entries.put(ChunkLevelTag.LEVEL, new Watched(new Entries(level.tags, reading, ChunkLevelTag.LEVEL + '/')));
            }
            return new Watched(entries);
        }
    }

    private static final class Saving {
        private final OfChunk chunk;
        private final ChunkDataEvent.Save event;
        private final CompoundTag root;
        private final Set<String> written = new HashSet<>();
        private Map<String, Tag> seen = Map.of();
        private String mod;

        private Saving(OfChunk chunk, ChunkDataEvent.Save event) {
            this.chunk = chunk;
            this.event = event;
            this.root = event.getData();
        }
    }

    /** Who broke off; {@code own}: in a listener of its own. */
    private record Who(String mod, boolean own) {}

    /** The chunks a mod failed in, by level and place. */
    private static final Map<Object, Map<Long, OfChunk>> KEPT = new MapMaker().weakKeys().makeMap();
    private static int sweepAt = 256;
    private static final Map<String, AtomicLong> FAILURES = new ConcurrentHashMap<>();
    /** Who threw in a listener: the JVM leaves the stack out of an exception it has thrown often. */
    private static final Map<String, Who> THREW = new ConcurrentHashMap<>();
    private static final ThreadLocal<Reading> READING = new ThreadLocal<>();
    private static final ThreadLocal<Saving> SAVING = new ThreadLocal<>();
    /** The mods whose old data was set aside since the start of the game. */
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
    private static volatile boolean listening;

    private static final Map<String, AtomicLong> BROKE = new ConcurrentHashMap<>();

    private ChunkReadGuard() {}

    /** The guard's own work: what goes wrong in it must not cost the chunk it is there for. False: it went wrong. */
    private static boolean safely(String when, Runnable work) {
        try {
            work.run();
            return true;
        } catch (Throwable t) {
            if (mustGoOn(t)) throw t;
            wentWrong(when, t);
            return false;
        }
    }

    private static void wentWrong(String when, Throwable t) {
        long n = BROKE.computeIfAbsent(when + ' ' + t.getClass().getName(), k -> new AtomicLong()).incrementAndGet();
        if (n == 1) LOG.error("The guard of the chunks' saved data failed {}; the chunk is used and saved as the game does it, without what a mod could not read (logged once, counted after)", when, t);
        else if (Long.bitCount(n) == 1) LOG.warn("The guard of the chunks' saved data failed {} {} times ({})", when, n, t.toString());
    }

    private static synchronized OfChunk find(Object level, ChunkAccess chunk) {
        Map<Long, OfChunk> there = level == null ? null : KEPT.get(level);
        OfChunk found = there == null ? null : there.get(chunk.getPos().toLong());
        if (found != null) found.chunk = new WeakReference<>(chunk);
        return found;
    }

    private static synchronized OfChunk make(Object level, ChunkAccess chunk) {
        OfChunk found = find(level, chunk);
        if (found != null) return found;
        int all = 0;
        for (Map<Long, OfChunk> there : KEPT.values()) all += there.size();
        if (all >= sweepAt) { // chunks that went out of the world, whose data is in the save
            all = 0;
            for (Map<Long, OfChunk> there : KEPT.values()) {
                there.values().removeIf(c -> c.chunk.get() == null);
                all += there.size();
            }
            sweepAt = Math.max(256, all * 2);
        }
        OfChunk made = new OfChunk();
        made.chunk = new WeakReference<>(chunk);
        KEPT.computeIfAbsent(level, k -> new HashMap<>()).put(chunk.getPos().toLong(), made);
        return made;
    }

    private static synchronized void forget(Object level, ChunkAccess chunk) {
        Map<Long, OfChunk> there = KEPT.get(level);
        if (there != null) there.remove(chunk.getPos().toLong());
    }

    /** Posts the event of a chunk that was read, as the bus does. */
    public static void post(IEventBus bus, ChunkDataEvent.Load event) {
        Level[] level = {null};
        safely("before a chunk was read", () -> level[0] = UnfinishedChunks.level(event));
        post(bus, event, level[0], module -> InPlaceMods.versionOfNamespace(module).isPresent());
    }

    static void post(IEventBus bus, ChunkDataEvent.Load event, Level in, Predicate<String> hosted) {
        Object level = in != null ? in : ChunkReadGuard.class; // without one there is no save to write to
        Reading reading = new Reading(level, event.getChunk()), before = READING.get();
        ChunkDataEvent.Load[] watched = {event};
        safely("before a chunk was read", () -> {
            CompoundTag data = event.getData();
            if (!KEPT.isEmpty()) forget(level, event.getChunk()); // it is read anew, and with it what was kept
            if (data.get(ASIDE) instanceof CompoundTag aside && !aside.isEmpty()) {
                make(level, event.getChunk()).aside = aside.copy();
                listen();
            }
            Map<String, Tag> saved = ofMods(data);
            saved.replaceAll((key, tag) -> tag.copy()); // now: a listener may take its part out, or change it, before it fails
            reading.saved = saved;
            if (!saved.isEmpty()) watched[0] = new ChunkDataEvent.Load(event.getChunk(), Watched.of(data, reading), event.getType());
        });
        boolean[] begun = {false};
        READING.set(reading);
        try {
            // the bus's own list: the same listeners in the same order, each with the bus's own rule about cancelled events
            EventBuses1201.post(bus, watched[0], (listener, e) -> {
                begun[0] = true;
                try {
                    listener.invoke(e);
                } catch (Throwable t) {
                    if (!broke(listener, t, hosted)) throw t;
                }
                reading.next();
            });
        } catch (Throwable t) {
            if (begun[0] || mustGoOn(t)) throw t;
            wentWrong("when it asked the mods", t); // none of them was asked yet: it is the guard's way to the bus
            bus.post(event);
        } finally {
            reading.over = true;
            if (before == null) READING.remove();
            else READING.set(before);
            safely("after a chunk was read", () -> sort(reading));
        }
    }

    /** A listener threw. False: that goes on, as the bus has it. */
    private static boolean broke(Object listener, Throwable t, Predicate<String> hosted) {
        if (mustGoOn(t)) return false;
        boolean[] held = {t instanceof Exception};
        safely("when a mod could not read its data", () -> {
            String name = listener.toString();
            Who who = who(t, hosted);
            if (who != null) THREW.put(name, who);
            else if (t.getStackTrace().length == 0) who = THREW.get(name);
            if (who == null && t instanceof Exception) who = new Who(modern(t, name), true);
            held[0] = who != null && who.mod.isEmpty() && failed(who.mod, who.own, t);
        });
        return held[0];
    }

    /** What other listeners asked for is not the failed mod's alone. */
    private static void sort(Reading reading) {
        OfChunk kept = KEPT.isEmpty() ? null : find(reading.level, reading.chunk);
        if (kept == null) return;
        synchronized (kept) {
            for (String key : reading.others) {
                Kept of = kept.kept.get(key);
                if (of == null) continue;
                if (of.claim == Claim.NONE) kept.kept.remove(key);
                else of.claim = Claim.MAYBE; // both asked for it
            }
        }
    }

    /** The hosted mod whose code threw, or null. Its listener is the last of a mod's frames above the call from here; below may stand who asked for the chunk. */
    static Who who(Throwable e, Predicate<String> hosted) {
        int depth = 0;
        for (Throwable t = e; t != null && depth < 16; t = t.getCause(), depth++) {
            String mod = null, listener = null;
            for (StackTraceElement frame : t.getStackTrace()) {
                if (frame.getClassName().equals(ChunkReadGuard.class.getName())) break;
                String module = frame.getModuleName();
                String of = module != null && hosted.test(module) ? module : ModOwners1201.of(frame);
                if (of == null) of = modsModule(module);
                else if (mod == null) mod = of;
                if (of != null) listener = of;
            }
            if (mod != null) return new Who(mod, mod.equals(listener));
        }
        return null;
    }

    /** {@code module} when it is a mod's or a library's. */
    private static String modsModule(String module) {
        return module == null || module.startsWith("java.") || module.startsWith("jdk.") || module.equals("minecraft") || module.equals("neoforge") || module.equals("legacyconnector")
                || module.startsWith("net.neoforged.") ? null : module;
    }

    /** Whose modern listener threw, by the module of its code; the listener itself when that is not known. */
    private static String modern(Throwable e, String listener) {
        for (StackTraceElement frame : e.getStackTrace()) {
            if (frame.getClassName().equals(ChunkReadGuard.class.getName())) break;
            String module = modsModule(frame.getModuleName());
            if (module != null) return module;
        }
        return listener;
    }

    /** What nobody may hold back: the JVM is in trouble, or a thread or a generator's run is to end. */
    private static boolean mustGoOn(Throwable e) {
        return e instanceof VirtualMachineError && !(e instanceof StackOverflowError) || e instanceof ThreadDeath || e instanceof org.kylebeep.legacyconnector.core.worldgen.StoppedRun;
    }

    /** In the event of a chunk that is read: the next listener's turn. */
    public static void asks() {
        Reading reading = READING.get();
        if (reading != null) reading.next();
    }

    /** A listener of {@code mod} threw in the event of the chunk this thread is reading; {@code own}: it is that mod's alone. False: there is no such event, or it must go on. */
    public static boolean failed(String mod, boolean own, Throwable e) {
        Reading reading = READING.get();
        if (reading == null || mustGoOn(e)) return false;
        safely("when a mod could not read its data", () -> {
            OfChunk chunk = make(reading.level, reading.chunk);
            synchronized (chunk) {
                chunk.failed.add(mod);
                reading.saved.forEach((key, tag) -> chunk.kept.putIfAbsent(key, new Kept(tag)));
                Claim claim = own ? Claim.FAILED : Claim.MAYBE;
                for (String key : reading.asked) {
                    Kept kept = chunk.kept.get(key);
                    if (kept != null && kept.claim.compareTo(claim) < 0) kept.claim = claim;
                }
            }
            listen();
        });
        reading.asked.clear();
        safely("when it told of a mod", () -> report(mod, reading.chunk, e));
        return true;
    }

    /** What mods saved beside the game's own data: in most chunks nothing. What is in {@code Level} is named {@code Level/<key>}. */
    private static Map<String, Tag> ofMods(CompoundTag root) {
        Map<String, Tag> out = new HashMap<>();
        for (String key : root.getAllKeys()) {
            // the capability data is read before any listener is asked (CapsSave1201)
            if (OldChunkFormat.TODAYS.contains(key) || key.equals("ForgeCaps") || key.toLowerCase(java.util.Locale.ROOT).startsWith("legacyconnector")) continue;
            Tag value = root.get(key);
            if (key.equals(ChunkLevelTag.LEVEL) && value instanceof CompoundTag level) {
                for (String inner : level.getAllKeys()) if (!ChunkLevelTag.isOurs(inner)) out.put(key + '/' + inner, level.get(inner));
            } else {
                out.put(key, value);
            }
        }
        return out;
    }

    private static void put(CompoundTag root, String key, Tag value) {
        String inLevel = ChunkLevelTag.LEVEL + '/';
        if (!key.startsWith(inLevel)) {
            root.put(key, value);
            return;
        }
        CompoundTag level = root.getCompound(ChunkLevelTag.LEVEL);
        level.put(key.substring(inLevel.length()), value);
        root.put(ChunkLevelTag.LEVEL, level);
    }

    /** Waits for the first failure: a listener of the saving event makes other mods save chunks the slow way. */
    private static void listen() {
        if (listening) return;
        synchronized (ChunkReadGuard.class) {
            if (listening) return;
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ChunkReadGuard::begin);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ChunkReadGuard::end);
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ChunkReadGuard::finished);
            listening = true;
        }
    }

    /** A chunk comes into the world: one that was read unfinished is another object from now on. */
    static void finished(ChunkEvent.Load event) {
        if (!KEPT.isEmpty()) safely("when a chunk came into the world", () -> find(event.getLevel(), event.getChunk()));
    }

    static void begin(ChunkDataEvent.Save event) {
        SAVING.remove(); // also one whose event broke off
        if (KEPT.isEmpty()) return;
        saving(() -> {
            ChunkAccess chunk = event.getChunk() instanceof ImposterProtoChunk p ? p.getWrapped() : event.getChunk();
            OfChunk kept = find(event.getLevel(), chunk);
            if (kept == null) return;
            Saving saving = new Saving(kept, event);
            settle(saving); // what stands there before any listener was asked, from a mod's hook in the game's writing
            SAVING.set(saving);
        });
    }

    /** The game does not save a chunk at all when something throws in this event. What went wrong is not tried on with. */
    private static void saving(Runnable work) {
        if (!safely("when a chunk was saved", work)) SAVING.remove();
    }

    /** From {@code ChunkDataEvent.getData()}: what is written from now on is the caller's. */
    public static void asked(ChunkDataEvent event) {
        if (!listening || !(event instanceof ChunkDataEvent.Save) || SAVING.get() == null) return;
        saving(() -> turn(StackWalker.getInstance().walk(frames -> frames.map(StackWalker.StackFrame::toStackTraceElement)
                .filter(f -> !f.getClassName().startsWith("net.neoforged.") && !f.getClassName().startsWith("org.kylebeep.")).map(ChunkReadGuard::module).findFirst().orElse(null))));
    }

    private static String module(StackTraceElement frame) {
        String module = frame.getModuleName();
        return module != null ? module : frame.getClassName();
    }

    /** In the saving event of a chunk: what is written from now on is {@code mod}'s. */
    public static void turn(String mod) {
        if (!listening) return;
        Saving saving = SAVING.get();
        if (saving == null) return;
        saving(() -> {
            settle(saving);
            saving.mod = mod;
        });
    }

    private static void settle(Saving saving) {
        Map<String, Tag> now = ofMods(saving.root);
        synchronized (saving.chunk) {
            now.forEach((key, value) -> {
                if (value != saving.seen.get(key)) wrote(saving, key, value);
            });
        }
        saving.seen = now;
    }

    private static void wrote(Saving saving, String key, Tag value) {
        OfChunk chunk = saving.chunk;
        Kept kept = chunk.kept.get(key);
        if (kept == null) return;
        saving.written.add(key);
        if (saving.mod == null || !chunk.failed.contains(saving.mod)) { // another mod's, or the failed one's by another way
            if (kept.claim != Claim.NONE && !value.equals(kept.saved)) aside(saving, key, kept.saved);
            chunk.kept.remove(key);
        } else if (!kept.asked) {
            kept.asked = true;
            kept.now = value.copy();
        } else if (!value.equals(kept.now)) {
            aside(saving, key, kept.saved);
            chunk.kept.remove(key);
        }
    }

    private static void aside(Saving saving, String key, Tag saved) {
        OfChunk chunk = saving.chunk;
        if (chunk.aside == null) chunk.aside = new CompoundTag();
        String name = key, mod = String.join(", ", new java.util.TreeSet<>(chunk.failed));
        for (int i = 2; chunk.aside.contains(name); i++) name = key + '~' + i;
        chunk.aside.put(name, saved);
        if (!TOLD.add(mod)) return;
        var pos = saving.event.getChunk().getPos();
        String where = (saving.event.getLevel() instanceof Level level ? level.dimension().location() + ", " : "") + "chunk " + pos.x + " " + pos.z + ", region/r."
                + pos.getRegionX() + "." + pos.getRegionZ() + ".mca, tag " + ASIDE + " > " + name;
        LOG.warn("{} could not read its data of a chunk, which is saved without it now. The old data is set aside in the save: {} (told once for a mod)", mod, where);
        LegacyProblems.record(LegacyProblems.Kind.NBT_FAILURE, mod, "old chunk data set aside", where);
    }

    /** After the mods have written theirs. */
    static void end(ChunkDataEvent.Save event) {
        Saving saving = SAVING.get();
        SAVING.remove();
        if (saving != null) saving(() -> finish(saving, event));
    }

    private static void finish(Saving saving, ChunkDataEvent.Save event) {
        if (saving.root != event.getData()) return;
        settle(saving);
        OfChunk chunk = saving.chunk;
        Map<String, Tag> back = new HashMap<>(); // all of it, or nothing when something goes wrong on the way
        synchronized (chunk) {
            for (Iterator<Map.Entry<String, Kept>> i = chunk.kept.entrySet().iterator(); i.hasNext();) {
                Map.Entry<String, Kept> entry = i.next();
                Kept kept = entry.getValue();
                if (!saving.written.contains(entry.getKey())) {
                    if (kept.claim != Claim.FAILED && !kept.asked || kept.now != null) { // not known to be the failed mod's, or it has written it before and does not now
                        aside(saving, entry.getKey(), kept.saved);
                        i.remove();
                        continue;
                    }
                    kept.asked = true;
                }
                back.put(entry.getKey(), kept.saved.copy());
            }
            if (chunk.aside != null) back.put(ASIDE, chunk.aside.copy());
        }
        back.forEach((key, value) -> put(saving.root, key, value));
    }

    private static void report(String mod, ChunkAccess chunk, Throwable e) {
        long n = FAILURES.computeIfAbsent(mod + ' ' + e.getClass().getName(), k -> new AtomicLong()).incrementAndGet();
        if (n == 1) {
            LOG.error("{} could not read its data of the chunk {}; the chunk is used, and that data is kept (logged once, counted after)", mod, chunk.getPos(), e);
            LegacyProblems.record(LegacyProblems.Kind.NBT_FAILURE, mod, "chunk data", String.valueOf(e));
        } else if (Long.bitCount(n) == 1) {
            LOG.warn("{} could not read its data of {} chunks ({})", mod, n, e.toString());
        }
    }
}
