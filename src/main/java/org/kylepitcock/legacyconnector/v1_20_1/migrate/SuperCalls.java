package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Super calls of 1.20.1 methods whose signature 1.21.1 changed. {@code super.getCloneItemStack(getter, pos, state)} in a mod class is redirected to a static
 * helper that converts the arguments and calls the 1.21.1 method on the object; that call is virtual, so it lands in the bridge the loader added to the same
 * class, which runs the mod's old method again, endlessly. The loader marks such a call ({@link #enter}, {@link #exit}); the bridges it reaches then pass it on
 * to their superclass ({@link #forward}) up to and including the class that made the super call, which ends the marking: Minecraft's own method runs.
 */
public final class SuperCalls {
    private SuperCalls() {}

    private static final class Pending {
        private final Object self;
        private final String key;
        private final String caller;

        private Pending(Object self, String key, String caller) {
            this.self = self;
            this.key = key;
            this.caller = caller;
        }
    }

    private static final ThreadLocal<Pending> PENDING = new ThreadLocal<>();

    /** Before the redirected super call {@code super.<key>} of class {@code caller} on {@code self}. */
    public static void enter(Object self, String key, String caller) {
        PENDING.set(new Pending(self, key, caller));
    }

    /** After it (also clears a mark no bridge consumed: the helper did not dispatch). */
    public static void exit() {
        PENDING.set(null);
    }

    /**
     * For a helper that dispatches a redirected super call itself (no bridge in between): the class that made the super call {@code super.<key>} on
     * {@code self}, which ends the marking, or null when no such call is pending.
     */
    public static String consume(Object self, String key) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(key)) return null;
        PENDING.set(null);
        return p.caller;
    }

    /**
     * For a helper that answers a {@link #consume consumed} super call itself: {@code super.<name>} of the class named {@code caller} (an internal name,
     * a class of {@code self}'s hierarchy) as an {@code invokespecial} from that class, bound to {@code self}; null when the super class neither declares
     * nor inherits such a method (the helper then tries the next shape, the 1.21.1 one).
     */
    public static MethodHandle superMethod(Object self, String caller, String name, MethodType type) {
        Class<?> callerClass = self.getClass();
        String binary = caller.replace('/', '.');
        while (callerClass != null && !callerClass.getName().equals(binary)) callerClass = callerClass.getSuperclass();
        if (callerClass == null || callerClass.getSuperclass() == null) throw new AbstractMethodError("super." + name + type + " of " + binary + ": not a class of " + self.getClass().getName());
        try {
            SuperCalls.class.getModule().addReads(callerClass.getModule());
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(callerClass, MethodHandles.lookup());
            return lookup.findSpecial(callerClass.getSuperclass(), name, type, callerClass).bindTo(self);
        } catch (NoSuchMethodException e) {
            return null;
        } catch (IllegalAccessException e) {
            throw new AbstractMethodError("super." + name + type + " of " + binary + ": " + e);
        }
    }

    /**
     * At the start of a mod method whose redirected super call has its own name and descriptor (the loader's guard): true when that super call of class
     * {@code caller} on {@code self} is pending, so this entry is the helper dispatching back to the override; the mark is consumed and the method answers
     * through {@link #invokeSuper}.
     */
    public static boolean reentered(Object self, String key, String caller) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(key) || !p.caller.equals(caller)) return false;
        PENDING.set(null);
        return true;
    }

    /**
     * {@code super.<name>(args)} of class {@code caller} on {@code self}: an invokespecial of the method the super class declares or inherits. A super class
     * without one (the method left Minecraft with the version change and only the mod's override has it) is reported as an error naming the method, never
     * answered by the override again.
     */
    public static Object invokeSuper(Object self, Class<?> caller, String name, MethodType type, Object[] args) throws Throwable {
        Class<?> sup = caller.getSuperclass();
        MethodHandle h;
        try {
            SuperCalls.class.getModule().addReads(caller.getModule());
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(caller, MethodHandles.lookup());
            h = lookup.findSpecial(sup, name, type, caller);
        } catch (NoSuchMethodException | IllegalAccessException e) {
            throw new AbstractMethodError("super." + name + type + " of " + caller.getName() + ": " + (sup == null ? "no super class" : sup.getName())
                    + " has no such method in this version (" + e + ")");
        }
        return h.bindTo(self).invokeWithArguments(args);
    }

    /** At the start of a bridge of class {@code bridge}: true when the bridge must hand the call to its superclass instead of running the old method. */
    public static boolean forward(Object self, String key, String bridge) {
        Pending p = PENDING.get();
        if (p == null || p.self != self || !p.key.equals(key)) return false;
        if (p.caller.equals(bridge)) PENDING.set(null);
        return true;
    }
}
