package org.kylebeep.legacyconnector.compat.kubejs;

import java.lang.annotation.Annotation;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@code mods.*} add-on classes of MineTweaker 3 (1.7.10) and CraftTweaker 4 (1.12.2) for translated scripts: classes passed to
 * {@code MineTweakerAPI.registerClass} / {@code CraftTweakerAPI.registerClass}, plus the {@code @ZenClass}/{@code @ZenExpansion} classes the
 * legacy annotation tables list. Recorded by their ZenScript name; {@link Z} calls their static {@code @ZenMethod}s with converted arguments.
 *
 * <p>Also the undo list of a run: actions MineTweaker add-ons apply while translated scripts run (no native CraftTweaker to hand them to)
 * are undone in reverse order before the next run, as MineTweaker did on {@code /mt reload}. Plain Java: no KubeJS or Rhino types, since
 * the legacy API shims call in here whether or not KubeJS is installed.
 */
public final class ZenAddons {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ZenScript");

    /** version, then ZenScript name, then the class or (from an annotation table, not loaded yet) its name. */
    private static final Map<String, Map<String, Object>> CLASSES = new ConcurrentHashMap<>();
    /** version, then expanded type's simple name ({@code IItemStack}), then classes. */
    private static final Map<String, Map<String, Set<Object>>> EXPANSIONS = new ConcurrentHashMap<>();
    private static final Set<String> SCANNED = ConcurrentHashMap.newKeySet();

    private static final Deque<Runnable> UNDO = new ArrayDeque<>();
    private static volatile boolean running;
    private static int runs;

    private ZenAddons() {}

    // ------------------------------------------------------------------ registration

    /** A class an add-on registered ({@code registerClass}); its {@code @ZenClass}/{@code @ZenExpansion} annotation names it. */
    public static void register(String version, Class<?> type) {
        if (type == null) return;
        String zenClass = annotationValue(type, ".ZenClass");
        if (zenClass != null) CLASSES.computeIfAbsent(version, k -> new ConcurrentHashMap<>()).put(zenClass, type);
        String expansion = annotationValue(type, ".ZenExpansion");
        if (expansion != null) registerExpansion(version, expansion, type);
    }

    /** A {@code @ZenClass} found in an annotation table: loaded when a script first uses it. Not public: a script must not name classes here. */
    static void registerName(String version, String zenName, String className) {
        if (zenName == null || zenName.isBlank() || className == null) return;
        CLASSES.computeIfAbsent(version, k -> new ConcurrentHashMap<>()).putIfAbsent(zenName, className);
    }

    static void registerExpansion(String version, String expandedType, Object typeOrName) {
        if (expandedType == null || typeOrName == null) return;
        String simple = expandedType.substring(expandedType.lastIndexOf('.') + 1);
        EXPANSIONS.computeIfAbsent(version, k -> new ConcurrentHashMap<>()).computeIfAbsent(simple, k -> ConcurrentHashMap.newKeySet())
                .add(typeOrName);
    }

    /** The add-on class with that ZenScript name ({@code mods.thermalexpansion.Pulverizer}), or null. */
    public static Class<?> find(String version, String zenName) {
        scanOnce(version);
        Map<String, Object> byName = CLASSES.get(version);
        Object v = byName == null ? null : byName.get(zenName);
        if (v instanceof Class<?> c) return c;
        if (v instanceof String className) {
            Class<?> c = load(className);
            if (c != null) byName.put(zenName, c);
            else byName.remove(zenName);
            return c;
        }
        return null;
    }

    /** The expansion classes of a type ({@code IItemStack}). */
    static List<Class<?>> expansions(String version, String typeName) {
        scanOnce(version);
        Map<String, Set<Object>> byType = EXPANSIONS.get(version);
        Set<Object> set = byType == null ? null : byType.get(typeName);
        List<Class<?>> out = new ArrayList<>();
        if (set == null) return out;
        for (Object o : set) {
            Class<?> c = o instanceof Class<?> cl ? cl : load((String) o);
            if (c != null) out.add(c);
        }
        return out;
    }

    /** Registered ZenScript names, for reports. */
    public static Set<String> names(String version) {
        Map<String, Object> byName = CLASSES.get(version);
        return byName == null ? Set.of() : Set.copyOf(byName.keySet());
    }

    private static Class<?> load(String className) {
        for (ClassLoader loader : new ClassLoader[] {Thread.currentThread().getContextClassLoader(), ZenAddons.class.getClassLoader()}) {
            if (loader == null) continue;
            try {
                return Class.forName(className, false, loader);
            } catch (ClassNotFoundException | LinkageError ignored) {
                // next loader
            }
        }
        LOG.warn("ZenScript add-on class {} could not be loaded", className);
        return null;
    }

    static String annotationValue(java.lang.reflect.AnnotatedElement element, String suffix) {
        Annotation[] annotations;
        try {
            annotations = element.getDeclaredAnnotations();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        for (Annotation a : annotations) {
            if (!a.annotationType().getSimpleName().equals(suffix.substring(1))) continue; // ZenScript's annotations, matched by name
            try {
                Object value = a.annotationType().getMethod("value").invoke(a);
                return value instanceof String s && !s.isBlank() ? s : "";
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return "";
            }
        }
        return null;
    }

    /** True when the element carries an annotation whose type name ends with {@code suffix} ({@code .ZenMethod}). */
    static boolean annotated(java.lang.reflect.AnnotatedElement element, String suffix) {
        return annotationValue(element, suffix) != null;
    }

    /** Reads the legacy annotation tables of a version once: {@code @ZenClass} and {@code @ZenExpansion} classes of add-ons. */
    private static void scanOnce(String version) {
        if (!SCANNED.add(version)) return;
        try {
            if (!org.kylebeep.legacyconnector.core.LegacyMods.hasFamily(version)) return; // no mods of that version: no table to read
            if (version.startsWith("1.12")) Scan1122.scan();
            else if (version.startsWith("1.7")) Scan1710.scan();
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No {} annotation table for ZenScript add-ons: {}", version, e.toString());
        }
    }

    private static final String[] ZEN_CLASS = {"stanhebben.zenscript.annotations.ZenClass"};
    private static final String[] ZEN_EXPANSION = {"stanhebben.zenscript.annotations.ZenExpansion"};

    /** The 1.12.2 shim's annotation table ({@code ASMDataTable}); only loaded when a 1.12.2 script runs. */
    private static final class Scan1122 {
        static void scan() {
            var table = legacyconnector.v1_12_2.net.minecraftforge.fml.common.discovery.ASMDataTable.mcc$get();
            for (String a : ZEN_CLASS) {
                for (var d : table.getAll(a)) registerName("1.12.2", String.valueOf(d.getAnnotationInfo().get("value")), d.getClassName());
            }
            for (String a : ZEN_EXPANSION) {
                for (var d : table.getAll(a)) registerExpansion("1.12.2", String.valueOf(d.getAnnotationInfo().get("value")), d.getClassName());
            }
        }
    }

    private static final class Scan1710 {
        static void scan() {
            var table = legacyconnector.v1_7_10.cpw.mods.fml.common.discovery.ASMDataTable.mcc$get();
            for (String a : ZEN_CLASS) {
                for (String name : new String[] {a, "legacyconnector.v1_7_10." + a}) {
                    for (var d : table.getAll(name)) registerName("1.7.10", String.valueOf(d.getAnnotationInfo().get("value")), d.getClassName());
                }
            }
            for (String a : ZEN_EXPANSION) {
                for (String name : new String[] {a, "legacyconnector.v1_7_10." + a}) {
                    for (var d : table.getAll(name)) {
                        registerExpansion("1.7.10", String.valueOf(d.getAnnotationInfo().get("value")), d.getClassName());
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ runs and undo

    /** True while translated scripts run. */
    public static boolean running() {
        return running;
    }

    /** Which run this is (1 = the first since the game started). */
    static synchronized int runs() {
        return runs;
    }

    /**
     * An add-on applied an undoable action while translated scripts run: it is undone before the next run. Returns false when no run is
     * active (the action came from a mod's own lifecycle and stays).
     */
    public static boolean recordUndo(Runnable undo) {
        if (!running || undo == null) return false;
        synchronized (UNDO) {
            UNDO.push(undo);
        }
        return true;
    }

    /** Undoes the previous run's add-on actions (newest first) and starts a run. */
    static synchronized void beginRun() {
        int undone = 0;
        synchronized (UNDO) {
            while (!UNDO.isEmpty()) {
                Runnable r = UNDO.pop();
                try {
                    r.run();
                    undone++;
                } catch (RuntimeException | LinkageError e) {
                    LOG.warn("Undoing a ZenScript add-on action failed: {}", e.toString());
                }
            }
        }
        if (undone > 0) LOG.info("Undid {} ZenScript add-on action(s) of the previous script run", undone);
        runs++;
        running = true;
        BEFORE_RUN.forEach(Runnable::run);
    }

    static synchronized void endRun() {
        try {
            AFTER_RUN.forEach(Runnable::run); // what they apply still belongs to this run
        } finally {
            running = false;
        }
    }

    private static final List<Runnable> BEFORE_RUN = new java.util.concurrent.CopyOnWriteArrayList<>(), AFTER_RUN = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** Asks to be told of every run: before the first file and after the last one. */
    public static void aroundRuns(Runnable before, Runnable after) {
        BEFORE_RUN.add(before);
        AFTER_RUN.add(after);
    }
}
