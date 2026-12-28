package org.kylebeep.legacyconnector.compat.jdk;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import sun.misc.Unsafe;

/**
 * Reflective access as a Java 8 caller had it, for the class path scanners legacy mods bundle (ClassGraph) and the legacy coremod pass: the
 * package is opened to this helper first. FancyModLoader 11's module readers answer {@code list()} themselves, so the listing that older
 * hosts needed here is gone. No game classes are referenced: this also runs before the game layer exists.
 */
@SuppressWarnings({"deprecation", "removal"})
public final class ModuleReaders {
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

    private ModuleReaders() {}

    /**
     * {@code Method.invoke} of the legacy coremod pass: the call itself. Java 8 had no
     * module boundary and the original caller sat next to the method (ClassGraph calling a public method of its own package-private
     * class): when this helper may not call it, it is made accessible as the caller could, and called again.
     */
    public static Object invoke(Method method, Object target, Object... args) throws IllegalAccessException, InvocationTargetException {
        try {
            return method.invoke(target, args);
        } catch (IllegalAccessException inaccessible) {
            if (!open(method.getDeclaringClass()) || !method.trySetAccessible()) throw inaccessible;
            return method.invoke(target, args);
        }
    }

    /** Opens the class's package to this helper (the reflective access a Java 8 caller had); true when it is open. */
    static boolean open(Class<?> owner) {
        Module target = owner.getModule();
        Module recipient = ModuleReaders.class.getModule();
        String packageName = owner.getPackageName();
        if (!target.isNamed() || target.isOpen(packageName, recipient)) return true;
        try {
            Field lookupField = java.lang.invoke.MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            java.lang.invoke.MethodHandles.Lookup trusted = (java.lang.invoke.MethodHandles.Lookup) UNSAFE.getObject(
                    UNSAFE.staticFieldBase(lookupField), UNSAFE.staticFieldOffset(lookupField));
            java.lang.invoke.MethodHandle addOpens = trusted.findVirtual(Module.class, "implAddOpens",
                    java.lang.invoke.MethodType.methodType(void.class, String.class, Module.class));
            addOpens.invoke(target, packageName, recipient);
            return target.isOpen(packageName, recipient);
        } catch (Throwable denied) {
            return false;
        }
    }

    static Object read(Field field, Object owner) throws IllegalAccessException {
        if (!open(field.getDeclaringClass()) || !field.trySetAccessible()) throw new IllegalAccessException("cannot read " + field);
        return field.get(owner);
    }
}
