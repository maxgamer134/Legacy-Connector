package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors;
import org.kylebeep.legacyconnector.core.worldgen.LegacySearches;

/**
 * A legacy mod that calls {@code ChunkProviderServer.loadChunk} itself, from a tick or an event. The old game loaded the chunk on the spot, and 1.7.10 made it when
 * there was none. Every other read of a chunk that is not loaded still finds nothing there (see {@code World.mcc$mayLoadChunks}).
 *
 * <p>A chunk that is saved as finished is loaded on the spot as well: nothing is generated for that, so the server thread waits for the disk only. A chunk that would
 * have to be made is asked for instead ({@link #ask}): the mod gets the answer for an unloaded chunk, and finds the chunk when it asks again a little later.
 *
 * <p>Both are kept for a while from the last call, up to a number of chunks for each level: the game itself lets go of a chunk loaded this way at once, and a mod
 * that calls every tick would have it read and unloaded over and over.
 */
public final class ExplicitLoads {
    /** How long a chunk is kept, in ticks from the last call for it. */
    static final int KEPT = 600;
    /** How many chunks of a level are kept at a time: a mod may call for another one every tick. */
    static final int MOST = 32;
    private static final TicketType<ChunkPos> ASKED = TicketType.create("legacyconnector_asked", Comparator.comparingLong(ChunkPos::toLong), KEPT);
    /** The chunks that are kept, with the tick until which each is. */
    private static final Map<ServerLevel, Long2IntOpenHashMap> OPEN = new WeakHashMap<>();
    private static long loaded, asked, kept, refused;

    private ExplicitLoads() {}

    /**
     * Loads the chunk now if the game only has to read it, and says whether it is there. Not in a structure search or an explicit action, which have bounds of their
     * own, not in the event of a chunk that comes ({@code inEvent}) or goes, and not while a worker has the chunk or one beside it in hand.
     */
    public static boolean now(ServerLevel level, int x, int z, boolean inEvent) {
        if (ReadyChunks.ready(level, x, z)) {
            keep(level, x, z, true); // one that others keep needs nothing
            return true;
        }
        var server = level.getServer();
        if (inEvent || !server.isSameThread() || !server.isRunning() || !LegacySearches.unbounded() || UnloadingChunk.inEvent() || GenerationMonitors.heldHere()) return false;
        var holder = ReadyChunks.holder(level, x, z);
        if (holder != null && holder.task.get() != null || !SavedChunks.whole(level, x, z)) return false;
        for (int i = 0; i < 9; i++) if (i != 4 && !lit(level, x + i / 3 - 1, z + i % 3 - 1)) return false; // the game would make it first
        LegacySearches.suspended(() -> level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, true));
        loaded++;
        keep(level, x, z, false);
        return ReadyChunks.ready(level, x, z);
    }

    private static boolean lit(ServerLevel level, int x, int z) {
        var holder = ReadyChunks.holder(level, x, z);
        var latest = holder == null ? null : holder.getLatestChunk();
        if (latest != null && latest.getPersistedStatus().isOrAfter(ChunkStatus.INITIALIZE_LIGHT)) return true;
        return (holder == null || holder.task.get() == null) && SavedChunks.lit(level, x, z);
    }

    /** Has the game load or make the chunk in its own time and keep it for a while. A structure search asks for none: it looks at thousands. */
    public static void ask(ServerLevel level, int x, int z) {
        asked++;
        keep(level, x, z, false);
    }

    /** Keeps the chunk from now on for {@link #KEPT} ticks; with {@code again} only one that is kept already. */
    private static void keep(ServerLevel level, int x, int z, boolean again) {
        var server = level.getServer();
        if (!server.isSameThread() || !server.isRunning() || LegacySearches.searching()) return;
        int tick = server.getTickCount();
        synchronized (OPEN) {
            var open = OPEN.computeIfAbsent(level, l -> new Long2IntOpenHashMap());
            open.values().removeIf(until -> until - tick <= 0);
            if (!open.containsKey(ChunkPos.asLong(x, z))) {
                if (again) return;
                if (open.size() >= MOST) {
                    refused++;
                    return;
                }
                kept++;
            }
            open.put(ChunkPos.asLong(x, z), tick + KEPT);
        }
        var at = new ChunkPos(x, z);
        level.getChunkSource().addRegionTicket(ASKED, at, 0, at); // the same ticket again starts its time anew
    }

    /** For a look at a running game. */
    public static String counts() {
        return "loaded on the spot " + loaded + ", asked for " + asked + " times, kept " + kept + ", over the bound " + refused;
    }
}
