package org.kylebeep.legacyconnector.v1_20_1;

/**
 * Which thread a legacy (Forge 1.16.5-1.20.1) game event handler runs on. Forge fired its game events on the client's main thread or the server
 * thread, and mods' handlers were written for that; NeoForge 1.21.1 fires some of them elsewhere (item tooltips for the creative search tree are
 * built on background workers since 1.19.3). While a handler runs on such a thread it is marked ({@link #enter}), so state that belongs to the main
 * thread can answer it with a copy of its own ({@link OffThreadRandom}: the client level's random, which a performance mod checks per thread).
 */
public final class LegacyThreads {
    private LegacyThreads() {}

    private static final ThreadLocal<int[]> DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    /** Whether a legacy game event handler runs on this thread, which Forge never ran it on. */
    public static boolean inOffThreadHandler() {
        return DEPTH.get()[0] > 0;
    }

    /** Marks this thread for one handler call when it is not a thread Forge fired game events on; true when it was marked (then call {@link #exit}). */
    static boolean enter() {
        if (homeThread()) return false;
        DEPTH.get()[0]++;
        return true;
    }

    static void exit() {
        DEPTH.get()[0]--;
    }

    /** Whether this thread is the client's main thread or the running server's thread. */
    static boolean homeThread() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.getRunningThread() == Thread.currentThread()) return true;
        var dist = net.neoforged.fml.loading.FMLEnvironment.getDist();
        return dist != null && dist.isClient() && Client.isMainThread();
    }

    /** Its own class so a dedicated server never loads client classes. */
    private static final class Client {
        static boolean isMainThread() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            // before the game exists there is no main thread to compare with: the thread counts as off it (harmless, nothing main-thread-owned exists yet)
            return mc != null && mc.isSameThread();
        }
    }
}
