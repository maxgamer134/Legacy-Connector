package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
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
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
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
 * <p>So what mods had saved in the chunk is written again in place of what the mod that failed writes, until that mod has something new there. The old data
 * is set aside under {@link #ASIDE} then and stays in the save. A key another mod writes is that mod's, which has read its data: nothing is kept of it.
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
        private String mod;

        private Kept(Tag saved) {
            this.saved = saved;
        }
    }

    private static final class OfChunk {
        private final Set<String> failed = new HashSet<>();
        /** Mods through whose listener the failed one was asked, a library's event: what is written through them may be its, or another mod's. */
        private final Set<String> between = new HashSet<>();
        private final Map<String, Kept> kept = new HashMap<>();
        private CompoundTag aside;
    }

    private record Reading(ChunkAccess chunk, Map<String, Tag> saved) {}

    private static final class Saving {
        private final OfChunk chunk;
        private final ChunkDataEvent.Save event;
        private final CompoundTag root;
        private final Set<String> written = new HashSet<>();
        private Map<String, Tag> seen;
        private String mod;

        private Saving(OfChunk chunk, ChunkDataEvent.Save event) {
            this.chunk = chunk;
            this.event = event;
            this.root = event.getData();
            this.seen = ofMods(root);
        }
    }

    private static final Map<ChunkAccess, OfChunk> KEPT = new MapMaker().weakKeys().makeMap();
    private static final Map<String, AtomicLong> FAILURES = new ConcurrentHashMap<>();
    /** Whose a key is, as far as the saves of kept chunks told. */
    private static final Map<String, String> OWNERS = new ConcurrentHashMap<>();
    /** The mod of a listener that threw: the JVM leaves the stack out of an exception it has thrown often. */
    private static final Map<String, String> THREW = new ConcurrentHashMap<>();
    private static final ThreadLocal<Reading> READING = new ThreadLocal<>();
    private static final ThreadLocal<Saving> SAVING = new ThreadLocal<>();
    /** The mods whose old data was set aside since the start of the game. */
    private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
    private static volatile boolean listening;

    private ChunkReadGuard() {}

    /** Posts the event of a chunk that was read, as the bus does. */
    public static void post(IEventBus bus, ChunkDataEvent.Load event) {
        post(bus, event, module -> InPlaceMods.versionOfNamespace(module).isPresent());
    }

    static void post(IEventBus bus, ChunkDataEvent.Load event, Predicate<String> hosted) {
        CompoundTag data = event.getData();
        if (data.get(ASIDE) instanceof CompoundTag aside && !aside.isEmpty()) {
            KEPT.computeIfAbsent(event.getChunk(), k -> new OfChunk()).aside = aside.copy();
            listen();
        }
        Map<String, Tag> saved = ofMods(data);
        saved.replaceAll((key, tag) -> tag.copy()); // now: a listener may take its part out, or change it, before it fails
        Reading before = READING.get();
        READING.set(new Reading(event.getChunk(), saved));
        try {
            // the bus's own list: the same listeners in the same order, each with the bus's own rule about cancelled events
            EventBuses1201.post(bus, event, (listener, e) -> {
                try {
                    listener.invoke(e);
                } catch (Throwable t) {
                    String name = listener.toString(), mod = mod(t, hosted);
                    if (mod != null) THREW.put(name, mod);
                    else if (t.getStackTrace().length == 0) mod = THREW.get(name);
                    if (mod == null && t instanceof Exception) {
                        mod = modern(t, name);
                        LOG.error("{} threw while a chunk was read", name, t);
                    }
                    if (mod == null || !mod.isEmpty()) throw t;
                    between(event.getChunk(), mod, t);
                }
            });
        } finally {
            if (before == null) READING.remove();
            else READING.set(before);
        }
    }

    private static void between(ChunkAccess of, String mod, Throwable e) {
        OfChunk chunk = KEPT.get(of);
        if (chunk == null) return;
        synchronized (chunk) {
            for (StackTraceElement frame : e.getStackTrace()) {
                if (frame.getClassName().equals(ChunkReadGuard.class.getName())) break;
                String module = module(frame);
                if (!module.equals(mod)) chunk.between.add(module);
            }
        }
    }

    /** The hosted mod whose code threw, or null. Only the frames above the listener's call count: below may stand who asked for the chunk. */
    static String mod(Throwable e, Predicate<String> hosted) {
        int depth = 0;
        for (Throwable t = e; t != null && depth < 16; t = t.getCause(), depth++) {
            for (StackTraceElement frame : t.getStackTrace()) {
                if (frame.getClassName().equals(ChunkReadGuard.class.getName())) break;
                String module = frame.getModuleName();
                if (module != null && hosted.test(module)) return module;
                String mod = ModOwners1201.of(frame);
                if (mod != null) return mod;
            }
        }
        return null;
    }

    /** Whose modern listener threw, by the module of its code; the listener itself when that is not known. */
    private static String modern(Throwable e, String listener) {
        for (StackTraceElement frame : e.getStackTrace()) {
            if (frame.getClassName().equals(ChunkReadGuard.class.getName())) break;
            String module = frame.getModuleName();
            if (module != null && !module.startsWith("java.") && !module.startsWith("jdk.") && !module.equals("minecraft") && !module.equals("neoforge")
                    && !module.startsWith("net.neoforged.")) return module;
        }
        return listener;
    }

    /** What nobody may hold back: the JVM is in trouble, or a thread or a generator's run is to end. */
    private static boolean mustGoOn(Throwable e) {
        return e instanceof VirtualMachineError && !(e instanceof StackOverflowError) || e instanceof ThreadDeath || e instanceof org.kylebeep.legacyconnector.core.worldgen.StoppedRun;
    }

    /** A listener of {@code mod} threw in the event of the chunk this thread is reading. False: there is none, or it must go on. */
    public static boolean failed(String mod, Throwable e) {
        Reading reading = READING.get();
        if (reading == null || mustGoOn(e)) return false;
        OfChunk chunk = KEPT.computeIfAbsent(reading.chunk, k -> new OfChunk());
        synchronized (chunk) {
            chunk.failed.add(mod);
            reading.saved.forEach((key, tag) -> chunk.kept.putIfAbsent(key, new Kept(tag)));
        }
        listen();
        report(mod, reading.chunk, e);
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
            listening = true;
        }
    }

    static void begin(ChunkDataEvent.Save event) {
        ChunkAccess chunk = event.getChunk() instanceof ImposterProtoChunk p ? p.getWrapped() : event.getChunk();
        OfChunk kept = KEPT.get(chunk);
        if (kept == null) SAVING.remove(); // also one whose event broke off
        else SAVING.set(new Saving(kept, event));
    }

    /** From {@code ChunkDataEvent.getData()}: what is written from now on is the caller's. */
    public static void asked(ChunkDataEvent event) {
        if (!listening || !(event instanceof ChunkDataEvent.Save) || SAVING.get() == null) return;
        String caller = StackWalker.getInstance().walk(frames -> frames.map(StackWalker.StackFrame::toStackTraceElement)
                .filter(f -> !f.getClassName().startsWith("net.neoforged.") && !f.getClassName().startsWith("org.kylebeep.")).map(ChunkReadGuard::module).findFirst().orElse(null));
        turn(caller);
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
        settle(saving);
        saving.mod = mod;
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
        if (saving.mod != null) OWNERS.put(key, saving.mod);
        Kept kept = chunk.kept.get(key);
        if (kept == null) return;
        saving.written.add(key);
        if (saving.mod == null || !chunk.failed.contains(saving.mod)) {
            if (chunk.between.contains(saving.mod) && !value.equals(kept.saved)) aside(saving, chunk.failed.iterator().next(), key, kept.saved);
            chunk.kept.remove(key);
        }
        else if (!kept.asked) {
            kept.asked = true;
            kept.now = value.copy();
            kept.mod = saving.mod;
        } else if (!value.equals(kept.now)) {
            aside(saving, saving.mod, key, kept.saved);
            chunk.kept.remove(key);
        }
    }

    private static void aside(Saving saving, String mod, String key, Tag saved) {
        OfChunk chunk = saving.chunk;
        if (chunk.aside == null) chunk.aside = new CompoundTag();
        String name = key;
        for (int i = 2; chunk.aside.contains(name); i++) name = key + '~' + i;
        chunk.aside.put(name, saved);
        if (!TOLD.add(String.valueOf(mod))) return;
        var pos = saving.event.getChunk().getPos();
        String where = (saving.event.getLevel() instanceof net.minecraft.world.level.Level level ? level.dimension().location() + ", " : "") + "chunk " + pos.x + " " + pos.z + ", region/r."
                + pos.getRegionX() + "." + pos.getRegionZ() + ".mca, tag " + ASIDE + " > " + name;
        LOG.warn("{} could not read its data of a chunk and has saved something new there. Its old data is still in the save: {} (told once for a mod)", mod, where);
        LegacyProblems.record(LegacyProblems.Kind.NBT_FAILURE, String.valueOf(mod), "old chunk data set aside", where);
    }

    /** After the mods have written theirs. */
    static void end(ChunkDataEvent.Save event) {
        Saving saving = SAVING.get();
        SAVING.remove();
        if (saving == null || saving.root != event.getData()) return;
        settle(saving);
        OfChunk chunk = saving.chunk;
        synchronized (chunk) {
            for (Iterator<Map.Entry<String, Kept>> i = chunk.kept.entrySet().iterator(); i.hasNext();) {
                Map.Entry<String, Kept> entry = i.next();
                Kept kept = entry.getValue();
                if (!saving.written.contains(entry.getKey())) {
                    String owner = OWNERS.get(entry.getKey());
                    if (owner != null && !chunk.failed.contains(owner)) { // it read its data, and has none here any more
                        i.remove();
                        continue;
                    }
                    if (kept.asked && kept.now != null) {
                        aside(saving, kept.mod, entry.getKey(), kept.saved);
                        i.remove();
                        continue;
                    }
                    kept.asked = true;
                }
                put(saving.root, entry.getKey(), kept.saved.copy());
            }
            if (chunk.aside != null) saving.root.put(ASIDE, chunk.aside.copy());
        }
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
