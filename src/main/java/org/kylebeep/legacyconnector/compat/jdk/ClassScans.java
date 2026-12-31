package org.kylebeep.legacyconnector.compat.jdk;

import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * Class path scans of ClassGraph, the scanner some old mods bundle: one scan reads every class of the game and of all mods, and a mod that looks for the
 * implementations of each of its interfaces makes the same scan again and again while the game starts. A scan with the same settings, made by the
 * same class loaders, gives the same result as the one before (mounted jars do not change), so its result is handed out again instead. The mod's
 * {@code close()} gives it back; it is closed when nobody asked for it for a while. One user has it at a time, so closing it in a way not seen here
 * hurts nobody else, and meanwhile it is held weakly: one that is never closed goes with its user. The library is reached by reflection, since each mod brings its
 * own copy; a copy that looks different is simply scanned with. No game classes are referenced: this also runs in the legacy coremod pass.
 */
public final class ClassScans {
    private static final long KEEP_SECONDS = 30;

    /** A foreign object in a key: the same only when it is that very object. */
    private record Same(Object it) {
        @Override
        public boolean equals(Object o) {
            return o instanceof Same other && other.it == it;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(it);
        }
    }

    private static final class Kept {
        final List<Object> key;
        final WeakReference<Object> result;
        /** The result while nobody has it, null while it is lent. */
        Object free;
        long used;

        Kept(List<Object> key, Object result) {
            this.key = key;
            this.result = new WeakReference<>(result);
        }
    }

    private static final List<Kept> KEPT = new ArrayList<>();

    private ClassScans() {}

    /** {@code classGraph.scan()}, or the result of the same scan before. */
    public static Object scan(Object classGraph) {
        List<Object> key = null;
        try {
            key = key(classGraph, StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass().getClassLoader());
        } catch (ReflectiveOperationException | RuntimeException e) {
            // another version of the library: no result is shared
        }
        if (key == null) return call(classGraph, "scan");
        synchronized (KEPT) { // a second thread with the same scan waits for the first
            KEPT.removeIf(ClassScans::gone);
            for (Kept kept : KEPT) {
                if (kept.free == null || !kept.key.equals(key)) continue;
                Object result = kept.free;
                kept.free = null;
                return result;
            }
            Object result = call(classGraph, "scan");
            if (result == null || closed(result)) return result; // also a version of the library that does not say whether a result is closed
            KEPT.add(new Kept(key, result));
            return result;
        }
    }

    /** Closed past this class, or no longer held by the one who had it. */
    private static boolean gone(Kept kept) {
        Object result = kept.result.get();
        return result == null || closed(result);
    }

    /** How many results are known (for tests). */
    static int known() {
        synchronized (KEPT) {
            KEPT.removeIf(ClassScans::gone);
            return KEPT.size();
        }
    }

    /** {@code result.close()} of the caller: the result stays open while it may be asked for again. */
    public static void close(Object result) {
        synchronized (KEPT) {
            for (Kept kept : KEPT) {
                if (kept.result.get() != result) continue;
                kept.free = result;
                kept.used = System.nanoTime();
                later();
                return;
            }
        }
        call(result, "close");
    }

    private static void later() {
        CompletableFuture.delayedExecutor(KEEP_SECONDS + 1, TimeUnit.SECONDS).execute(() -> release(KEEP_SECONDS));
    }

    /** Closes the results nobody uses that were given back at least {@code seconds} ago. */
    static void release(long seconds) {
        List<Object> done = new ArrayList<>();
        synchronized (KEPT) {
            KEPT.removeIf(ClassScans::gone);
            for (var it = KEPT.iterator(); it.hasNext(); ) {
                Kept kept = it.next();
                if (kept.free == null || System.nanoTime() - kept.used < TimeUnit.SECONDS.toNanos(seconds)) continue;
                it.remove();
                done.add(kept.free);
            }
        }
        for (Object result : done) if (!closed(result)) call(result, "close");
    }

    private static Object call(Object target, String name) {
        try {
            Method method = Declared.publicMethod(target.getClass(), name);
            return ModuleReaders.invoke(method, target);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw thrown(e.getCause() == null ? e : e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> RuntimeException thrown(Throwable e) throws T {
        throw (T) e;
    }

    /** Whether the result was closed past this class (by the library itself, or through another type); true when it cannot be told. */
    private static boolean closed(Object result) {
        try {
            Field field = result.getClass().getDeclaredField("closed");
            Object value = ModuleReaders.read(field, result);
            return value instanceof java.util.concurrent.atomic.AtomicBoolean b ? b.get() : Boolean.TRUE.equals(value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return true;
        }
    }

    /** Everything the scanner was set to, with the class loaders it starts from. */
    static List<Object> key(Object classGraph, ClassLoader caller) throws ReflectiveOperationException {
        String name = classGraph.getClass().getName();
        List<Object> out = new ArrayList<>();
        out.add(new Same(classGraph.getClass()));
        out.add(new Same(caller));
        out.add(new Same(Thread.currentThread().getContextClassLoader()));
        describe(classGraph, name.substring(0, name.lastIndexOf('.')), out, Collections.newSetFromMap(new IdentityHashMap<>()));
        return out;
    }

    private static void describe(Object o, String library, List<Object> out, Set<Object> seen) throws ReflectiveOperationException {
        if (o == null || o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Character || o instanceof Enum<?>) {
            out.add(o == null ? "null" : o);
        } else if (o instanceof java.util.regex.Pattern pattern) {
            out.add(pattern.pattern());
        } else if (o instanceof java.util.concurrent.atomic.AtomicBoolean b) {
            out.add(b.get());
        } else if (!seen.add(o)) {
            out.add("again");
        } else if (o instanceof Map<?, ?> map) {
            describe(map.keySet(), library, out, seen);
            describe(map.values(), library, out, seen);
        } else if (o instanceof Collection<?> all) {
            out.add(all.size());
            for (Object each : all) describe(each, library, out, seen);
        } else if (o.getClass().isArray()) {
            int n = Array.getLength(o);
            out.add(n);
            for (int i = 0; i < n; i++) describe(Array.get(o, i), library, out, seen);
        } else if (o.getClass().getName().startsWith(library) || o.getClass().getName().startsWith("nonapi." + library)) {
            for (Class<?> c = o.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
                for (Field field : c.getDeclaredFields()) {
                    // its helper for reflective calls holds caches, no settings
                    if (Modifier.isStatic(field.getModifiers()) || field.getType().getSimpleName().startsWith("Reflection")) continue;
                    out.add(field.getName());
                    describe(ModuleReaders.read(field, o), library, out, seen);
                }
            }
        } else {
            out.add(new Same(o));
        }
    }
}
