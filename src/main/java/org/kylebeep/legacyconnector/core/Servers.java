package org.kylebeep.legacyconnector.core;

import net.minecraft.server.MinecraftServer;

/** What the game does not say in one word about a server. */
public final class Servers {
    private Servers() {}

    /**
     * Whether the server runs its ticks: false from the moment it stops, also when it stops because of a crash. {@code isRunning()} alone stays true then
     * (nobody halted it), and code that may wait for chunks in a running server went on loading them while the crashed one saved its worlds.
     */
    public static boolean live(MinecraftServer server) {
        return live(server.isRunning(), server.isStopped());
    }

    static boolean live(boolean running, boolean stopped) {
        return running && !stopped;
    }
}
