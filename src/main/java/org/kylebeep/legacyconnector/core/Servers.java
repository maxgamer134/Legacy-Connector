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

    /**
     * Whether this is a level of a server that closes its worlds. The game unloads their chunks one by one then. Up to 1.12.2 it wrote them and dropped the
     * worlds: Forge told a tile entity {@code onChunkUnload} in the next tick of its world, and there was none any more.
     */
    public static boolean closing(net.minecraft.world.level.Level level) {
        return level instanceof net.minecraft.server.level.ServerLevel server && server.getServer() != null && !live(server.getServer());
    }

    static boolean live(boolean running, boolean stopped) {
        return running && !stopped;
    }
}
