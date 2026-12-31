package org.kylebeep.legacyconnector.core.degraded;

import java.lang.ref.WeakReference;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * What the game was doing when a call was counted. Mods call old API while they load whether anybody plays or not; only a call while playing
 * can be behind something a player sees.
 *
 * <ul>
 *   <li>On a client, playing is from the join of a world or server to leaving it. A pause does not end it: the screen is still drawn. The
 *       integrated server's own start and stop lie outside, so a second world starts with {@link #OPENING} again.</li>
 *   <li>On a dedicated server, playing is from "server started" to its stop, with or without players: its levels tick either way.</li>
 * </ul>
 *
 * <p>The stage is one for the whole game: a call on any thread belongs to the stage of its moment.
 */
public enum LedgerStage {
    /** Until every mod has finished loading. */
    LOADING,
    /** Between loading and playing: the title screen, a world being opened (its first chunks included), a world being closed. */
    OPENING,
    PLAYING;

    /** The ordinal of the current stage. Written under the lock of this class only. */
    static volatile int now;

    private static boolean played;
    /** The server started last: a late stop of an older one says nothing about the world open now. */
    private static WeakReference<Object> server = new WeakReference<>(null);

    public static LedgerStage current() {
        return values()[now];
    }

    /** Whether a world was played in this session at all. */
    public static synchronized boolean played() {
        return played;
    }

    public static void register(IEventBus modBus, IEventBus game, Dist dist) {
        // the queued work runs after the handlers of every mod
        modBus.addListener(FMLLoadCompleteEvent.class, e -> e.enqueueWork(LedgerStage::loadComplete));
        boolean dedicated = dist.isDedicatedServer();
        game.addListener(EventPriority.HIGHEST, ServerAboutToStartEvent.class, e -> serverStarting(e.getServer()));
        // the mods' own handlers of the start still belong to it
        game.addListener(EventPriority.LOWEST, ServerStartedEvent.class, e -> serverStarted(dedicated));
        game.addListener(EventPriority.HIGHEST, ServerStoppingEvent.class, e -> serverStopped(e.getServer()));
        // after a crash of the server this is the only one posted
        game.addListener(EventPriority.HIGHEST, ServerStoppedEvent.class, e -> serverStopped(e.getServer()));
        if (dist.isClient()) ClientHook.register(game);
    }

    static synchronized void loadComplete() {
        if (now == LOADING.ordinal()) now = OPENING.ordinal();
    }

    static synchronized void serverStarting(Object starting) {
        server = new WeakReference<>(starting);
        now = OPENING.ordinal();
    }

    static synchronized void serverStarted(boolean dedicated) {
        // a client's own server is ready before its player has joined
        if (dedicated) playing();
    }

    static synchronized void serverStopped(Object stopped) {
        if (server.get() == stopped) now = OPENING.ordinal();
    }

    static synchronized void clientJoined() {
        playing();
    }

    static synchronized void clientLeft() {
        now = OPENING.ordinal();
    }

    private static void playing() {
        played = true;
        now = PLAYING.ordinal();
    }

    /** Back to the start of the game (tests). */
    static synchronized void reset() {
        now = LOADING.ordinal();
        played = false;
        server = new WeakReference<>(null);
    }

    /** Client-only event classes stay out of this class's linkage on a server. */
    private static final class ClientHook {
        static void register(IEventBus game) {
            game.addListener(EventPriority.HIGHEST, net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn.class, e -> clientJoined());
            // also posted, without a player, when a join breaks off
            game.addListener(EventPriority.LOWEST, net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut.class, e -> clientLeft());
        }
    }
}
