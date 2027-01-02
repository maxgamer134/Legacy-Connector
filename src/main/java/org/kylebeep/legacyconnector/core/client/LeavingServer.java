package org.kylebeep.legacyconnector.core.client;

/**
 * Legacy code hears that the client left its server while the connection closes: up to 1.12.2 the integrated server still counted as running then. The
 * modern client has dropped it by the time it says so, and a mod that tells single player from a remote server there took its own world for a remote
 * one (one put back a config it had only saved on a remote server: its null, and every later world had none).
 */
public final class LeavingServer {
    private static volatile Thread leaving;

    private LeavingServer() {}

    /** Runs the legacy handlers of the event; {@code integrated}: the server left is the client's own. */
    public static void during(boolean integrated, Runnable handlers) {
        Thread before = leaving;
        if (integrated) leaving = Thread.currentThread();
        try {
            handlers.run();
        } finally {
            leaving = before;
        }
    }

    /** Whether this thread is telling legacy code that the client leaves its own server. */
    public static boolean integrated() {
        return leaving == Thread.currentThread();
    }
}
