package org.kylebeep.legacyconnector.util;

import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.function.Supplier;
import org.spongepowered.asm.mixin.throwables.MixinError;

/**
 * Reflection on a class of any mod. Every question here makes the JVM load the types that all methods (or fields, or constructors) of the class name, and one
 * of them may not load: a class of an absent mod is a {@link LinkageError}, which the callers handle. On a dedicated server a type can also be a screen that a
 * mixin of another mod targets: Mixin gives up on it with a {@link MixinError}, which extends {@link Error} directly, so it passed every such handler and
 * stopped the server; or a class of the client, which the loader refuses there with a {@link RuntimeException}. These methods answer the same as those of
 * {@link Class}, but throw a {@link NoClassDefFoundError} (cause: the other error) for both.
 * Minecraft's own client classes are not even asked for there ({@link ClientSignatures}).
 * Every other error (out of memory, stack overflow, thread death) comes through as it is.
 *
 * <p>A public member of a class that is not public itself (package-private, or a private nested class) is handed out opened. The game and its libraries
 * called such a class through an interface or a super class, where the visibility of the class never mattered; a reflective call is refused for it. A
 * member that is not public itself stays as closed as {@link Class} hands it out.
 */
public final class Declared {
    private Declared() {
    }

    /** Whether this is a dedicated server. */
    static java.util.function.BooleanSupplier server = ClientSignatures::onServer;

    /** The methods of {@code owner} name a client class: what {@link #refused} says, without asking the loader, which logs an error line each time. */
    private static void known(Class<?> owner, String client) {
        if (client != null) throw new NoClassDefFoundError("a type " + owner.getName() + " names is a client class: " + client);
    }

    /** {@link Class#getDeclaredMethods()}. */
    public static Method[] methods(Class<?> owner) {
        if (server.getAsBoolean()) known(owner, ClientSignatures.declared(owner));
        return opened(ask(owner, owner::getDeclaredMethods));
    }

    /** {@link Class#getDeclaredMethod}. */
    public static Method method(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        if (server.getAsBoolean()) known(owner, ClientSignatures.declared(owner));
        try {
            return opened(owner.getDeclaredMethod(name, params));
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /** {@link Class#getMethods()}. */
    public static Method[] publicMethods(Class<?> owner) {
        if (server.getAsBoolean()) known(owner, ClientSignatures.publicMethods(owner));
        return opened(ask(owner, owner::getMethods));
    }

    /** {@link Class#getMethod}. */
    public static Method publicMethod(Class<?> owner, String name, Class<?>... params) throws NoSuchMethodException {
        if (server.getAsBoolean()) known(owner, ClientSignatures.publicMethod(owner, name, params));
        try {
            return opened(owner.getMethod(name, params));
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /**
     * The class whose method answers a call of the public method {@code name} on a {@code type}: whether a mod overrides something. That is no question of the
     * old games, so it must not fail because of another method of the class: when reflection cannot tell, the class files do.
     */
    public static Class<?> publicOwner(Class<?> type, String name, Class<?>... params) throws NoSuchMethodException {
        try {
            return publicMethod(type, name, params).getDeclaringClass();
        } catch (LinkageError e) {
            Class<?> owner = OwnMethods.publicOwner(type, name, params);
            if (owner == null) throw new NoSuchMethodException(type.getName() + "." + name);
            return owner;
        }
    }

    /** {@link Class#getDeclaredConstructors()}. */
    public static Constructor<?>[] constructors(Class<?> owner) {
        return opened(ask(owner, owner::getDeclaredConstructors));
    }

    /** {@link Class#getDeclaredConstructor}. */
    public static <T> Constructor<T> constructor(Class<T> owner, Class<?>... params) throws NoSuchMethodException {
        try {
            return opened(owner.getDeclaredConstructor(params));
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /** {@link Class#getConstructors()}. */
    public static Constructor<?>[] publicConstructors(Class<?> owner) {
        return opened(ask(owner, owner::getConstructors));
    }

    /** {@link Class#getConstructor}. */
    public static <T> Constructor<T> publicConstructor(Class<T> owner, Class<?>... params) throws NoSuchMethodException {
        try {
            return opened(owner.getConstructor(params));
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /** {@link Class#getDeclaredField}. */
    public static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        try {
            return opened(owner.getDeclaredField(name));
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /** {@link Class#getField}. */
    public static Field publicField(Class<?> owner, String name) throws NoSuchFieldException {
        try {
            return opened(owner.getField(name));
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /** {@link Class#getDeclaredFields()}. */
    public static Field[] fields(Class<?> owner) {
        return opened(ask(owner, owner::getDeclaredFields));
    }

    /** {@link Class#getFields()}. */
    public static Field[] publicFields(Class<?> owner) {
        return opened(ask(owner, owner::getFields));
    }

    /** The member, opened when it is public and only its class is not (see the class comment). A class of the JDK may refuse: the member stays closed then. */
    private static <T extends AccessibleObject & Member> T opened(T member) {
        if (Modifier.isPublic(member.getModifiers()) && !Modifier.isPublic(member.getDeclaringClass().getModifiers())) member.trySetAccessible();
        return member;
    }

    private static <T extends AccessibleObject & Member> T[] opened(T[] members) {
        for (T member : members) opened(member);
        return members;
    }

    private static <T> T ask(Class<?> owner, Supplier<T> question) {
        try {
            return question.get();
        } catch (MixinError e) {
            throw unloadable(owner, e);
        } catch (RuntimeException e) {
            throw refused(owner, e);
        }
    }

    /** The loader's word for a client class on a dedicated server is no class of its own; any other failure stays what it is. */
    private static RuntimeException refused(Class<?> owner, RuntimeException e) {
        if (e.getMessage() != null && e.getMessage().contains(" for invalid dist ")) throw unloadable(owner, e);
        return e;
    }

    private static NoClassDefFoundError unloadable(Class<?> owner, Throwable e) {
        NoClassDefFoundError answer = new NoClassDefFoundError("a type " + owner.getName() + " names could not be loaded: " + e);
        answer.initCause(e);
        return answer;
    }

    /** The public method without parameters, made accessible, or null. */
    public static Method openMethod(Class<?> type, String name) {
        try {
            Method m = publicMethod(type, name);
            m.setAccessible(true);
            return m;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) { // also a class whose members name one that is absent
            return null;
        }
    }

    /** The declared field, made accessible, or null. */
    public static Field openField(Class<?> owner, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The class a primitive type is boxed in; any other class itself. */
    public static Class<?> boxed(Class<?> c) {
        if (!c.isPrimitive()) return c;
        if (c == int.class) return Integer.class;
        if (c == boolean.class) return Boolean.class;
        if (c == float.class) return Float.class;
        if (c == double.class) return Double.class;
        if (c == long.class) return Long.class;
        if (c == short.class) return Short.class;
        if (c == byte.class) return Byte.class;
        return Character.class;
    }
}
