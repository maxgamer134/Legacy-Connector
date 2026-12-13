package org.kylepitcock.legacyconnector.compat.mods.ports;

import java.lang.reflect.Field;
import java.util.concurrent.ConcurrentHashMap;

/** Field access for the port-fix hooks, which cannot name the mods' classes at compile time. Lookups are cached per class and name. */
public final class Reflect {
    private static final ConcurrentHashMap<String, Field> FIELDS = new ConcurrentHashMap<>();

    private Reflect() {}

    public static Field field(Class<?> cls, String name) {
        return FIELDS.computeIfAbsent(cls.getName() + '#' + name, k -> {
            for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return f;
                } catch (NoSuchFieldException e) {
                    // look in the superclass
                }
            }
            throw new IllegalStateException("no field " + name + " in " + cls.getName());
        });
    }

    private static final ConcurrentHashMap<String, java.lang.reflect.Method> METHODS = new ConcurrentHashMap<>();

    /** Calls the instance method {@code name} with one argument of type {@code argType}, looked up in the class hierarchy. */
    public static Object call(Object self, String name, Class<?> argType, Object arg) {
        java.lang.reflect.Method m = METHODS.computeIfAbsent(self.getClass().getName() + '#' + name + '(' + argType.getName(), k -> {
            for (Class<?> c = self.getClass(); c != null; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method found = c.getDeclaredMethod(name, argType);
                    found.setAccessible(true);
                    return found;
                } catch (NoSuchMethodException e) {
                    // look in the superclass
                }
            }
            throw new IllegalStateException("no method " + name + " in " + self.getClass().getName());
        });
        try {
            return m.invoke(self, arg);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    /**
     * Calls the method {@code name(types)} of {@code self} (an instance method, looked up in the class hierarchy, private ones included)
     * or, when {@code self} is a {@link Class}, the static method of that class.
     */
    public static Object invoke(Object self, String name, Class<?>[] types, Object... args) {
        Class<?> start = self instanceof Class<?> c ? c : self.getClass();
        StringBuilder key = new StringBuilder(start.getName()).append('#').append(name).append('(');
        for (Class<?> t : types) key.append(t.getName()).append(',');
        java.lang.reflect.Method m = METHODS.computeIfAbsent(key.toString(), k -> {
            for (Class<?> c = start; c != null; c = c.getSuperclass()) {
                try {
                    java.lang.reflect.Method found = c.getDeclaredMethod(name, types);
                    found.setAccessible(true);
                    return found;
                } catch (NoSuchMethodException e) {
                    // look in the superclass
                }
            }
            try {
                java.lang.reflect.Method found = start.getMethod(name, types); // an interface default or an inherited public method
                found.setAccessible(true);
                return found;
            } catch (NoSuchMethodException e) {
                throw new IllegalStateException("no method " + name + " in " + start.getName());
            }
        });
        try {
            return m.invoke(self instanceof Class<?> ? null : self, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        }
    }

    /** A class of the mod that defined {@code peer}, by name (through the mod's own class loader), or null when it is absent. */
    public static Class<?> modClass(Object peer, String name) {
        try {
            return Class.forName(name, false, (peer instanceof Class<?> c ? c : peer.getClass()).getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    public static Object get(Object self, String name) {
        try {
            return field(self.getClass(), name).get(self);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void set(Object self, String name, Object value) {
        try {
            field(self.getClass(), name).set(self, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
