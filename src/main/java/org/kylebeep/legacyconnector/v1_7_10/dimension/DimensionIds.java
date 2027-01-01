package org.kylebeep.legacyconnector.v1_7_10.dimension;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Dimension and provider type ids that two mods both picked. 1.7.10 had one global int space: a pack whose mods' configs named the same id
 * crashed with Forge's "One is already registered". Here a dimension is its provider class's mod plus the id that mod registered, so two
 * mods may both own id 7:
 *
 * <ul>
 *   <li>The first mod keeps id 7 as its internal id, so a pack without conflicts behaves exactly as before (keys, saves, names).</li>
 *   <li>A later mod registering 7 gets a hidden internal id ({@link #HIDDEN_BASE} and up), derived from its mod id and 7, so it is the same
 *       on every start and on both sides. The layer's tables, levels and generators use internal ids; mods never see a hidden one: providers
 *       carry the mod's own id in {@code dimensionId}, entities report it in {@code dimension}.</li>
 *   <li>An id that mods hand back to the API ({@code getWorld(7)}, {@code travelToDimension(7)}) is mapped back here. Only an id two mods own
 *       needs the caller: the first class on the stack that belongs to one of the owners decides; nobody's code on the stack (the layer,
 *       commands) means the first owner. Ids without a conflict are a map lookup.</li>
 * </ul>
 *
 * The level key of a hidden dimension is its configured name, else {@code <mod>:dim/<id>}; {@code legacyconnector:dim/<id>} stays the
 * first owner's.
 */
public final class DimensionIds {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    /** First hidden internal id: far above any id a 1.7.10 config used. */
    public static final int HIDDEN_BASE = 0x40000000;

    private DimensionIds() {}

    /** One owner's claim on a legacy id. */
    public record Claim(String owner, int legacy, int internal) {}

    /** A table of claims: dimensions or provider types. */
    public static final class Table {
        private final String what;
        private final Map<Integer, List<Claim>> byLegacy = new ConcurrentHashMap<>();
        private final Map<Integer, Claim> byInternal = new ConcurrentHashMap<>();

        Table(String what) {
            this.what = what;
        }

        /** Records the first owner of a legacy id (internal = legacy). */
        public void first(int id, String owner) {
            Claim c = new Claim(norm(owner), id, id);
            byLegacy.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(0, c);
            byInternal.put(id, c);
        }

        /** True if {@code owner} already holds legacy id {@code id} (the same mod registering it twice: Forge's error stays). */
        public boolean holds(int id, String owner) {
            List<Claim> list = byLegacy.get(id);
            if (list == null) return false;
            for (Claim c : list) if (sameOwner(c.owner, owner)) return true;
            return false;
        }

        /** A hidden internal id for {@code owner}'s claim on {@code id}, which another mod holds. */
        public synchronized int hide(int id, String owner, java.util.function.IntPredicate used) {
            String o = norm(owner);
            int h = HIDDEN_BASE + Math.floorMod((o + ":" + id).hashCode(), 0x10000000);
            while (byInternal.containsKey(h) || used.test(h)) h = h + 1 < 0 ? HIDDEN_BASE : h + 1;
            Claim c = new Claim(o, id, h);
            byLegacy.computeIfAbsent(id, k -> new CopyOnWriteArrayList<>()).add(c);
            byInternal.put(h, c);
            List<Claim> all = byLegacy.get(id);
            LOG.info("Two mods use {} id {} ({}): {} gets it as hidden id {}; the mods still see {}", what, id,
                    all.stream().map(Claim::owner).toList(), o, h, id);
            return h;
        }

        public void remove(int internal) {
            Claim c = byInternal.remove(internal);
            if (c == null) return;
            List<Claim> list = byLegacy.get(c.legacy);
            if (list != null) {
                list.remove(c);
                if (list.isEmpty()) byLegacy.remove(c.legacy);
            }
        }

        /** The id mods see for internal id {@code internal}. */
        public int legacyOf(int internal) {
            if (internal < HIDDEN_BASE) return internal;
            Claim c = byInternal.get(internal);
            return c == null ? internal : c.legacy;
        }

        /** The owner of a hidden internal id, else null. */
        public String hiddenOwner(int internal) {
            if (internal < HIDDEN_BASE) return null;
            Claim c = byInternal.get(internal);
            return c == null ? null : c.owner;
        }

        /** True when more than one mod owns legacy id {@code id}. */
        public boolean shared(int id) {
            List<Claim> list = byLegacy.get(id);
            return list != null && list.size() > 1;
        }

        /** The internal id of legacy id {@code id} as {@code owner} means it (null owner: the caller on the stack). */
        public int resolve(int id, String owner) {
            if (id >= HIDDEN_BASE) return id;
            List<Claim> list = byLegacy.get(id);
            if (list == null || list.size() < 2) return id;
            String o = owner != null ? norm(owner) : caller(list);
            if (o != null) for (Claim c : list) if (o.equals(c.owner)) return c.internal;
            if (o != null) for (Claim c : list) if (sameOwner(o, c.owner)) return c.internal;
            return list.get(0).internal;
        }

        /** The internal id of legacy id {@code id} for an object of {@code cls} (a provider asking for its own dimension). */
        public int resolveFor(Class<?> cls, int id) {
            if (id >= HIDDEN_BASE || !shared(id)) return id;
            return resolve(id, ownerOf(cls));
        }
    }

    public static final Table DIMENSIONS = new Table("dimension");
    public static final Table TYPES = new Table("provider type");

    /** The legacy mod id of a class from a legacy mod's jar, else null (the layer, Minecraft, NeoForge, the JDK). */
    public static String ownerOf(Class<?> cls) {
        return cls == null ? null : OWNER.get(cls);
    }

    private static final ClassValue<String> OWNER = new ClassValue<>() {
        @Override
        protected String computeValue(Class<?> type) {
            String n = type.getName();
            if (n.startsWith("java.") || n.startsWith("jdk.") || n.startsWith("sun.") || n.startsWith("legacyconnector.")
                    || n.startsWith("org.kylebeep.") || n.startsWith("net.minecraft.") || n.startsWith("net.neoforged.")
                    || n.startsWith("com.mojang.") || n.startsWith("org.openjdk.nashorn.")) return null;
            try {
                for (var record : org.kylebeep.legacyconnector.core.LegacyMods.all()) {
                    Class<?> main = record.mainClass;
                    if (main == null) continue;
                    boolean same = type.getModule().isNamed() ? main.getModule() == type.getModule() : main.getClassLoader() == type.getClassLoader();
                    if (same) return norm(record.legacyId);
                }
            } catch (RuntimeException | LinkageError e) {
                // unknown
            }
            return null;
        }
    };

    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    /** The owner among {@code claims} whose code is nearest on the stack, else null. */
    private static String caller(List<Claim> claims) {
        return WALKER.walk(frames -> frames.map(f -> ownerOf(f.getDeclaringClass())).filter(o -> {
            if (o == null) return false;
            for (Claim c : claims) if (sameOwner(o, c.owner)) return true;
            return false;
        }).findFirst().orElse(null));
    }

    /** The legacy mod whose code is nearest on the stack, else null. */
    public static String callerMod() {
        return WALKER.walk(frames -> frames.map(f -> ownerOf(f.getDeclaringClass())).filter(java.util.Objects::nonNull).findFirst().orElse(null));
    }

    /** Pairs of mod ids and whether one jar holds both. */
    private static final Map<List<String>, Boolean> ONE_JAR = new ConcurrentHashMap<>();

    /**
     * Whether two mod ids are one owner: the same mod, or two mods of one jar. Which of a jar's mods registers an id depends on the moment (the one
     * loading) and which asks can only be told as "this jar's", so a core mod's planets are its planet mod's too.
     */
    public static boolean sameOwner(String a, String b) {
        if (a == null || b == null) return false;
        if (a.equalsIgnoreCase(b)) return true;
        List<String> pair = List.of(norm(a), norm(b));
        Boolean known = ONE_JAR.get(pair);
        if (known != null) return known;
        var first = org.kylebeep.legacyconnector.core.LegacyMods.byLegacyId(a);
        var second = org.kylebeep.legacyconnector.core.LegacyMods.byLegacyId(b);
        if (first == null || second == null || first.mainClass == null || second.mainClass == null) return false; // not known yet
        boolean same = oneJar(first.mainClass, second.mainClass);
        ONE_JAR.put(pair, same);
        return same;
    }

    static boolean oneJar(Class<?> a, Class<?> b) {
        return a.getModule().isNamed() ? a.getModule() == b.getModule() : !b.getModule().isNamed() && a.getClassLoader() == b.getClassLoader();
    }

    static String norm(String owner) {
        return owner == null ? null : owner.toLowerCase(Locale.ROOT);
    }
}
