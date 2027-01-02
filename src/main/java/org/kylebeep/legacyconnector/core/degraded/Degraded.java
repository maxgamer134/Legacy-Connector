package org.kylebeep.legacyconnector.core.degraded;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one channel for "the layer could not do this fully": an asset cap that cut a mod's models, a vanilla render type without a
 * handler, a GL query answered by the real context instead of the emulation, a mixin that did not apply, a legacy call that threw and
 * got a fallback value.
 *
 * <p>Each event is identified by (category, owner, key), where the owner is the mod (see {@link DegradedOwners}) or a class/subsystem
 * name. It is counted every time and logged once, at WARN, with the message of the first occurrence. The hot path is two
 * {@link ConcurrentHashMap} lookups and an atomic increment; the message is only built on the first occurrence when given as a supplier.
 * {@link #summaryLines} groups by owner and category; it is printed once the server has started and once when the client joins a
 * world ({@link #finish}) and also written to {@code logs/legacyconnector-degraded.txt}.
 *
 * <p>Bounded: at most {@link #MAX_KEYS_PER_OWNER} distinct keys are kept per owner and category (more only count their calls),
 * and {@link #MAX_OWNERS} owners per category.
 *
 * <p>The two categories of unfinished API ({@link Category#staged()}) also count per {@link LedgerStage}, and keep the stack of the first call
 * while playing. An owner whose keys were used up while the game loaded has as many places again for the keys called while playing.
 */
public final class Degraded {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Degraded");

    public static final int MAX_KEYS_PER_OWNER = 200;
    public static final int MAX_OWNERS = 1024;
    public static final String OTHER = "(other)";
    public static final String FILE = "legacyconnector-degraded.txt";

    /** The ledgers of the runtime diagnostics: each can be switched off with {@code diag.<name>} in {@code legacyconnector.properties}. */
    public enum Ledger {
        SWALLOWED("swallowed"), CENSUS("census"), WORLDGEN("worldgen"), RENDER("render"), GAPS("gaps");

        public final String configName;

        Ledger(String configName) {
            this.configName = configName;
        }
    }

    /**
     * What kind of degradation; {@link #label} is the heading of the summary. Categories of a {@link Ledger} are the runtime diagnostics
     * ledgers (default on, near-zero cost): they log at most {@code logLimit} lines in total (the rest is only in the report) and keep the
     * stack of the first occurrence of each key.
     */
    public enum Category {
        ASSET_CAP("asset generation cap hit"),
        ASSET_FALLBACK("asset fell back to a default"),
        RENDER_TYPE("block render type without a handler"),
        GL_EMULATION("GL call not emulated"),
        MIXIN("mixin not applied"),
        LEGACY_CALL("legacy call failed (fallback used)"),
        SOFT_LINK("member missing in 1.21.1 answered by a stand-in (default / no-op / thrown)"),
        ID_CONFLICT("numeric id taken by another legacy mod (moved to a free id)"),
        PACKET_FAILED("mod packet that could not be written, read or handled"),
        OTHER("other"),
        // ledger 1: swallowed failures (the site logs a throttled line itself; the ledger adds count, first stack and mod)
        SWALLOWED("exception swallowed by the layer (count, first stack)", Ledger.SWALLOWED, 0),
        // ledger 2: runtime stub and miss census
        STUB_HIT("call reached a stub or default return of the legacy API", Ledger.CENSUS, 3),
        MISS_REFLECTION("reflection lookup by name that found nothing", Ledger.CENSUS, 3),
        MISS_CLASS("legacy class lookup by name of an absent class", Ledger.CENSUS, 3),
        MISS_NAME("lookup of an absent block, item, entity, sound, fluid or ore name", Ledger.CENSUS, 3),
        EVENT_NEVER_POSTED("legacy event with subscribers that the layer never posted", Ledger.CENSUS, 0),
        EVENT_NOT_SEEN("old event with subscribers that did not come in this session", Ledger.CENSUS, 0),
        PACKET_DROPPED("legacy network packet dropped", Ledger.CENSUS, 3),
        // ledger 3: world generation and spawn audit
        GEN_WRITE("world generation: block writes applied, deferred or dropped", Ledger.WORLDGEN, 3),
        GEN_TILE("world generation: tile entities attached or lost", Ledger.WORLDGEN, 3),
        GEN_ENTITY("world generation: entities spawned or rejected", Ledger.WORLDGEN, 3),
        GEN_FEATURE("world generation: generators and structures registered and run", Ledger.WORLDGEN, 3),
        SPAWN_AUDIT("entity spawn attempts and rejections by rule", Ledger.WORLDGEN, 3),
        // ledger 4: render audit
        RENDER_EMPTY("renderer drew nothing (no vertices) on its first frames", Ledger.RENDER, 3),
        RENDER_TEXTURE("renderer drew with a missing texture or an all-zero colour", Ledger.RENDER, 3),
        MODEL_EMPTY("baked model with no quads or a missing texture", Ledger.RENDER, 3),
        SHADER("legacy shader program problem (compile, link, uniform, sampler)", Ledger.RENDER, 3),
        // gameplay gaps: mod code the game should have reached (GapEvents writes logs/legacyconnector-gameplay.txt)
        GAP_SURE("gameplay gap: mod code the game should have run and did not", Ledger.GAPS, 3),
        GAP_SUSPECT("suspected gameplay gap", Ledger.GAPS, 0);

        public final String label;
        /** The ledger this category belongs to, or null for the older, always-on categories. */
        public final Ledger ledger;
        /** Most log lines this category prints in a session (older categories: unlimited, one per key). */
        public final int logLimit;
        /** Whether the first occurrence keeps the caller's stack (counters of audits, whose call site is the audit itself, do not). */
        final boolean stack;
        final java.util.concurrent.atomic.AtomicInteger logged = new java.util.concurrent.atomic.AtomicInteger();

        Category(String label) {
            this(label, null, Integer.MAX_VALUE);
        }

        Category(String label, Ledger ledger, int logLimit) {
            this.label = label;
            this.ledger = ledger;
            this.logLimit = logLimit;
            this.stack = ledger == Ledger.SWALLOWED || ledger == Ledger.CENSUS;
        }

        /** Whether its entries count per {@link LedgerStage}: the calls of unfinished API. */
        boolean staged() {
            return this == STUB_HIT || this == SOFT_LINK;
        }
    }

    /** One (category, owner, key): its first message and how often it happened. */
    public static final class Entry {
        public final String key;
        public final String message;
        /** Occurrences per {@link LedgerStage}; a category without stages counts them all in the first. */
        private final AtomicLongArray counts = new AtomicLongArray(LedgerStage.values().length);
        /** The short stack of the first occurrence (ledger categories), or empty. */
        volatile String detail = "";
        /** The short stack of the first call while playing (categories with stages), or empty. */
        volatile String playingDetail = "";

        Entry(String key, String message) {
            this.key = key;
            this.message = message;
        }

        void add(int stage, long weight) {
            counts.addAndGet(stage, weight);
        }

        void set(long n) {
            for (int i = 1; i < counts.length(); i++) counts.set(i, 0);
            counts.set(0, n);
        }

        public long count() {
            long n = 0;
            for (int i = 0; i < counts.length(); i++) n += counts.get(i);
            return n;
        }

        public long count(LedgerStage stage) {
            return counts.get(stage.ordinal());
        }

        public String playingDetail() {
            return playingDetail;
        }

        public String detail() {
            return detail;
        }
    }

    private static final class Cell {
        final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
        /** Keys past the limit that were called while playing, with those calls only; they are in {@link #overflow} as well. */
        final ConcurrentHashMap<String, Entry> late = new ConcurrentHashMap<>();
        /** Calls while playing of keys that have no place there either. */
        final AtomicLong lateRest = new AtomicLong();
        /** Calls with keys that are not kept. How many different ones they were nobody knows: remembering that is what the limit saves. */
        final AtomicLong overflow = new AtomicLong();

        /** The keys kept, and one more for all that are not. */
        int keys() {
            return entries.size() + (overflow.get() > 0 ? 1 : 0);
        }
    }

    @SuppressWarnings("unchecked")
    private static final ConcurrentHashMap<String, Cell>[] BY_CATEGORY = new ConcurrentHashMap[Category.values().length];

    static {
        for (int i = 0; i < BY_CATEGORY.length; i++) BY_CATEGORY[i] = new ConcurrentHashMap<>();
    }

    private static final java.util.List<Runnable> FLUSH_HOOKS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Runs the flush hooks and charges the sampled counts (before a summary is read). */
    public static void flushForReport() {
        runFlushHooks();
        Ledgers.flush();
    }

    /** Registers work to do just before the summary or the file is produced (an audit adding its "registered but never ran" entries). */
    public static void addFlushHook(Runnable hook) {
        FLUSH_HOOKS.add(hook);
    }

    private static void runFlushHooks() {
        for (Runnable r : FLUSH_HOOKS) {
            try {
                r.run();
            } catch (RuntimeException ignored) {
                // an audit's hook never breaks the report
            }
        }
    }

    private static volatile Path fileOverride;
    private static volatile boolean quiet;

    private Degraded() {}

    /** Notes an occurrence, logged at WARN the first time. Safe from any thread; never throws. */
    public static void note(Category category, String owner, String key, String message) {
        record(category, owner, key, () -> message, true);
    }

    /** As {@link #note(Category, String, String, String)}; the message is only built on the first occurrence. */
    public static void note(Category category, String owner, String key, Supplier<String> message) {
        record(category, owner, key, message, true);
    }

    /** As {@link #note} but logged at INFO the first time (approximations that are expected and usually harmless). */
    public static void info(Category category, String owner, String key, String message) {
        record(category, owner, key, () -> message, false);
    }

    /** As {@link #info(Category, String, String, String)} with a lazily built message. */
    public static void info(Category category, String owner, String key, Supplier<String> message) {
        record(category, owner, key, message, false);
    }

    private static void record(Category category, String owner, String key, Supplier<String> message, boolean warn) {
        record(category, owner, key, message, warn, 1, null, stageOf(category), true);
    }

    private static int stageOf(Category category) {
        return category != null && category.staged() ? LedgerStage.now : 0;
    }

    /**
     * The one write path. {@code weight} occurrences are added; {@code thrown} (may be null) gives the first-occurrence stack, otherwise a
     * ledger category captures the caller's stack (first occurrence only), if {@code live}: the caller is the code that is counted. {@code stage}
     * is the {@link LedgerStage} of a category with stages, else 0. False when the owner has too many keys and this one is only counted.
     */
    private static boolean record(Category category, String owner, String key, Supplier<String> message, boolean warn, long weight, Throwable thrown, int stage, boolean live) {
        try {
            if (category == null || key == null) return true;
            if (category.ledger != null && !LedgerSwitches.enabled(category.ledger)) return true;
            if (owner == null) owner = OTHER;
            ConcurrentHashMap<String, Cell> owners = BY_CATEGORY[category.ordinal()];
            Cell cell = owners.get(owner);
            if (cell == null) {
                if (owners.size() >= MAX_OWNERS) owner = OTHER;
                cell = owners.computeIfAbsent(owner, k -> new Cell());
            }
            Entry e = cell.entries.get(key);
            boolean playing = category.staged() && stage == LedgerStage.PLAYING.ordinal();
            if (e != null) {
                e.add(stage, weight);
                if (playing && live && e.playingDetail.isEmpty()) e.playingDetail = callerStack();
                return true;
            }
            if (cell.entries.size() >= MAX_KEYS_PER_OWNER) {
                cell.overflow.addAndGet(weight);
                if (!playing) return false;
                if (addLate(cell, key, message, weight, live)) return true;
                cell.lateRest.addAndGet(weight);
                return false;
            }
            String text = message == null ? "" : message.get();
            Entry fresh = new Entry(key, text == null ? "" : text);
            if (live && (category.stack || thrown != null)) fresh.detail = thrown != null ? stackOf(thrown) : callerStack();
            if (live && playing) fresh.playingDetail = fresh.detail.isEmpty() ? callerStack() : fresh.detail;
            Entry prior = cell.entries.putIfAbsent(key, fresh);
            if (prior != null) {
                prior.add(stage, weight);
                if (prior.playingDetail.isEmpty()) prior.playingDetail = fresh.playingDetail;
                return true;
            }
            fresh.add(stage, weight);
            if (!quiet && category.logLimit > 0 && (category.ledger == null || category.logged.incrementAndGet() <= category.logLimit)) {
                String tag = category.name().toLowerCase(java.util.Locale.ROOT);
                String more = category.ledger != null && category.logged.get() == category.logLimit ? " [further " + tag + " entries only in " + FILE + "]" : "";
                String shown = fresh.message.isEmpty() ? key : fresh.message + " (" + key + ")";
                if (warn) LOG.warn("[{}] {}: {}{}", tag, owner, shown, more);
                else LOG.info("[{}] {}: {}{}", tag, owner, shown, more);
            }
        } catch (RuntimeException ignored) {
            // the reporting channel must never break the caller
        }
        return true;
    }

    /** A key past the owner's limit, called while playing. False when those places are used up as well. */
    private static boolean addLate(Cell cell, String key, Supplier<String> message, long weight, boolean live) {
        Entry e = cell.late.get(key);
        if (e == null) {
            if (cell.late.size() >= MAX_KEYS_PER_OWNER) return false;
            String text = message == null ? "" : message.get();
            Entry fresh = new Entry(key, text == null ? "" : text);
            if (live) fresh.playingDetail = callerStack();
            Entry prior = cell.late.putIfAbsent(key, fresh);
            e = prior != null ? prior : fresh;
        }
        e.add(LedgerStage.PLAYING.ordinal(), weight);
        return true;
    }

    /** Frames kept of the first occurrence's stack. */
    static final int STACK_FRAMES = 8;

    static String stackOf(Throwable t) {
        StringBuilder sb = new StringBuilder();
        sb.append(t.toString());
        StackTraceElement[] st = t.getStackTrace();
        for (int i = 0; i < st.length && i < STACK_FRAMES; i++) sb.append("\n  at ").append(shortFrame(st[i]));
        if (st.length > STACK_FRAMES) sb.append("\n  ... ").append(st.length - STACK_FRAMES).append(" more");
        Throwable c = t.getCause();
        if (c != null && c != t) {
            sb.append("\n  caused by ").append(c);
            StackTraceElement[] cs = c.getStackTrace();
            if (cs.length > 0) sb.append("\n  at ").append(shortFrame(cs[0]));
        }
        return sb.toString();
    }

    /** A frame without the module loader prefix ({@code TRANSFORMER/<module>@<version>/}) that makes every line 70 characters longer. */
    static String shortFrame(StackTraceElement f) {
        return f.toString().replaceFirst("^TRANSFORMER/[^/]*/", "").replaceFirst("^java\\.base/", "");
    }

    /** The first frames of the current stack that are not this package's (first occurrence of a key only). */
    static String callerStack() {
        StackTraceElement[] st = Thread.currentThread().getStackTrace();
        StringBuilder sb = new StringBuilder();
        int n = 0;
        for (StackTraceElement f : st) {
            String c = f.getClassName();
            if (c.startsWith("java.lang.Thread") || c.startsWith("org.kylebeep.legacyconnector.core.degraded.")) continue;
            sb.append(n == 0 ? "  at " : "\n  at ").append(shortFrame(f));
            if (++n >= STACK_FRAMES) break;
        }
        return sb.toString();
    }

    /**
     * A swallowed or reported exception: counted per (category, owner, key); the first occurrence keeps the exception and its short
     * stack. Never throws; the message is the exception's.
     */
    public static void thrown(Category category, String owner, String key, Throwable t) {
        record(category, owner, key, t == null ? () -> "" : t::toString, true, 1, t, stageOf(category), true);
    }

    /** As {@link #thrown(Category, String, String, Throwable)} with a message of its own. */
    public static void thrown(Category category, String owner, String key, String message, Throwable t) {
        record(category, owner, key, () -> message, true, 1, t, stageOf(category), true);
    }

    /** Sets an entry's count to exactly {@code n} (derived facts that are recomputed at each write), or removes it when {@code n} is 0. */
    public static void set(Category category, String owner, String key, long n, Supplier<String> message) {
        try {
            if (owner == null) owner = OTHER;
            if (n <= 0) {
                Cell cell = BY_CATEGORY[category.ordinal()].get(owner);
                if (cell != null) cell.entries.remove(key);
                return;
            }
            record(category, owner, key, message, false, 0, null, 0, true);
            Cell cell = BY_CATEGORY[category.ordinal()].get(owner);
            Entry e = cell == null ? null : cell.entries.get(key);
            if (e != null) e.set(n);
        } catch (RuntimeException ignored) {
            // never breaks the caller
        }
    }

    /** Adds {@code n} occurrences (counters of the audits); the message is built on the first occurrence only. False when the key itself is not kept. */
    public static boolean add(Category category, String owner, String key, long n, Supplier<String> message) {
        return add(category, owner, key, n, message, stageOf(category), true);
    }

    /** As {@link #add(Category, String, String, long, Supplier)} for calls of a given stage; not {@code live}: the stack is not that of a call. */
    static boolean add(Category category, String owner, String key, long n, Supplier<String> message, int stage, boolean live) {
        return record(category, owner, key, message, false, n, null, category.staged() ? stage : 0, live);
    }

    /** Every entry's count, keyed {@code category | owner | key} (the probe's rolling window compares two of these). */
    public static Map<String, Long> snapshotCounts() {
        Map<String, Long> out = new java.util.HashMap<>();
        for (Category c : Category.values()) {
            for (Map.Entry<String, Cell> o : BY_CATEGORY[c.ordinal()].entrySet()) {
                for (Entry e : o.getValue().entries.values()) out.put(c.name() + " | " + o.getKey() + " | " + e.key, e.count());
            }
        }
        return out;
    }

    /** True when this exact event was noted before (cheap check to skip building an expensive message). */
    public static boolean seen(Category category, String owner, String key) {
        Cell cell = BY_CATEGORY[category.ordinal()].get(owner == null ? OTHER : owner);
        return cell != null && cell.entries.containsKey(key);
    }

    /** Distinct keys noted for the owner in the category. */
    public static int distinct(Category category, String owner) {
        Cell cell = BY_CATEGORY[category.ordinal()].get(owner);
        return cell == null ? 0 : cell.entries.size();
    }

    /** One member of unfinished API and one mod that called it. {@code late}: its calls at other times were past the limit and are not known. */
    record Called(String owner, String key, long playing, long other, String stack, boolean late) {}

    /** Every recorded call of unfinished API, of every stage. */
    static List<Called> unfinished() {
        List<Called> out = new ArrayList<>();
        for (Category c : Category.values()) {
            if (!c.staged()) continue;
            BY_CATEGORY[c.ordinal()].forEach((owner, cell) -> {
                for (Entry e : cell.entries.values()) {
                    long playing = e.count(LedgerStage.PLAYING);
                    out.add(new Called(owner, e.key, playing, e.count() - playing, e.playingDetail, false));
                }
                for (Entry e : cell.late.values()) out.add(new Called(owner, e.key, e.count(), 0, e.playingDetail, true));
            });
        }
        return out;
    }

    /** Calls of unfinished API while playing whose member is not known, per mod: past every limit. */
    static Map<String, Long> unfinishedRest() {
        Map<String, Long> out = new TreeMap<>();
        for (Category c : Category.values()) {
            if (c.staged()) BY_CATEGORY[c.ordinal()].forEach((owner, cell) -> {
                if (cell.lateRest.get() > 0) out.merge(owner, cell.lateRest.get(), Long::sum);
            });
        }
        return out;
    }

    /** Whether a mod called more members of unfinished API than are kept, so that one without a record may have been called all the same. */
    static boolean unfinishedCut(String owner) {
        for (Category c : Category.values()) {
            Cell cell = c.staged() ? BY_CATEGORY[c.ordinal()].get(owner) : null;
            if (cell != null && cell.overflow.get() > 0) return true;
        }
        return false;
    }

    /** The kept entry of one event, or null. */
    static Entry entry(Category category, String owner, String key) {
        Cell cell = BY_CATEGORY[category.ordinal()].get(owner);
        return cell == null ? null : cell.entries.get(key);
    }

    /** Occurrences of one event (0 when never noted). */
    public static long count(Category category, String owner, String key) {
        Cell cell = BY_CATEGORY[category.ordinal()].get(owner);
        Entry e = cell == null ? null : cell.entries.get(key);
        return e == null ? 0 : e.count();
    }

    /**
     * {distinct keys, occurrences} of a category over every owner, counting only keys the filter accepts (null: all); keys past the
     * per-owner cap count as one key together, and with every call. The self-test summary ({@link LedgerSummary}) reads these.
     */
    public static long[] totals(Category category, java.util.function.Predicate<String> keyFilter) {
        long keys = 0, n = 0;
        for (Cell c : BY_CATEGORY[category.ordinal()].values()) {
            for (Entry e : c.entries.values()) {
                if (keyFilter != null && !keyFilter.test(e.key)) continue;
                keys++;
                n += e.count();
            }
            if (keyFilter == null) {
                if (c.overflow.get() > 0) keys++;
                n += c.overflow.get();
            }
        }
        return new long[] {keys, n};
    }

    /** The {@code n} most frequent keys of a category over all owners, as {@code "121x owner: key"}. */
    public static List<String> top(Category category, int n) {
        List<Map.Entry<String, Entry>> all = new java.util.ArrayList<>();
        BY_CATEGORY[category.ordinal()].forEach((owner, c) -> c.entries.values().forEach(e -> all.add(Map.entry(owner, e))));
        all.sort(java.util.Comparator.<Map.Entry<String, Entry>>comparingLong(e -> -e.getValue().count()).thenComparing(e -> e.getValue().key));
        return all.stream().limit(n).map(e -> e.getValue().count() + "x " + e.getKey() + ": " + e.getValue().key).toList();
    }

    /** Distinct events over everything; an owner's keys past the limit count as one. */
    public static long totalEvents() {
        long t = 0;
        for (var owners : BY_CATEGORY) for (Cell c : owners.values()) t += c.keys();
        return t;
    }

    /** Clears everything and restores logging (tests). */
    public static void reset() {
        for (var owners : BY_CATEGORY) owners.clear();
        Ledgers.reset();
        LedgerStage.reset();
        for (Category c : Category.values()) c.logged.set(0);
        fileOverride = null;
        quiet = false;
    }

    /** Silences the per-event log line (tests). */
    public static void setQuiet(boolean q) {
        quiet = q;
    }

    // ------------------------------------------------------------------ output

    /**
     * The summary: a header, then one block per owner (sorted), under it one line per category with the number of distinct events and
     * the total occurrences, then up to {@code perCategory} keys (most frequent first) with their counts and first message. Empty
     * list when nothing was noted.
     */
    public static List<String> summaryLines(int perCategory) {
        return summaryLines(perCategory, false);
    }

    /** As {@link #summaryLines(int)}; {@code detail} adds the first-occurrence stack of ledger entries under each key. */
    public static List<String> summaryLines(int perCategory, boolean detail) {
        return summaryLines(perCategory, detail, false);
    }

    /** {@code playing} (the file): the stack of the first call while playing too, and the keys past the limit that were called then. */
    private static List<String> summaryLines(int perCategory, boolean detail, boolean playing) {
        TreeMap<String, TreeMap<Category, Cell>> byOwner = new TreeMap<>();
        for (Category c : Category.values()) {
            for (Map.Entry<String, Cell> e : BY_CATEGORY[c.ordinal()].entrySet()) {
                byOwner.computeIfAbsent(e.getKey(), k -> new TreeMap<>()).put(c, e.getValue());
            }
        }
        List<String> out = new ArrayList<>();
        if (byOwner.isEmpty()) return out;
        out.add("Degraded behaviour (written " + LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS) + "): " + totalEvents() + " distinct event(s) in " + byOwner.size() + " place(s)");
        for (var owner : byOwner.entrySet()) {
            out.add("  " + owner.getKey());
            for (var cat : owner.getValue().entrySet()) {
                Cell cell = cat.getValue();
                long total = cell.overflow.get();
                for (Entry e : cell.entries.values()) total += e.count();
                out.add("    " + cat.getKey().label + ": " + (cell.overflow.get() > 0 ? "more than " : "") + cell.entries.size() + " distinct, " + total + " time(s)");
                List<Entry> sorted = new ArrayList<>(cell.entries.values());
                sorted.sort((a, b) -> Long.compare(b.count(), a.count()) != 0 ? Long.compare(b.count(), a.count()) : a.key.compareTo(b.key));
                int shown = 0;
                for (Entry e : sorted) {
                    if (shown++ >= perCategory) break;
                    String said = oneLine(e.message);
                    if (cat.getKey().staged()) said += (said.isEmpty() ? "" : " ") + stages(e);
                    out.add("      " + e.key + " x" + e.count() + (said.isEmpty() ? "" : ": " + said));
                    if (detail && !e.detail.isEmpty()) for (String d : e.detail.split("\n")) out.add("          " + d);
                    if (playing && !e.playingDetail.isEmpty() && !e.playingDetail.equals(e.detail)) {
                        out.add("          first call while playing:");
                        for (String d : e.playingDetail.split("\n")) out.add("          " + d);
                    }
                }
                int more = sorted.size() - Math.min(perCategory, sorted.size());
                if (more > 0) out.add("      ...(+" + more + " more)");
                if (cell.overflow.get() > 0) out.add("      ...(others, not kept: " + cell.overflow.get() + " time(s))");
                if (playing && !cell.late.isEmpty()) {
                    out.add("      ...(of the others, called while playing: " + cell.late.size() + ")");
                    for (Entry e : byPlaying(cell.late.values())) {
                        out.add("      " + e.key + " x" + e.count() + ": [playing " + e.count() + ", other calls not kept]");
                        for (String d : e.playingDetail.split("\n")) if (!d.isEmpty()) out.add("          " + d);
                    }
                }
            }
        }
        return out;
    }

    /** How often in each stage, in the form tools/dev/triage_bundle.py reads. */
    private static String stages(Entry e) {
        return "[playing " + e.count(LedgerStage.PLAYING) + ", opening a world " + e.count(LedgerStage.OPENING) + ", loading " + e.count(LedgerStage.LOADING) + "]";
    }

    private static List<Entry> byPlaying(java.util.Collection<Entry> entries) {
        List<Entry> sorted = new ArrayList<>(entries);
        sorted.sort(java.util.Comparator.<Entry>comparingLong(e -> -e.count(LedgerStage.PLAYING)).thenComparing(e -> e.key));
        return sorted;
    }

    private static String oneLine(String s) {
        s = s.replace('\r', ' ').replace('\n', ' ').strip();
        return s.length() > 200 ? s.substring(0, 200) : s;
    }

    /** Where {@code logs/legacyconnector-degraded.txt} goes in tests; null restores the game directory. */
    public static void setFileForTests(Path p) {
        fileOverride = p;
    }

    private static Path file() {
        Path p = fileOverride;
        if (p != null) return p;
        try {
            return net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().resolve("logs").resolve(FILE);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Logs the summary (INFO: header, then one line per owner and category) and rewrites the file. Never throws. */
    public static synchronized void finish(String phase) {
        try {
            Ledgers.flush();
            List<String> lines = summaryLines(5);
            if (lines.isEmpty()) {
                LOG.info("Legacy Connector degraded behaviour ({}): none noted", phase);
            } else {
                LOG.info("Legacy Connector {} (at: {}); full list in logs/{}", lines.get(0), phase, FILE);
                for (String l : lines.subList(1, lines.size())) if (!l.startsWith("      ")) LOG.info("{}", l);
            }
            writeFile(phase);
        } catch (RuntimeException e) {
            LOG.debug("degraded summary failed: {}", e.toString());
        }
    }

    /** Rewrites the file with the full summary. Never throws. */
    public static synchronized void writeFile(String phase) {
        try {
            runFlushHooks();
            Ledgers.flush();
            Path p = file();
            if (p == null) return;
            List<String> lines = summaryLines(Integer.MAX_VALUE / 2, true, true);
            lines = new java.util.ArrayList<>(lines.isEmpty() ? List.of("Degraded behaviour: none noted (" + phase + ")") : lines);
            lines.add(org.kylebeep.legacyconnector.core.HeapWatch.forFile());
            if (p.getParent() != null) Files.createDirectories(p.getParent());
            Files.write(p, lines, StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            LOG.debug("could not write {}: {}", FILE, e.toString());
        }
    }
}
