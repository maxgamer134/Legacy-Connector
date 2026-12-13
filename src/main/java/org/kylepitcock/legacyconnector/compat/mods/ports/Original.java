package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Runs the original of a method a port fix wrapped ({@code loader/.../compat/ports/Wrap}: the mod's own body, renamed to
 * {@code name + "$lcOriginal"}). Lookups are cached per class, name and argument count.
 */
public final class Original {
    /** The suffix {@code Wrap.SUFFIX} gives the wrapped original. */
    private static final String SUFFIX = "$lcOriginal";
    private static final ConcurrentHashMap<String, Method> METHODS = new ConcurrentHashMap<>();

    private Original() {}

    /** Calls the original instance method {@code name} of {@code self}'s class or a superclass. */
    public static Object call(Object self, String name, Object... args) {
        return invoke(self.getClass(), self, name, args);
    }

    /** Calls the original static method {@code name} of {@code owner}. */
    public static Object callStatic(Class<?> owner, String name, Object... args) {
        return invoke(owner, null, name, args);
    }

    private static Object invoke(Class<?> start, Object self, String name, Object[] args) {
        Method m = METHODS.computeIfAbsent(start.getName() + '#' + name + '/' + args.length, k -> {
            for (Class<?> c = start; c != null; c = c.getSuperclass()) {
                for (Method found : c.getDeclaredMethods()) {
                    if (found.getName().equals(name + SUFFIX) && found.getParameterCount() == args.length) {
                        found.setAccessible(true);
                        return found;
                    }
                }
            }
            throw new IllegalStateException("no wrapped method " + name + " in " + start.getName());
        });
        try {
            return m.invoke(self, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (InvocationTargetException e) {
            throw Original.<RuntimeException>sneaky(e.getCause());
        }
    }

    /** Rethrows what the original threw, checked exceptions included (the wrapper declares the same ones). */
    @SuppressWarnings("unchecked")
    private static <T extends Throwable> T sneaky(Throwable t) throws T {
        throw (T) t;
    }
}
