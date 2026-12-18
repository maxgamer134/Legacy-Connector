package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.kylepitcock.legacyconnector.core.degraded.Degraded;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Called by the stand-ins the loader's soft link ({@code SoftLink1201}) puts where a Forge 1.20.1 mod references a Minecraft 1.21.1 or NeoForge
 * symbol that does not exist. The loader picks the treatment from the member's shape (see {@code SoftShape1201}):
 * <ul>
 *   <li>{@link #note}: a fluent method; the receiver is returned; one warning per symbol;</li>
 *   <li>{@link #noop}: a void member does nothing;</li>
 *   <li>{@link #defaulted}: a pure query answers its empty/zero default (the loader pushes the value; the empty collections come from here);</li>
 *   <li>{@link #fail}: throws a {@link SoftLinkException} naming mod and member.</li>
 * </ul>
 * noop and defaulted are counted per mod and member ({@link Degraded.Category#SOFT_LINK}, listed in {@code legacyconnector-degraded.txt}) and
 * warn once per member and mod. With {@code -Dlegacyconnector.softlink=strict} they throw instead (our own tests, so a regression stays visible);
 * the counts are kept in both modes.
 */
public final class SoftLink1201Runtime {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SoftLink");
    private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();
    private static final AtomicInteger LOGGED = new AtomicInteger();
    private static final int MAX_LOGGED = 200;
    private static final String SEP = " @ ";
    private static volatile Boolean strict;

    private static final class Site {
        final String owner;
        final String symbol;
        final String kind;
        final AtomicLong count = new AtomicLong();

        Site(String owner, String symbol, String kind) {
            this.owner = owner;
            this.symbol = symbol;
            this.kind = kind;
        }
    }

    private static final ConcurrentHashMap<String, Site> SITES = new ConcurrentHashMap<>();

    private SoftLink1201Runtime() {}

    public static boolean strict() {
        Boolean s = strict;
        if (s == null) strict = s = "strict".equalsIgnoreCase(org.kylepitcock.legacyconnector.core.flags.Flags.SOFTLINK.get(""));
        return s;
    }

    /** Tests: force the mode (null: read the property again). */
    public static void setStrictForTests(Boolean value) {
        strict = value;
    }

    /** A stand-in that keeps the stack of the original instruction: always throws. {@code site} is {@code symbol} or {@code symbol @ class}. */
    public static void fail(String site) {
        throw unresolvedSite(site);
    }

    /** A fluent stand-in: logged once per symbol; the receiver stays the result. */
    public static void note(String symbol) {
        if (SEEN.add(symbol)) {
            int n = LOGGED.incrementAndGet();
            if (n <= MAX_LOGGED) LOG.warn("Soft-linked symbol ignored (first time, no effect): {}{}", symbol.replace('/', '.'),
                    n == MAX_LOGGED ? " (further symbols are no longer logged)" : "");
        }
    }

    /** A void member of 1.20.1 that 1.21.1 lacks: does nothing (counted per mod and member). */
    public static void noop(String site) {
        degrade(site, "no-op");
    }

    /** A pure query that 1.21.1 lacks: the loader leaves its empty/zero/null default (counted per mod and member). */
    public static void defaulted(String site) {
        degrade(site, "default");
    }

    private static void degrade(String site, String kind) {
        Site found = SITES.get(site);
        if (found == null) {
            int at = site.indexOf(SEP);
            String symbol = at < 0 ? site : site.substring(0, at);
            String owner = callerMod();
            found = SITES.computeIfAbsent(site, k -> new Site(owner, symbol, kind));
        }
        final Site s = found;
        s.count.incrementAndGet();
        try {
            Degraded.note(Degraded.Category.SOFT_LINK, s.owner, s.symbol.replace('/', '.'),
                    () -> "member missing in 1.21.1, " + s.kind + " (the mod was built for 1.20.1)");
        } catch (RuntimeException ignored) {
            // counting must never break the mod
        }
        if (strict()) throw new SoftLinkException(s.owner, s.symbol.replace('/', '.'), message(s.owner, s.symbol) + " (strict soft-link mode)");
    }

    /** The mod whose translated code called the runtime (first mod frame, a mixin handler merged into a game class included), else "?". */
    private static String callerMod() {
        try {
            return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                    .map(f -> ModOwners1201.of(f.getDeclaringClass(), f.getMethodName())).filter(m -> m != null).findFirst().orElse("?"));
        } catch (RuntimeException | LinkageError e) {
            return "?";
        }
    }

    private static String message(String mod, String symbol) {
        return "Legacy Connector: mod '" + mod + "' uses " + symbol.replace('/', '.')
                + ", in a form that Minecraft 1.21.1 / NeoForge does not have (the class or the member signature the mod was built against in 1.20.1 is missing; the class itself may still exist); the feature that needs it is unavailable";
    }

    private static SoftLinkException unresolvedSite(String site) {
        int at = site.indexOf(SEP);
        String symbol = at < 0 ? site : site.substring(0, at);
        String mod = callerMod();
        if (SEEN.add(symbol + "|" + mod)) {
            int n = LOGGED.incrementAndGet();
            if (n <= MAX_LOGGED) LOG.warn("Soft-linked symbol executed (first time): {} in mod {}{}", symbol.replace('/', '.'), mod,
                    n == MAX_LOGGED ? " (further symbols are no longer logged)" : "");
        }
        return new SoftLinkException(mod, symbol.replace('/', '.'), message(mod, symbol));
    }

    public static UnsupportedOperationException unresolved(String symbol) {
        return unresolvedSite(symbol);
    }

    public static List<Object> emptyList() {
        return new ArrayList<>();
    }

    public static Set<Object> emptySet() {
        return new HashSet<>();
    }

    public static Map<Object, Object> emptyMap() {
        return new HashMap<>();
    }

    /** Number of distinct stubbed symbols executed so far. */
    public static int executedSymbols() {
        return SEEN.size() + SITES.size();
    }

    /** No-op and default stand-ins executed so far, per mod: {@code mod -> [distinct members, total executions]}. */
    public static Map<String, long[]> countsByMod() {
        Map<String, long[]> out = new TreeMap<>();
        for (Site s : SITES.values()) {
            long[] c = out.computeIfAbsent(s.owner, k -> new long[2]);
            c[0]++;
            c[1] += s.count.get();
        }
        return out;
    }

    /** Clears the counters (tests). */
    public static void resetForTests() {
        SEEN.clear();
        SITES.clear();
        LOGGED.set(0);
    }

    private static final Set<String> CONTAINED = ConcurrentHashMap.newKeySet();

    /**
     * An entity's tick threw {@code e}: when a soft link of a translated mod is behind it, the entity is removed (logged once per mod and member) and
     * true is returned so the server keeps running; false leaves the exception to vanilla's crash report.
     */
    public static boolean containEntityTick(net.minecraft.world.entity.Entity entity, Throwable e) {
        SoftLinkException soft = null;
        Throwable c = e;
        for (int i = 0; c != null && i < 16; i++, c = c.getCause() == c ? null : c.getCause()) {
            if (c instanceof SoftLinkException s) {
                soft = s;
                break;
            }
        }
        if (soft == null) return false;
        if (CONTAINED.add(soft.mod() + "|" + soft.symbol())) {
            LOG.error("Entity {} of mod '{}' was removed: its tick needs {}, which Minecraft 1.21.1 does not have; the server keeps running (more entities of this kind "
                    + "are removed silently)", net.minecraft.world.entity.EntityType.getKey(entity.getType()), soft.mod(), soft.symbol());
        }
        entity.discard();
        return true;
    }
}
