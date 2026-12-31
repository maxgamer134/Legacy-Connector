package legacyconnector.v1_7_10.cpw.mods.fml.relauncher;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/**
 * FML's reflection helper. Against shim classes, legacy field names refer to shim fields; values of "phantom"
 * fields (views over modern state) are read through their accessors so reflection agrees with field access.
 */
public class ReflectionHelper {
    public static class UnableToFindFieldException extends RuntimeException {
        public UnableToFindFieldException(String[] names, Exception e) {
            super(String.join(",", names), e);
        }
    }

    public static class UnableToAccessFieldException extends RuntimeException {
        public UnableToAccessFieldException(String[] names, Exception e) {
            super(String.join(",", names), e);
        }
    }

    public static class UnableToFindMethodException extends RuntimeException {
        public UnableToFindMethodException(String[] names, Exception e) {
            super(String.join(",", names), e);
        }
    }

    public static Field findField(Class<?> cls, String... names) {
        Exception last = null;
        for (String n : names) {
            try {
                // production mods pass SRG names (field_70170_p) not renamed by the loader: they resolve to the shim's MCP names
                Field f = ReflectionCompat.getDeclaredField(cls, n);
                ReflectionCompat.setAccessible(f, true);
                return f;
            } catch (Exception e) {
                last = e;
            }
        }
        org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("field " + cls.getName() + "." + String.join("|", names));
        throw new UnableToFindFieldException(names, last);
    }

    /** Declared fields as the legacy class had them: the shim's own bookkeeping fields do not shift the indices. */
    private static Field[] legacyFields(Class<?> cls) {
        return java.util.Arrays.stream(cls.getDeclaredFields()).filter(f -> !f.getName().startsWith("mcc$")).toArray(Field[]::new);
    }

    private static final String SHIM = "legacyconnector.v1_7_10.";

    /**
     * Field number {@code index} of {@code cls}: for shim classes of vanilla ones the field vanilla 1.7.10 declared at that
     * position (the shim declares its fields in another order: Aether's renderer set EntityRenderer #7, the item renderer,
     * and hit locationLightMap), else the class's own declaration order.
     */
    private static Field indexed(Class<?> cls, int index) {
        if (cls.getName().startsWith(SHIM + "net.minecraft.") && org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.isForgeOrder("1.7.10")) {
            // Forge's order; a field the shim lacks is a stand-in in its slot, and 1.6.4 and older mods get it without the fields 1.7 added
            Field f = org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.declaredFields(cls)[index];
            if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(f)) ReflectionCompat.setAccessible(f, true);
            return f;
        }
        if (cls.getName().startsWith(SHIM + "net.minecraft.")) {
            String[] order = vanillaOrder().get(cls.getName().substring(SHIM.length()).replace('.', '/'));
            // 1.7 added `logger`, `__OBFID`... to many classes, which 1.6.4 and older mods' indices do not count
            if (order != null && legacyconnector.v1_6_4.net.minecraft.util.Ids.modVersionOnStack() != null) {
                order = org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.withoutAddedIn17(order);
            }
            if (order != null && index >= 0 && index < order.length) {
                try {
                    return findField(cls, order[index]);
                } catch (UnableToFindFieldException ignored) {
                    // a field the shim does not declare: fall back to the shim's order
                }
            }
        }
        Field f = legacyFields(cls)[index];
        ReflectionCompat.setAccessible(f, true);
        return f;
    }

    /** Kept for the shim member snapshot; the table lives in {@code LegacyFieldOrder}. */
    @SuppressWarnings("unused")
    private static volatile java.util.Map<String, String[]> vanillaOrder;

    private static java.util.Map<String, String[]> vanillaOrder() {
        return org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.table("1.7.10");
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> cls, E instance, int fieldIndex) {
        try {
            Field f = indexed(cls, fieldIndex);
            return (T) read(f, instance);
        } catch (Exception e) {
            throw new UnableToAccessFieldException(new String[] {"#" + fieldIndex}, e);
        }
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> cls, E instance, String... names) {
        try {
            return (T) read(findField(cls, names), instance);
        } catch (UnableToFindFieldException e) {
            throw e;
        } catch (Exception e) {
            throw new UnableToAccessFieldException(names, e);
        }
    }

    public static <T, E> void setPrivateValue(Class<? super T> cls, T instance, E value, int fieldIndex) {
        try {
            Field f = indexed(cls, fieldIndex);
            write(f, instance, value);
        } catch (Exception e) {
            throw new UnableToAccessFieldException(new String[] {"#" + fieldIndex}, e);
        }
    }

    public static <T, E> void setPrivateValue(Class<? super T> cls, T instance, E value, String... names) {
        try {
            write(findField(cls, names), instance, value);
        } catch (UnableToFindFieldException e) {
            throw e;
        } catch (Exception e) {
            throw new UnableToAccessFieldException(names, e);
        }
    }

    public static Method findMethod(Class<?> cls, Object instance, String[] names, Class<?>... params) {
        Exception last = null;
        for (String n : names) {
            try {
                Method m = ReflectionCompat.getDeclaredMethod(cls, n, params);
                m.setAccessible(true);
                return m;
            } catch (Exception e) {
                last = e;
            }
        }
        org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("method " + cls.getName() + "." + String.join("|", names));
        throw new UnableToFindMethodException(names, last);
    }

    public static Class<?> getClass(ClassLoader loader, String... names) {
        for (String n : names) {
            try {
                Class<?> game = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.gameClass1710(n);
                if (game != null) return game;
                return Class.forName(n, false, loader);
            } catch (Exception ignored) {
            }
        }
        org.kylebeep.legacyconnector.core.degraded.Ledgers.missClass(String.join("|", names));
        throw new RuntimeException("Unable to find any of " + String.join(",", names));
    }

    private static Object read(Field f, Object instance) throws Exception {
        Method getter = accessor(f, "mcc$get$");
        if (getter != null) return java.lang.reflect.Modifier.isStatic(f.getModifiers()) ? getter.invoke(null) : getter.invoke(null, instance);
        return ReflectionCompat.get(f, instance);
    }

    private static void write(Field f, Object instance, Object value) throws Exception {
        Method setter = accessor(f, "mcc$set$");
        if (setter != null) {
            if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) setter.invoke(null, value);
            else setter.invoke(null, instance, value);
            return;
        }
        ReflectionCompat.set(f, instance, value);
    }

    /**
     * The shim's static accessor of a virtual field: {@code (owner)} / {@code (owner, value)}, or {@code ()} / {@code (value)} for a static field.
     * Only the static one: widening adds an instance accessor of the same name, and calling that one as static failed on a null target (Gany's
     * Surface's snow ticker reading {@code World.activeChunkSet}, a thousand failures per session until the handler was turned off).
     */
    private static Method accessor(Field f, String prefix) {
        return ACCESSORS.get(f.getDeclaringClass()).computeIfAbsent(prefix + f.getName(), k -> java.util.Optional.ofNullable(findAccessor(f, prefix))).orElse(null);
    }

    /** The accessors asked for, by class and name: mods read such a field every tick, and listing a class's methods copies every one of them. */
    private static final ClassValue<java.util.Map<String, java.util.Optional<Method>>> ACCESSORS = new ClassValue<>() {
        @Override
        protected java.util.Map<String, java.util.Optional<Method>> computeValue(Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };

    private static Method findAccessor(Field f, String prefix) {
        int params = (java.lang.reflect.Modifier.isStatic(f.getModifiers()) ? 0 : 1) + (prefix.equals("mcc$set$") ? 1 : 0);
        for (Method m : f.getDeclaringClass().getDeclaredMethods()) {
            if (m.getName().equals(prefix + f.getName()) && java.lang.reflect.Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == params) return m;
        }
        return null;
    }
}
