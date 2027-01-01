package org.kylebeep.legacyconnector.core.degraded;

import java.util.concurrent.ConcurrentHashMap;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.MovedClasses;

/** The owning mod of a legacy class, by the jar (its module, {@link MovedClasses}) or class loader the class came from (cached). */
public final class DegradedOwners {
    private static final ConcurrentHashMap<Object, LegacyModRecord> BY_LOADER = new ConcurrentHashMap<>();

    private DegradedOwners() {}

    /** The legacy id of the mod whose jar (module) or class loader holds {@code cls}; else the package root of the class name; never null. */
    public static String of(Class<?> cls) {
        if (cls == null) return Degraded.OTHER;
        String mod = ofMod(cls);
        return mod != null ? mod : ofClassName(cls.getName());
    }

    /** The legacy id of the mod whose jar (module) or class loader holds {@code cls}, or null when no mod owns it (JDK, game, layer classes). */
    public static String ofMod(Class<?> cls) {
        LegacyModRecord mod = recordOf(cls);
        return mod == null ? null : mod.legacyId;
    }

    /** The mod whose jar holds {@code cls}, or null. Two versions of one mod share the legacy id, not the jar: only the record tells them apart. */
    public static LegacyModRecord recordOf(Class<?> cls) {
        if (cls == null) return null;
        try {
            ClassLoader loader = cls.getClassLoader();
            if (loader == null || cls.getModule() == DegradedOwners.class.getModule()) return null;
            // FML puts every mod jar in one module layer with a shared class loader, so a jar is told apart by its module
            Object key = cls.getModule().isNamed() ? cls.getModule() : loader;
            if (key == loader && loader == DegradedOwners.class.getClassLoader()) return null; // unnamed module of the layer's own loader
            // classes of several jars can be in one module: each jar has its own answer, whichever is asked for first
            String moved = MovedClasses.jarOf(cls);
            if (moved != null) key = new Moved(cls.getModule(), moved);
            LegacyModRecord cached = BY_LOADER.get(key);
            if (cached == null) {
                for (LegacyModRecord m : LegacyMods.all()) {
                    if (m.mainClass != null && m.holds(cls)) {
                        cached = m;
                        break;
                    }
                }
                // a miss is not cached: mods are still being registered early on
                if (cached != null) BY_LOADER.put(key, cached);
            }
            return cached;
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private record Moved(Module module, String jar) {}

    /**
     * The mod earlier builds took for the owner ({@link LegacyModRecord#formerOwner}), for names that saved worlds hold and that have no alias: the same class
     * gets the same name as before.
     */
    public static LegacyModRecord formerRecordOf(Class<?> cls) {
        if (cls == null || cls.getClassLoader() == null || cls.getModule() == DegradedOwners.class.getModule()) return null;
        return LegacyModRecord.formerOwner(cls);
    }

    /** The mod of an instance (its class). */
    public static String ofInstance(Object o) {
        return o == null ? Degraded.OTHER : of(o.getClass());
    }

    /** A class name reduced to its first three package segments, for classes no mod claims. */
    public static String ofClassName(String className) {
        if (className == null) return Degraded.OTHER;
        int dots = 0;
        for (int i = 0; i < className.length(); i++) {
            if (className.charAt(i) == '.' && ++dots == 3) return className.substring(0, i);
        }
        return className;
    }
}
