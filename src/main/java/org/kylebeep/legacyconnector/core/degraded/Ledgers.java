package org.kylebeep.legacyconnector.core.degraded;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import org.kylebeep.legacyconnector.core.degraded.Degraded.Category;

/**
 * The calls the layer's own code makes into the diagnostics ledgers (see {@link Degraded}): one place, never throws, nothing allocated on
 * a repeated occurrence of a key.
 *
 * <ul>
 *   <li>{@link #swallowed}: a failure the layer catches and throttles itself (tick, render, event handler, generation write, recipe
 *       conversion): per (mod, site, exception) count and the first stack. The mod is the class loader of the legacy object, or of the
 *       exception's first mod frame.</li>
 *   <li>{@link #sampled} (stub and miss census): called from hot paths where a stack walk per call is too dear. Every call is counted on
 *       the key; the calling mod is read from the stack at the 1st, 2nd, 4th, 8th ... and every 65536th call and the calls since the last
 *       sample are charged to it. Attribution is therefore approximate for keys several mods hit; the total per key is exact. A key whose
 *       mod has too many to keep it is only counted from then on, without a look at the stack. Stub hits have a counter per
 *       {@link LedgerStage}, each sampled from its own first call: so the first call while playing always has its mod and stack.</li>
 *   <li>{@link #count}: plain counters the caller attributes itself (world generation, spawn and render audits).</li>
 * </ul>
 */
public final class Ledgers {
    /**
     * Keys per category the sampler tracks (names looked up and absent can be thousands); the rest counts under {@link #OVERFLOW_KEY}. For a
     * category with stages: per stage, so the keys of the loading game cannot use up the places of those called while playing.
     */
    static final int MAX_SAMPLED_KEYS = 3000;
    public static final String OVERFLOW_KEY = "(more keys, not listed)";

    private static final class Sampler {
        final AtomicLong total = new AtomicLong();
        final AtomicLong charged = new AtomicLong();
        volatile String lastOwner = Degraded.OTHER;
        volatile Supplier<String> message;
        /** Its mod has more keys than are kept, this is one of the others: who calls it again does not matter any more. */
        volatile boolean notKept;
    }

    private static final int CATEGORIES = Category.values().length;

    /** The samplers of category c in stage s are at {@code s * CATEGORIES + c}; a category without stages has the same map in every stage. */
    @SuppressWarnings("unchecked")
    private static final ConcurrentHashMap<String, Sampler>[] SAMPLERS = new ConcurrentHashMap[LedgerStage.values().length * CATEGORIES];

    static {
        for (int i = 0; i < SAMPLERS.length; i++) SAMPLERS[i] = i < CATEGORIES || Category.values()[i % CATEGORIES].staged() ? new ConcurrentHashMap<>() : SAMPLERS[i % CATEGORIES];
    }

    /** Looks at the stack so far, for the tests. */
    static volatile int walks;

    private Ledgers() {}

    // ------------------------------------------------------------------ ledger 1

    /**
     * A failure the layer swallowed. {@code site} says where ("legacy tile entity tick", "item renderer"); {@code legacy} is the legacy
     * object or class involved (names the mod), or null to take the mod from the exception's stack.
     */
    public static void swallowed(String site, Object legacy, Throwable t) {
        try {
            if (t == null) return;
            Class<?> cls = legacy instanceof Class<?> c ? c : legacy == null ? null : legacy.getClass();
            String owner = cls != null ? DegradedOwners.of(cls) : ownerOfThrowable(t);
            StackTraceElement[] st = t.getStackTrace();
            String key = site + (cls == null ? "" : " of " + cls.getName()) + ": " + t.getClass().getName() + (st.length > 0 ? " at " + Degraded.shortFrame(st[0]) : "");
            Degraded.thrown(Category.SWALLOWED, owner, key, t);
        } catch (RuntimeException | LinkageError ignored) {
            // the ledger never breaks the caller
        }
    }

    // ------------------------------------------------------------------ ledger 2

    /** A call that reached a stub or default return: {@code api} names the member (class.member). */
    public static void stub(String api) {
        sampled(Category.STUB_HIT, api, null);
    }

    /** A reflection lookup by name that found nothing ({@code key} = "Class.member"). */
    public static void missReflection(String key) {
        sampled(Category.MISS_REFLECTION, key, null);
    }

    /** A legacy lookup of a class by name that does not exist. */
    public static void missClass(String className) {
        sampled(Category.MISS_CLASS, className, null);
    }

    /** A lookup of an absent registry or ore name; {@code kind} is block, item, entity, sound, fluid, ore... */
    public static void missName(String kind, String name) {
        sampled(Category.MISS_NAME, kind + " " + name, null);
    }

    /** A legacy network message dropped ({@code why}: unknown channel, discriminator, wrong side, handler failed). */
    public static void packetDropped(String why, String channel, String detail) {
        sampled(Category.PACKET_DROPPED, why + " " + org.kylebeep.legacyconnector.core.network.PeerNames.shown(channel) + (detail == null ? "" : " " + detail), null);
    }

    /** Counts a call under {@code key} and charges it to the calling mod at sample points (see the class comment). */
    public static void sampled(Category category, String key, Supplier<String> message) {
        try {
            if (key == null || !LedgerSwitches.enabled(category.ledger)) return;
            // the stage is all a call reads more than before: it only picks the map, and with it the counter
            int stage = LedgerStage.now;
            ConcurrentHashMap<String, Sampler> map = SAMPLERS[stage * CATEGORIES + category.ordinal()];
            Sampler s = map.get(key);
            if (s == null) {
                if (map.size() >= MAX_SAMPLED_KEYS) {
                    key = OVERFLOW_KEY;
                    s = map.computeIfAbsent(key, k -> new Sampler());
                } else {
                    s = map.computeIfAbsent(key, k -> new Sampler());
                }
            }
            long n = s.total.incrementAndGet();
            if (!s.notKept && ((n & (n - 1)) == 0 || (n & 0xFFFF) == 0)) {
                walks++;
                String owner = ownerFromStack();
                s.lastOwner = owner;
                if (message != null && s.message == null) s.message = message;
                long weight = n - s.charged.getAndSet(n);
                // the calls past the sampler's own limit are any mod's, so those are still looked at now and then
                if (!Degraded.add(category, owner, key, weight, message != null ? message : () -> "", stage, true) && !key.equals(OVERFLOW_KEY)) s.notKept = true;
            }
        } catch (RuntimeException | LinkageError ignored) {
            // the ledger never breaks the caller
        }
    }

    /** Charges the calls since the last sample point to the mod of that sample (before the files are written). */
    static void flush() {
        for (int i = 0; i < SAMPLERS.length; i++) {
            Category c = Category.values()[i % CATEGORIES];
            if (i >= CATEGORIES && !c.staged()) continue; // the map of the first stage again
            for (var e : SAMPLERS[i].entrySet()) {
                Sampler s = e.getValue();
                long n = s.total.get();
                long charged = s.charged.get();
                if (n > charged && s.charged.compareAndSet(charged, n)) {
                    // the stack here is the writer's of the file, not a caller's
                    Degraded.add(c, s.lastOwner, e.getKey(), n - charged, () -> "", i / CATEGORIES, false);
                }
            }
        }
    }

    // ------------------------------------------------------------------ audits

    /** Adds {@code n} to a counter the caller attributes itself ({@code owner} = legacy mod id or generator class). */
    public static void count(Category category, String owner, String key, long n) {
        Degraded.add(category, owner, key, n, () -> "");
    }

    /** As {@link #count} with a message kept for the first occurrence. */
    public static void count(Category category, String owner, String key, long n, Supplier<String> message) {
        Degraded.add(category, owner, key, n, message);
    }

    // ------------------------------------------------------------------ owners

    /** The legacy mod of the nearest mod class on the current stack, or {@link Degraded#OTHER}. */
    public static String ownerFromStack() {
        try {
            return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames.limit(48).map(f -> DegradedOwners.ofMod(f.getDeclaringClass()))
                    .filter(m -> m != null).findFirst().orElse(Degraded.OTHER));
        } catch (RuntimeException | LinkageError e) {
            return Degraded.OTHER;
        }
    }

    /** The mod a failure is charged to: the one {@code legacy} (an object or class, may be null) belongs to, else the first mod in the stack. */
    public static String ownerOf(Object legacy, Throwable t) {
        try {
            Class<?> cls = legacy instanceof Class<?> c ? c : legacy == null ? null : legacy.getClass();
            return cls != null ? DegradedOwners.of(cls) : ownerOfThrowable(t);
        } catch (RuntimeException | LinkageError e) {
            return "(unknown)";
        }
    }

    /** The mod whose code is highest on the stack, by its package, or {@code (layer)}. */
    public static String ownerOfThrowable(Throwable t) {
        String best = null;
        for (StackTraceElement f : t.getStackTrace()) {
            String cn = f.getClassName();
            if (cn.startsWith("java.") || cn.startsWith("jdk.") || cn.startsWith("sun.") || cn.startsWith("net.minecraft.") || cn.startsWith("org.kylebeep.") || cn.startsWith("net.neoforged.")
                    || cn.startsWith("legacyconnector.")) continue;
            best = DegradedOwners.ofClassName(cn);
            break;
        }
        return best != null ? best : "(layer)";
    }

    /** Clears the samplers (tests). */
    static void reset() {
        for (var m : SAMPLERS) m.clear();
    }
}
