package org.kylebeep.legacyconnector.core.event;

import java.util.Set;

/**
 * Recognises a handler that can never work again: the static initializer of a class it uses threw, and the JVM refuses such a class for good ("Could not
 * initialize class X"). A handler of a mob's jump or tick then throws for every mob on every tick, while its next call cannot end otherwise.
 */
public final class DeadClass {
    /** The frames below which the code that posted the event begins: the guards and buses that call a legacy handler. */
    private static final Set<String> CALLERS = Set.of("org.kylebeep.legacyconnector.v1_20_1.LoadGuard1201", ReflectiveEventBus.class.getName(),
            "org.kylebeep.legacyconnector.v1_6_4.bridge.TickDispatch", "org.kylebeep.legacyconnector.v1_6_4.bridge.ModLoaderHooks125",
            "org.kylebeep.legacyconnector.v1_6_4.bridge.PlayerHooks", "legacyconnector.v1_6_4.net.minecraft.src.forge.ForgeEvents",
            "org.kylebeep.legacyconnector.vb1_7_3.ContentB173", "org.kylebeep.legacyconnector.vb1_7_3.PlayerApiB173");

    private DeadClass() {}

    /**
     * The name of the class that cannot be initialized when that is why the handler failed, else null. Null as well when the error comes out of another
     * event the handler caused: the broken class is then one of that event's handler, and this one may work the next time.
     */
    public static String of(Throwable t) {
        return of(t, DeadClass::caller);
    }

    /** As {@link #of(Throwable)} for a handler nothing posted to: {@code end} tells the handler's own frame, below which an event is not one it caused. */
    public static String of(Throwable t, java.util.function.Predicate<StackTraceElement> end) {
        Throwable c = t;
        for (int i = 0; c != null && i < 16; i++, c = c.getCause() == c ? null : c.getCause()) {
            String name = name(c);
            if (name != null) return fromInnerEvent(c, end) ? null : name;
        }
        return null;
    }

    /** Why the class cannot be initialized: the first failure of its initializer, which the JVM keeps as a text once the class is refused. */
    public static String reason(Throwable t) {
        Throwable root = t;
        for (int i = 0; i < 16 && root.getCause() != null && root.getCause() != root; i++) root = root.getCause();
        String text = root instanceof ExceptionInInitializerError && root.getMessage() != null ? root.getMessage() : root.toString();
        return text.startsWith("Exception ") ? text.substring("Exception ".length()) : text;
    }

    /** The mod's method the layer called, {@code a.b.Handlers.onJump}, as far as the trace shows it; else an empty text. */
    public static String handler(Throwable t) {
        Throwable c = t;
        for (int i = 0; c != null && i < 16 && name(c) == null; i++) c = c.getCause() == c ? null : c.getCause();
        if (c == null) return "";
        String last = "";
        for (StackTraceElement f : c.getStackTrace()) {
            if (caller(f)) return last;
            String n = f.getClassName();
            if (!layer(n) && !n.startsWith("java.") && !n.startsWith("jdk.") && !n.startsWith("sun.")) last = n + "." + f.getMethodName();
        }
        return "";
    }

    /** A class of the layer: a listener or tick handler of its own may serve several mods, so one mod's broken class must not remove it. */
    public static boolean layer(String className) {
        return className.startsWith("legacyconnector.") || className.startsWith("org.kylebeep.legacyconnector.v");
    }

    private static boolean caller(StackTraceElement f) {
        String n = f.getClassName();
        int nested = n.indexOf('$');
        return CALLERS.contains(nested < 0 ? n : n.substring(0, nested));
    }

    private static String name(Throwable c) {
        String prefix = "Could not initialize class ", message = c.getMessage();
        if (c instanceof NoClassDefFoundError && message != null && message.startsWith(prefix)) return message.substring(prefix.length()).strip();
        if (!(c instanceof ExceptionInInitializerError)) return null;
        // the first use: the initializer's own frame names the class
        if (c.getCause() != null) for (StackTraceElement f : c.getCause().getStackTrace()) if (f.getMethodName().equals("<clinit>")) return f.getClassName();
        return "of the mod";
    }

    private static boolean fromInnerEvent(Throwable c, java.util.function.Predicate<StackTraceElement> end) {
        for (StackTraceElement f : c.getStackTrace()) {
            if (end.test(f)) return false;
            if (f.getClassName().equals("net.neoforged.bus.EventBus") && f.getMethodName().equals("post")) return true;
        }
        return false;
    }
}
