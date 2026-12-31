package legacyconnector.v1_20_1.net.minecraftforge.fml.unsafe;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.ByteBuffer;

import sun.misc.Unsafe;

/**
 * Forge 1.20.1's {@code net.minecraftforge.fml.unsafe.UnsafeHacks}: create an object without running a constructor and read or write fields (final ones
 * included) through {@link Unsafe}. A field a lookup answered with a stand-in ({@code ReflectedFields1165}) is read and written through it. NeoForge 1.21.1 dropped the class; mods used it to wrap vanilla objects (a shader instance whose constructor loads
 * files) or to patch final fields. Same contract as Forge's: no access checks, static fields through their base object.
 */
public final class UnsafeHacks {
    private static final Unsafe UNSAFE;

    static {
        try {
            Field f = Unsafe.class.getDeclaredField("theUnsafe");
            f.setAccessible(true);
            UNSAFE = (Unsafe) f.get(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Legacy Connector: sun.misc.Unsafe is not available", e);
        }
    }

    private UnsafeHacks() {
    }

    @SuppressWarnings("unchecked")
    public static <T> T newInstance(Class<T> type) {
        try {
            return (T) UNSAFE.allocateInstance(type);
        } catch (InstantiationException e) {
            throw new RuntimeException(e);
        }
    }

    @SuppressWarnings("unchecked")
    public static <T> T getField(Field field, Object object) {
        if (standIn(field)) return (T) org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(field, object);
        return (T) UNSAFE.getObject(base(field, object), offset(field));
    }

    public static void setField(Field field, Object object, Object value) {
        if (standIn(field)) org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.set(field, object, value);
        else UNSAFE.putObject(base(field, object), offset(field), value);
    }

    public static int getIntField(Field field, Object object) {
        if (standIn(field)) return (Integer) org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.get(field, object);
        return UNSAFE.getInt(base(field, object), offset(field));
    }

    public static void setIntField(Field field, Object object, int value) {
        if (standIn(field)) org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165.set(field, object, value);
        else UNSAFE.putInt(base(field, object), offset(field), value);
    }

    /** Copies every instance field of {@code source} into {@code target} (a shallow copy between two objects of one class). */
    public static <T> void copyFields(T target, T source) {
        for (Class<?> c = target.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                long off = UNSAFE.objectFieldOffset(f);
                Class<?> t = f.getType();
                if (!t.isPrimitive()) UNSAFE.putObject(target, off, UNSAFE.getObject(source, off));
                else if (t == int.class) UNSAFE.putInt(target, off, UNSAFE.getInt(source, off));
                else if (t == long.class) UNSAFE.putLong(target, off, UNSAFE.getLong(source, off));
                else if (t == boolean.class) UNSAFE.putBoolean(target, off, UNSAFE.getBoolean(source, off));
                else if (t == float.class) UNSAFE.putFloat(target, off, UNSAFE.getFloat(source, off));
                else if (t == double.class) UNSAFE.putDouble(target, off, UNSAFE.getDouble(source, off));
                else if (t == byte.class) UNSAFE.putByte(target, off, UNSAFE.getByte(source, off));
                else if (t == short.class) UNSAFE.putShort(target, off, UNSAFE.getShort(source, off));
                else if (t == char.class) UNSAFE.putChar(target, off, UNSAFE.getChar(source, off));
            }
        }
    }

    public static void cleanDirectBuffer(ByteBuffer buffer) {
        if (buffer != null && buffer.isDirect()) UNSAFE.invokeCleaner(buffer);
    }

    /** By name: the stand-ins' class names game classes, which an early caller may not load. */
    private static boolean standIn(Field field) {
        return field.getDeclaringClass().getName().equals("org.kylebeep.legacyconnector.v1_16_5.migrate.ReflectedFields1165");
    }

    private static Object base(Field field, Object object) {
        return Modifier.isStatic(field.getModifiers()) ? UNSAFE.staticFieldBase(field) : object;
    }

    private static long offset(Field field) {
        return Modifier.isStatic(field.getModifiers()) ? UNSAFE.staticFieldOffset(field) : UNSAFE.objectFieldOffset(field);
    }
}
