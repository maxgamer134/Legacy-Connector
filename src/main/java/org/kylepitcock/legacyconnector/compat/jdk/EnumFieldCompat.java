package org.kylepitcock.legacyconnector.compat.jdk;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import sun.misc.Unsafe;

/**
 * Legacy reflective writes to an enum constant's own fields ({@code Enum.ordinal}, {@code Enum.name}) and to an enum's values array.
 *
 * <p>Java 8 mods reordered or renamed constants with {@code Enum.class.getDeclaredField("ordinal")}, {@code setAccessible(true)} and
 * {@code set}/{@code setInt}. Since Java 16 java.lang is closed to them, so {@link ReflectionCompat} routes those writes here: they are
 * checked like {@link Field#set} would (target and value types) and done through {@link Unsafe}, without opening java.base.
 * Replacing a values array also drops the enum's cached constants, or {@code values()}-based lookups keep the old order.</p>
 */
@SuppressWarnings({"deprecation", "removal"})
public final class EnumFieldCompat {
    private static final Unsafe UNSAFE;

    static {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private EnumFieldCompat() {}

    /** An instance field declared by {@code java.lang.Enum} ({@code name}, {@code ordinal}). */
    public static boolean isEnumInternal(Field field) {
        return field != null && field.getDeclaringClass() == Enum.class && !Modifier.isStatic(field.getModifiers());
    }

    /** {@code Field.set} of an {@code Enum} instance field, with the same argument checks. */
    public static void set(Field field, Object target, Object value) {
        if (!isEnumInternal(field)) throw new IllegalArgumentException("not an instance field of java.lang.Enum: " + field);
        if (target == null) throw new NullPointerException("Cannot set " + field + " on a null target");
        if (!(target instanceof Enum<?>)) {
            throw new IllegalArgumentException("Can not set " + field + " on " + target.getClass().getName());
        }
        long offset = UNSAFE.objectFieldOffset(field);
        Class<?> type = field.getType();
        if (type == int.class) {
            UNSAFE.putIntVolatile(target, offset, intValue(field, value));
        } else if (type.isPrimitive()) {
            // java.lang.Enum has no other primitive instance field; refuse rather than guess its width
            throw new IllegalArgumentException("Unsupported field type " + type + " of " + field);
        } else {
            if (value != null && !type.isInstance(value)) {
                throw new IllegalArgumentException("Can not set " + field + " to " + value.getClass().getName());
            }
            UNSAFE.putObjectVolatile(target, offset, value);
        }
    }

    /** {@code Field.setInt} of an {@code Enum} instance field. */
    public static void setInt(Field field, Object target, int value) {
        set(field, target, value);
    }

    /** Field.set unboxes and widens only: Byte, Short, Character and Integer go into an int field. */
    private static int intValue(Field field, Object value) {
        if (value instanceof Integer i) return i;
        if (value instanceof Short s) return s;
        if (value instanceof Byte b) return b;
        if (value instanceof Character c) return c;
        throw new IllegalArgumentException("Can not set int field " + field + " to " + (value == null ? "null value" : value.getClass().getName()));
    }

    /** The static field holding an enum's constants ({@code $VALUES}, Eclipse's {@code ENUM$VALUES}). */
    public static boolean isValuesArray(Field field) {
        if (field == null || !Modifier.isStatic(field.getModifiers())) return false;
        Class<?> owner = field.getDeclaringClass();
        return owner.isEnum() && field.getType().isArray() && field.getType().getComponentType() == owner;
    }

    /** After a write to {@code field}: when it is an enum's values array, drop the constants {@code Class} cached from it. */
    public static void afterWrite(Field field) {
        if (isValuesArray(field)) resetConstantCaches(field.getDeclaringClass());
    }

    /** Drops {@code Class.enumConstants} and {@code Class.enumConstantDirectory} (EnumMap, EnumSet and valueOf read them). */
    public static void resetConstantCaches(Class<?> enumType) {
        for (String name : new String[] {"enumConstants", "enumConstantDirectory"}) {
            try {
                Field cache = Class.class.getDeclaredField(name);
                UNSAFE.putObjectVolatile(enumType, UNSAFE.objectFieldOffset(cache), null);
            } catch (NoSuchFieldException | RuntimeException ignored) {
                // a JDK without this cache: nothing to drop
            }
        }
    }
}
