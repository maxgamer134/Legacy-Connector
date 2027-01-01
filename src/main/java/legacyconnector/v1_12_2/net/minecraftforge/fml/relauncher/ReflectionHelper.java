package legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/**
 * Forge's reflection helper: members are looked up by a list of names (deobfuscated first, then SRG). Translated mods use MCP names; a member of the game
 * the shim or the synthesizer does not have gives a harmless stand-in instead of an exception, so the mod can go on without that private access. A field the
 * game's class never had is an exception, as it was: mods ask for one to learn whether something is installed.
 */
public class ReflectionHelper {
    public static class UnableToFindMethodException extends RuntimeException {
        public UnableToFindMethodException(Throwable cause) {
            super(cause);
        }

        public UnableToFindMethodException(String[] names, Exception cause) {
            super("Could not find any of " + java.util.Arrays.toString(names), cause);
        }
    }

    public static class UnableToFindClassException extends RuntimeException {
        public UnableToFindClassException(String[] names, Exception cause) {
            super(cause);
        }
    }

    public static class UnableToFindFieldException extends RuntimeException {
        public UnableToFindFieldException(Exception cause) {
            super(cause);
        }

        public UnableToFindFieldException(String[] names, Exception cause) {
            super("Could not find any of " + java.util.Arrays.toString(names), cause);
        }
    }

    public static class UnableToAccessFieldException extends RuntimeException {
        public UnableToAccessFieldException(Exception cause) {
            super(cause);
        }

        public UnableToAccessFieldException(String[] names, Exception cause) {
            super("Could not access " + java.util.Arrays.toString(names), cause);
        }
    }

    private static boolean ours(Class<?> c) {
        String n = c.getName();
        return n.startsWith("legacyconnector.") || n.startsWith("legacyconnector_synth.");
    }

    /** MCP names of SRG field names (field_12345_a), from the same table the loader uses to link mods; loaded on first use. */
    private static volatile java.util.Map<String, String> srgFields;

    private static String[] withMcpNames(String[] names) {
        java.util.List<String> out = null;
        for (String n : names) {
            if (!n.startsWith("field_")) continue;
            java.util.Map<String, String> table = srgFields;
            if (table == null) {
                table = new java.util.HashMap<>();
                try (var in = ReflectionHelper.class.getClassLoader().getResourceAsStream("legacyconnector/legacy/1.12.2/fields.txt")) {
                    if (in != null) {
                        for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\\R")) {
                            String[] p = line.split(" ");
                            if (p.length >= 3 && p[0].startsWith("field_")) table.put(p[0], p[2]);
                        }
                    }
                } catch (java.io.IOException | RuntimeException e) {
                    // no table: SRG names stay unresolved
                }
                srgFields = table;
            }
            String mcp = table.get(n);
            if (mcp != null) {
                if (out == null) out = new java.util.ArrayList<>(java.util.Arrays.asList(names));
                out.add(mcp);
            }
        }
        return out == null ? names : out.toArray(new String[0]);
    }

    public static Field findField(Class<?> clazz, String... fieldNames) {
        fieldNames = withMcpNames(fieldNames);
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            for (String name : fieldNames) {
                try {
                    // This helper runs in the shim, so legacy call-site rewrites cannot intercept
                    // its own lookups. Keep Java 8's Field.modifiers access and SRG mapping.
                    Field f = ReflectionCompat.getDeclaredField(c, name);
                    ReflectionCompat.setAccessible(f, true);
                    return f;
                } catch (NoSuchFieldException | RuntimeException e) {
                    // try the next name or class
                }
            }
        }
        if (ours(clazz) && mayHaveHad(clazz, fieldNames)) {
            // one of its own per field: what a mod keeps in one must not come out of another. Its kind is not known, so it is read and written with an object or without
            org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("field " + clazz.getName() + "." + String.join("|", fieldNames));
            return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.standIn(clazz, fieldNames.length == 0 ? "" : fieldNames[0], "Ljava/lang/Object;", true);
        }
        org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("field " + clazz.getName() + "." + String.join("|", fieldNames));
        throw new UnableToFindFieldException(fieldNames, null);
    }

    /**
     * Whether one of these can be a field the original class (or a class it extends) declared. True as well where nobody can tell: a class the table of
     * the game's fields does not have, and an SRG id 1.12.2 does not know, which the game of an older mod had.
     */
    private static boolean mayHaveHad(Class<?> clazz, String[] names) {
        boolean known = false;
        for (Class<?> c = clazz; c != null && c != Object.class; c = c.getSuperclass()) {
            String[] fields = org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.fieldNames(c);
            if (fields == null) {
                if (c == clazz) return true;
                continue;
            }
            known = true;
            for (String field : fields) for (String name : names) if (field.equals(name)) return true;
        }
        if (!known) return true;
        for (String name : names) if (name.startsWith("field_") && !srgFields.containsKey(name)) return true;
        return false;
    }

    private static final String SHIM = "legacyconnector.v1_12_2.";

    /**
     * Field number {@code index} of a class as Forge 1.12.2 declared it (SecurityCraft sets Block field #18, the material): the shim
     * declares its fields in another order, so game classes go through the table from {@code tools/gen_field_order.py}
     * ({@code LegacyFieldOrder}: a field the shim lacks keeps its slot as a stand-in).
     */
    private static Field indexed(Class<?> cls, int index) {
        if (cls.getName().startsWith(SHIM + "net.minecraft.") && org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.isForgeOrder("1.12.2")) {
            Field f = org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.declaredFields(cls)[index];
            if (!org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(f)) ReflectionCompat.setAccessible(f, true);
            return f;
        }
        if (cls.getName().startsWith(SHIM + "net.minecraft.")) {
            String[] order = vanillaOrder().get(cls.getName().substring(SHIM.length()).replace('.', '/'));
            if (order != null && index >= 0 && index < order.length) return findField(cls, order[index]);
        }
        Field f = cls.getDeclaredFields()[index];
        f.setAccessible(true);
        return f;
    }

    /** Kept for the shim member snapshot; the table lives in {@code LegacyFieldOrder}. */
    @SuppressWarnings("unused")
    private static volatile java.util.Map<String, String[]> vanillaOrder;

    private static java.util.Map<String, String[]> vanillaOrder() {
        return org.kylebeep.legacyconnector.compat.jdk.LegacyFieldOrder.table("1.12.2");
    }

    /** The 1.12.2 form: deobfuscated and SRG name. */
    public static Field findField(Class<?> clazz, String fieldName, String fieldObfName) {
        return findField(clazz, new String[] {fieldName, fieldObfName});
    }

    public static Method findMethod(Class<?> clazz, String methodName, String methodObfName, Class<?>... parameterTypes) {
        return findMethod((Class<Object>) clazz, null, new String[] {methodName, methodObfName}, parameterTypes);
    }

    @SuppressWarnings("unchecked")
    public static <E> Method findMethod(Class<? super E> clazz, E instance, String[] methodNames, Class<?>... methodTypes) {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            for (String name : methodNames) {
                try {
                    // with the lookups plain reflection has: SRG names, and a shim method that takes a wider type than the game's
                    Method m = ReflectionCompat.getDeclaredMethod(c, name, methodTypes);
                    ReflectionCompat.setAccessible(m, true);
                    return m;
                } catch (NoSuchMethodException | RuntimeException e) {
                    // try the next name or class
                }
            }
        }
        if (ours(clazz)) {
            org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("method " + clazz.getName() + "." + String.join("|", methodNames));
            return ReflectionCompat.nothing();
        }
        org.kylebeep.legacyconnector.core.degraded.Ledgers.missReflection("method " + clazz.getName() + "." + String.join("|", methodNames));
        throw new UnableToFindMethodException(methodNames, null);
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> classToAccess, E instance, int fieldIndex) {
        try {
            Field f = indexed(classToAccess, fieldIndex);
            return (T) read(f, instance);
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new UnableToAccessFieldException(new String[] {"#" + fieldIndex}, e instanceof Exception ex ? ex : null);
        }
    }

    @SuppressWarnings("unchecked")
    public static <T, E> T getPrivateValue(Class<? super E> classToAccess, E instance, String... fieldNames) {
        try {
            Field f = findField(classToAccess, fieldNames);
            return (T) read(f, instance);
        } catch (Exception e) { // a field that is not there too, which mods catch as this
            throw new UnableToAccessFieldException(fieldNames, e);
        }
    }

    /** The accessors asked for, by class and field name: mods read fields every tick, and looking one up copies the method, or throws for a plain field. */
    private static final ClassValue<java.util.Map<String, java.util.Optional<Method>>> GETTERS = new ClassValue<>() {
        @Override
        protected java.util.Map<String, java.util.Optional<Method>> computeValue(Class<?> type) {
            return new java.util.concurrent.ConcurrentHashMap<>();
        }
    };

    private static java.util.Optional<Method> getter(Field f) {
        try {
            return java.util.Optional.of(f.getDeclaringClass().getMethod("mcc$get$" + f.getName(), f.getDeclaringClass()));
        } catch (NoSuchMethodException e) {
            return java.util.Optional.empty(); // a plain field
        }
    }

    /**
     * A field's value; a field the shim only mimics (GuiNewChat.drawnChatLines over the modern chat, SoundHandler.sndManager) is read through
     * its accessor, by name or by number alike.
     */
    private static Object read(Field f, Object instance) throws IllegalAccessException {
        if (ours(f.getDeclaringClass()) && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
            Method get = GETTERS.get(f.getDeclaringClass()).computeIfAbsent(f.getName(), k -> getter(f)).orElse(null);
            try {
                if (get != null) return get.invoke(null, instance);
            } catch (java.lang.reflect.InvocationTargetException e) {
                // read as a plain field
            }
        }
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(f)) return org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectGet(f, instance); // a field a legacy coremod added to the game class
        return f.get(instance);
    }

    public static <T, E> void setPrivateValue(Class<? super T> classToAccess, T instance, E value, int fieldIndex) {
        try {
            Field f = indexed(classToAccess, fieldIndex);
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(f)) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(f, instance, value);
            else org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.set(f, instance, value); // a mimicked field goes to its accessor
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new UnableToAccessFieldException(new String[] {"#" + fieldIndex}, e instanceof Exception ex ? ex : null);
        }
    }

    public static <T, E> void setPrivateValue(Class<? super T> classToAccess, T instance, E value, String... fieldNames) {
        try {
            Field f = findField(classToAccess, fieldNames);
            if (java.lang.reflect.Modifier.isFinal(f.getModifiers()) && java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                org.kylebeep.legacyconnector.core.StaticFields.set(f, value);
            } else {
                if (org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.isSlot(f)) org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodFields.reflectSet(f, instance, value);
                else org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.set(f, instance, value); // a mimicked field goes to its accessor
            }
        } catch (ReflectiveOperationException e) {
            throw new UnableToAccessFieldException(fieldNames, e);
        }
    }

    /** A field's value by its deobfuscated or its obfuscated (SRG) name. */
    public static <T, E> T getPrivateValue(Class<? super E> classToAccess, E instance, String fieldName, String fieldObfName) {
        return getPrivateValue(classToAccess, instance, new String[] {fieldName, fieldObfName});
    }

    /** Sets a field found by its deobfuscated or its obfuscated (SRG) name. */
    public static <T, E> void setPrivateValue(Class<? super T> classToAccess, T instance, E value, String fieldName, String fieldObfName) {
        setPrivateValue(classToAccess, instance, value, new String[] {fieldName, fieldObfName});
    }

    /** The (accessible) constructor of {@code klass} with these parameter types. */
    public static <T> java.lang.reflect.Constructor<T> findConstructor(Class<T> klass, Class<?>... parameterTypes) {
        try {
            java.lang.reflect.Constructor<T> c = klass.getDeclaredConstructor(parameterTypes);
            c.setAccessible(true);
            return c;
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw new UnknownConstructorException("Could not find constructor " + java.util.Arrays.toString(parameterTypes) + " in " + klass, e);
        }
    }

    public static class UnknownConstructorException extends RuntimeException {
        public UnknownConstructorException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public static Class<?> getClass(ClassLoader loader, String... classNames) {
        Exception last = null;
        for (String name : classNames) {
            try {
                Class<?> game = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.gameClass1122(name);
                if (game != null) return game;
                return Class.forName(name, false, loader);
            } catch (Exception e) {
                last = e; // try the next name
            }
        }
        org.kylebeep.legacyconnector.core.degraded.Ledgers.missClass(String.join("|", classNames));
        throw new UnableToFindClassException(classNames, last);
    }
}
