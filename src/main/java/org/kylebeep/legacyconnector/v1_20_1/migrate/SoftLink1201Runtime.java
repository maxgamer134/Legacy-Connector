package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Called by the stand-ins the loader's soft link ({@code SoftLink1201}) puts where a Forge 1.20.1 mod references a Minecraft 1.21.1 or NeoForge
 * symbol that does not exist. The loader picks the treatment from the member's shape (see {@code SoftShape1201}):
 * <ul>
 *   <li>{@link #note}: a fluent method; the receiver is returned; one warning per symbol;</li>
 *   <li>{@link #noop}: a void member does nothing;</li>
 *   <li>{@link #defaulted}: a pure query answers its empty/zero default (the loader pushes the value; the empty collections come from here);</li>
 *   <li>{@link #lost}: a member that writes or reads data: an error once per member and mod, and the call goes on;</li>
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
        if (s == null) strict = s = "strict".equalsIgnoreCase(org.kylebeep.legacyconnector.core.flags.Flags.SOFTLINK.get(""));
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

    /**
     * A statement of a mixin's static initializer failed (the loader's {@code MixinStaticInit1201} guards those that read a stand-in): it is left out, the game
     * class it was merged into still loads.
     */
    public static void initFailed(Throwable failure, String mixin) {
        if (failure instanceof VirtualMachineError fatal && !(failure instanceof StackOverflowError)) throw fatal;
        LOG.warn("A static value that mixin {} adds to a game class cannot be made here and is left out: {}", mixin.replace('/', '.'), failure.toString());
    }

    /**
     * A mod's hook in a class of an installed library threw (the loader's {@code LibraryHookGuard1201}): when it was for something the installed build or 1.21.1
     * lacks, the hook is left out and reported once; anything else is thrown on.
     */
    public static void hookFailed(Throwable failure, String hook) {
        boolean lacks = false;
        Throwable t = failure;
        for (int i = 0; t != null && i < 16 && !lacks; i++, t = t.getCause()) lacks = t instanceof SoftLinkException || t instanceof LinkageError && !(t instanceof ExceptionInInitializerError);
        if (!lacks) SoftLink1201Runtime.<RuntimeException>rethrow(failure);
        if (SEEN.add("hook " + hook)) LOG.warn("The hook {} cannot run here and is left out: {}", hook.replace('/', '.'), failure.toString());
    }

    /** A mod's hook in one of 1.16's biome layers threw (the loader's {@code LibraryHookGuard1201}): said once per hook and cause, the other mods' hooks go on. */
    public static void layerHookFailed(Throwable failure, String hook) {
        if (failure instanceof VirtualMachineError fatal && !(failure instanceof StackOverflowError)) throw fatal;
        if (SEEN.add("layer " + hook + " " + failure)) LOG.warn("The hook {} of a biome layer failed; the layer goes on without it", hook.replace('/', '.'), failure);
    }

    /**
     * A mod's own object in place of one the game makes could not be made (the loader's {@code RedirectedNew1201}): said once per handler and cause, and the
     * game's object is made instead.
     */
    public static void redirectFailed(Throwable failure, String hook) {
        if (failure instanceof VirtualMachineError fatal && !(failure instanceof StackOverflowError)) throw fatal;
        Throwable root = failure;
        for (int i = 0; i < 16 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
        if (SEEN.add("redirect " + hook + " " + root)) LOG.warn("The hook {} could not make the mod's own object, the game's is used instead: {} ({})",
                hook.replace('/', '.'), failure.toString(), root.toString());
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void rethrow(Throwable failure) throws T {
        throw (T) failure;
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

    /**
     * A member that writes or reads data, which 1.21.1 lacks: what it was to write or read is not kept, and that is said. It does not throw: the game saves a
     * chunk, a player or a level's data as a whole, and the rest of it would be lost as well.
     */
    public static void lost(String site) {
        Site s = count(site, "not kept");
        org.kylebeep.legacyconnector.core.degraded.LostData.note(s.owner, s.symbol.replace('/', '.'));
        if (strict()) throw new SoftLinkException(s.owner, s.symbol.replace('/', '.'), message(s.owner, s.symbol) + " (strict soft-link mode)");
    }

    /** What a member answers that was to give data to be written. */
    public static net.minecraft.nbt.CompoundTag emptyTag() {
        return new net.minecraft.nbt.CompoundTag();
    }

    public static com.google.gson.JsonObject emptyJson() {
        return new com.google.gson.JsonObject();
    }

    /** A read of a field that 1.21.1 lacks and the mod never writes: the loader leaves the type's default (counted per mod and field, never thrown). */
    public static void fieldDefaulted(String site) {
        count(site, "default");
    }

    private static void degrade(String site, String kind) {
        Site s = count(site, kind);
        if (strict()) throw new SoftLinkException(s.owner, s.symbol.replace('/', '.'), message(s.owner, s.symbol) + " (strict soft-link mode)");
    }

    private static Site count(String site, String kind) {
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
                    () -> "member missing in 1.21.1, " + s.kind + " (the mod was built for " + builtFor(s.owner) + ")");
        } catch (RuntimeException ignored) {
            // counting must never break the mod
        }
        return s;
    }

    /** The mod whose translated code called the runtime (first mod frame, a mixin handler merged into a game class included), else "?". */
    public static String callerMod() {
        try {
            return StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk(frames -> frames
                    .map(f -> ModOwners1201.ofEitherLoader(f.getDeclaringClass(), f.getMethodName())).filter(m -> m != null).findFirst().orElse("?"));
        } catch (RuntimeException | LinkageError e) {
            return "?";
        }
    }

    /** The Minecraft version of the jar the user installed, for a message: any of the versions the 1.20.1 pipeline hosts, of Forge or Fabric. */
    private static String builtFor(String mod) {
        return "?".equals(mod) ? "an older Minecraft version" : org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.sourceVersion(mod);
    }

    private static String message(String mod, String symbol) {
        return "Legacy Connector: mod '" + mod + "' uses " + symbol.replace('/', '.')
                + ", in a form that Minecraft 1.21.1 / NeoForge does not have (the class or the member signature the mod was built against in " + builtFor(mod) + " is missing; the class itself may still exist); the feature that needs it is unavailable";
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
        try {
            Degraded.note(Degraded.Category.SOFT_LINK, mod, symbol.replace('/', '.'), () -> "member missing in 1.21.1, thrown (the mod was built for " + builtFor(mod) + ")");
        } catch (RuntimeException ignored) {
            // counting must never hide the exception itself
        }
        return new SoftLinkException(mod, symbol.replace('/', '.'), message(mod, symbol));
    }

    /*
     * The side store of soft-linked fields a mod both writes and reads: a field the 1.21.1 class no longer has (a screen's layout ints the mod sets
     * in init() and reads in render()). The loader turns each write into a set and each read into a get of the same symbol, so the mod reads back
     * what it wrote on that object, and the field's default before any write, as a field of its own would give. Receivers are weak keys by identity
     * (nothing kept alive by the store, an object's equals is never asked); a static field has one slot. Fields the mod only reads keep the plain
     * default from the loader: this store is not involved.
     */
    private static final ConcurrentMap<String, ConcurrentMap<Object, Object>> FIELD_STORE = new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, Object> STATIC_STORE = new ConcurrentHashMap<>();
    private static final Object NULL_VALUE = new Object();

    private static Object stored(Object receiver, String symbol) {
        Object v;
        if (receiver == null) v = STATIC_STORE.get(symbol);
        else {
            ConcurrentMap<Object, Object> m = FIELD_STORE.get(symbol);
            v = m == null ? null : m.get(receiver);
        }
        return v;
    }

    private static void store(Object receiver, Object value, String symbol) {
        Object v = value == null ? NULL_VALUE : value;
        if (receiver == null) STATIC_STORE.put(symbol, v);
        else FIELD_STORE.computeIfAbsent(symbol, k -> new com.google.common.collect.MapMaker().weakKeys().makeMap()).put(receiver, v);
    }

    /** A stored int-like field (boolean, byte, char, short, int): what the mod wrote on {@code receiver} (null: the static slot), else 0. */
    public static int fieldGetI(Object receiver, String symbol) {
        return stored(receiver, symbol) instanceof Integer i ? i : 0;
    }

    public static void fieldSetI(Object receiver, int value, String symbol) {
        store(receiver, value, symbol);
    }

    public static long fieldGetJ(Object receiver, String symbol) {
        return stored(receiver, symbol) instanceof Long l ? l : 0L;
    }

    public static void fieldSetJ(Object receiver, long value, String symbol) {
        store(receiver, value, symbol);
    }

    public static float fieldGetF(Object receiver, String symbol) {
        return stored(receiver, symbol) instanceof Float f ? f : 0F;
    }

    public static void fieldSetF(Object receiver, float value, String symbol) {
        store(receiver, value, symbol);
    }

    public static double fieldGetD(Object receiver, String symbol) {
        return stored(receiver, symbol) instanceof Double d ? d : 0D;
    }

    public static void fieldSetD(Object receiver, double value, String symbol) {
        store(receiver, value, symbol);
    }

    /** A stored reference field: what the mod wrote (a null it wrote included), else {@code fallback} (the loader's default: null, an empty array, a tag key). */
    public static Object fieldGetL(Object receiver, String symbol, Object fallback) {
        Object v = stored(receiver, symbol);
        return v == null ? fallback : v == NULL_VALUE ? null : v;
    }

    public static void fieldSetL(Object receiver, Object value, String symbol) {
        store(receiver, value, symbol);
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
