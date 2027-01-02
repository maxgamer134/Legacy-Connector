package org.kylebeep.legacyconnector.compat.jdk;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.security.ProtectionDomain;
import sun.misc.Unsafe;

/** {@code Unsafe} methods legacy code calls that the JDK removed. Calls are redirected here by the loader ({@code JavaCompatRedirects}). */
@SuppressWarnings({"removal", "deprecation"})
public final class UnsafeCompat {
    private UnsafeCompat() {}

    /** Java 11 removed {@code fieldOffset(Field)}; it was the static or the object field offset of the field. */
    @SuppressWarnings("removal")
    public static int fieldOffset(Unsafe unsafe, Field field) {
        return (int) (Modifier.isStatic(field.getModifiers()) ? unsafe.staticFieldOffset(field) : unsafe.objectFieldOffset(field));
    }

    /**
     * Java 11 removed {@code defineClass}: it defined a class in any class loader (Objenesis, cglib and other class generators). The loader's own
     * {@code defineClass} does the same through the trusted lookup. A null loader was the bootstrap loader, which cannot take a mod's class here.
     */
    public static Class<?> defineClass(Unsafe unsafe, String name, byte[] bytes, int offset, int length, ClassLoader loader, ProtectionDomain domain) {
        if (loader == null) throw new UnsupportedOperationException("Unsafe.defineClass into the bootstrap class loader (" + name + ")");
        Object[] told = GeneratedClasses.arguments(new Object[] {bytes, offset, length}, org.kylebeep.legacyconnector.util.LegacyCallers.callerWrittenFor());
        try {
            return (Class<?>) Holder.DEFINE.invokeExact(loader, name, (byte[]) told[0], (int) told[1], (int) told[2], domain);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /**
     * Java 17 removed {@code defineAnonymousClass}: a class that belongs to {@code host} (its package and its access), not findable by name. Such a
     * class is a hidden class now; constant pool patches are not supported (only the JDK's own lambda code passed them).
     */
    public static Class<?> defineAnonymousClass(Unsafe unsafe, Class<?> host, byte[] bytes, Object[] patches) {
        if (patches != null) {
            for (Object p : patches) if (p != null) throw new UnsupportedOperationException("Unsafe.defineAnonymousClass with constant pool patches");
        }
        try {
            return MethodHandles.privateLookupIn(host, Holder.TRUSTED).defineHiddenClass(bytes, true).lookupClass();
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Holder {
        static final MethodHandles.Lookup TRUSTED;
        static final MethodHandle DEFINE;

        static {
            try {
                Field f = Unsafe.class.getDeclaredField("theUnsafe");
                f.setAccessible(true);
                Unsafe unsafe = (Unsafe) f.get(null);
                Field impl = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
                TRUSTED = (MethodHandles.Lookup) unsafe.getObject(unsafe.staticFieldBase(impl), unsafe.staticFieldOffset(impl));
                DEFINE = TRUSTED.findVirtual(ClassLoader.class, "defineClass", MethodType.methodType(Class.class, String.class, byte[].class, int.class,
                        int.class, ProtectionDomain.class)).asType(MethodType.methodType(Class.class, ClassLoader.class, String.class, byte[].class,
                        int.class, int.class, ProtectionDomain.class));
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }
}
