package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.slf4j.LoggerFactory;

/**
 * What the packets and clicks of one player may load together ({@link LegacySearches#action}). Each of them has bounds of its own, but a client that sends
 * one after the other, each with another far position, would keep the server loading: over any ten seconds one player's packets, clicks and commands get
 * {@link #CHUNKS} chunks, and the teleporters and structure searches they set off have windows of their own. When one is used up, unloaded chunks read as
 * empty, as they do outside an action; a search is never stopped by it on the way, only the next one starts without chunks ({@link #maySearch}).
 * Commands of operators and what no player asked for (command blocks, portals, the spawn place of a joining player) are not counted here.
 */
public final class PlayerLoads {
    static final int CHUNKS = 64;
    static final long MILLIS = 10_000;
    /** Two whole portal searches a minute; the chunks of a portal somebody stays near are loaded anyway. */
    static final int ARRIVAL_CHUNKS = 2 * LegacySearches.Action.ARRIVAL.chunks;
    static final long ARRIVAL_MILLIS = 60_000;
    /** Four whole structure searches a minute; one that finds its place after a few chunks counts only those. */
    static final int SEARCH_CHUNKS = 4 * LegacySearches.MAX_CHUNKS;
    static final long SEARCH_MILLIS = 60_000;

    private static final Map<UUID, PlayerLoads> PLAYERS = new ConcurrentHashMap<>();
    private static boolean listening;

    private final String name;
    private final LongSupplier clock;
    private final Window requests = new Window(CHUNKS, MILLIS);
    private Window arrivals;
    private Window searches;
    private boolean reported;

    PlayerLoads(String name, LongSupplier clock) {
        this.name = name;
        this.clock = clock;
    }

    /** The windows of a real player, null for anybody else. They last until the player leaves; one that has left already gets none that is kept. */
    static PlayerLoads of(net.minecraft.world.entity.player.Player player) {
        if (!LegacySearches.isClick(player)) return null;
        ServerPlayer sp = (ServerPlayer) player;
        if (sp.hasDisconnected()) return create(sp);
        listen();
        return PLAYERS.computeIfAbsent(sp.getUUID(), id -> create(sp));
    }

    private static PlayerLoads create(ServerPlayer player) {
        return new PlayerLoads(player.getGameProfile().getName(), () -> System.nanoTime() / 1_000_000L);
    }

    private static synchronized void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer) PLAYERS.remove(e.getEntity().getUUID());
        });
        WorldStateReset.onServerStopped(PLAYERS::clear);
    }

    /** One more chunk for an action of this player, or false when the window is used up. */
    synchronized boolean take(LegacySearches.Action kind) {
        Window window = requests;
        if (kind == LegacySearches.Action.ARRIVAL) {
            if (arrivals == null) arrivals = new Window(ARRIVAL_CHUNKS, ARRIVAL_MILLIS);
            window = arrivals;
        }
        if (window.take(clock.getAsLong())) return true;
        report(window);
        return false;
    }

    /** Whether a structure search of this player may load chunks; asked once, before it starts. */
    synchronized boolean maySearch() {
        if (searches == null || !searches.full(clock.getAsLong())) return true;
        report(searches);
        return false;
    }

    /** A search of this player has ended and loaded so many chunks. */
    synchronized void searched(int chunks) {
        if (chunks <= 0) return;
        if (searches == null) searches = new Window(SEARCH_CHUNKS, SEARCH_MILLIS);
        long now = clock.getAsLong();
        for (int i = 0; i < chunks; i++) searches.add(now);
    }

    private void report(Window window) {
        if (!reported) {
            reported = true;
            LoggerFactory.getLogger("LegacyConnector/Structures").warn("The packets and clicks of {} made legacy code load {} chunks within {} s; "
                    + "until that is over, unloaded chunks read as empty for them (logged once for each stay of a player)", name, window.times.length, window.millis / 1000);
        }
    }

    /** At most so many in any span of so many milliseconds: remembers when each of the last ones was, in a ring. */
    static final class Window {
        final long[] times;
        final long millis;
        private int next;
        private int filled;

        Window(int most, long millis) {
            this.times = new long[most];
            this.millis = millis;
        }

        boolean take(long now) {
            if (full(now)) return false;
            add(now);
            return true;
        }

        boolean full(long now) {
            return filled == times.length && now - times[next] < millis; // the oldest of the last ones is still inside
        }

        void add(long now) {
            times[next] = now;
            next = (next + 1) % times.length;
            if (filled < times.length) filled++;
        }
    }
}
