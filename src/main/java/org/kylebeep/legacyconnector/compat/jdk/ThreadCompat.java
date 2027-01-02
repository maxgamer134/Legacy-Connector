package org.kylebeep.legacyconnector.compat.jdk;

/**
 * Legacy Minecraft named its game thread "Client thread" (1.7 to 1.12) and mods told the sides apart by that name
 * ({@code Thread.currentThread().getName().equals("Client thread")}); 1.21 names it "Render thread". A hosted legacy mod reads the old name.
 * The server thread keeps its name ("Server thread").
 */
public final class ThreadCompat {
    private ThreadCompat() {}

    public static String getName(Thread thread) {
        String name = thread.getName();
        return "Render thread".equals(name) ? "Client thread" : name;
    }

    /**
     * Java 8's {@code Thread.stop(Throwable)}, which Java 21 lacks. On the current thread it threw the argument (code used it to throw a checked
     * exception unchecked); that still happens. Another thread cannot be made to throw any more and is interrupted instead, which ends it when it
     * is waiting or asks (a watchdog over a long operation).
     */
    public static void stop(Thread thread, Throwable thrown) {
        if (thread == Thread.currentThread()) ThreadCompat.<RuntimeException>sneaky(thrown);
        else thread.interrupt();
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneaky(Throwable thrown) throws T {
        throw (T) thrown;
    }
}
