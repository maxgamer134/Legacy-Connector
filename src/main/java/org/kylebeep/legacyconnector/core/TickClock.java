package org.kylebeep.legacyconnector.core;

import java.lang.reflect.Field;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import org.slf4j.LoggerFactory;

/**
 * The time from which a dedicated server's watchdog counts the current tick ({@code MinecraftServer.nextTickTimeNanos}). The watchdog starts once the worlds are
 * loaded, before the starting and started events, and the server sets the time anew only after the last handler of both ({@code runServer}). A handler that
 * makes land goes on, chunk by chunk, and is not hanging.
 */
public final class TickClock {
    private static final Field TIME = time();

    private TickClock() {}

    private static Field time() {
        try {
            Field f = MinecraftServer.class.getDeclaredField("nextTickTimeNanos");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector").warn("The server's tick time cannot be set: {}. Mods that load much land while the server starts may meet the watchdog", e.toString());
            return null;
        }
    }

    /**
     * The tick counts from now. For a server that has not begun to tick (it sets the time itself before its first tick), and in a tick that is late by
     * seconds already: the game would drop the ticks it missed in any case, and say that it cannot keep up.
     */
    public static void restart(MinecraftServer server) {
        if (TIME == null) return;
        try {
            TIME.setLong(server, Util.getNanos());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e); // made accessible above
        }
    }
}
