package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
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
 * that calls every tick would have it read and unloaded over and over. The machines in it work for that time, as they did in every loaded chunk of the old games.
 *
 * <p>1.12.2's {@code provideChunk} (and {@code World.getChunk}) loaded a chunk too, and took it off the list of those to unload. Some chunk loaders are nothing but a
 * tick handler that calls it for each of their chunks ({@link #fetched}).
 */
public final class ExplicitLoads {
    /** How long a chunk is kept, in ticks from the last call for it. */
    static final int KEPT = 600;
    /** How many chunks of a level are kept at a time: a mod may call for another one every tick. */
    static final int MOST = 32;
    /** In how many ticks a handler has to fetch a chunk before it counts as one it wants to keep: a spawner that tries places at random never does that. */
    static final int RUNNING = 20;
    /** So many ticks may lie between two of them: a handler whose mod generates land is put off for some ticks ({@link LegacyTickTurns}). */
    static final int GAP = 20;
    /** In how many ticks, no more than {@link #GAP} apart, a tile entity has to wait for a chunk before it is kept. */
    static final int WAITED = 3;
    /** How many chunks of a level are kept for tick handlers at a time. */
    static final int MOST_FETCHED = 128;
    /** How many of them are read from the disk in one tick; the others have their turn in the next ones. */
    static final int READ_AT_ONCE = 4;
    private static final TicketType<ChunkPos> ASKED = TicketType.create("legacyconnector_asked", Comparator.comparingLong(ChunkPos::toLong), KEPT);
    /** The chunks that are kept, with the tick until which each is. */
    private static final Map<ServerLevel, Long2IntOpenHashMap> OPEN = new WeakHashMap<>();
    /** The same for chunks a tick handler fetches in every tick. */
    private static final Map<ServerLevel, Long2IntOpenHashMap> FETCHED = new WeakHashMap<>();
    /** What tick handlers fetched last; server thread only. */
    private static final Map<ServerLevel, Runs> RUNS = new WeakHashMap<>();
    /** The chunks tile entities waited for lately; server thread only. */
    private static final Map<ServerLevel, Runs> AWAITED = new WeakHashMap<>();
    /** Whether an old mod's handler of a server or world tick runs; set by the server thread. */
    private static boolean handler;
    private static long loaded, asked, kept, refused;
    private static boolean told;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private ExplicitLoads() {}

    /**
     * Loads the chunk now if the game only has to read it, and says whether it is there. Not in a structure search or an explicit action, which have bounds of their
     * own, not in the event of a chunk that comes ({@code inEvent}) or goes, and not while a worker has the chunk or one beside it in hand.
     */
    public static boolean now(ServerLevel level, int x, int z, boolean inEvent) {
        return now(level, x, z, inEvent, false);
    }

    private static boolean now(ServerLevel level, int x, int z, boolean inEvent, boolean fetched) {
        if (ReadyChunks.ready(level, x, z)) {
            // one that others keep needs nothing, unless it has machines that stand still: the edge of what a player sees is only loaded
            keep(level, x, z, level.shouldTickBlocksAt(ChunkPos.asLong(x, z)) || !machines(level, x, z), fetched);
            return true;
        }
        var server = level.getServer();
        if (inEvent || !server.isSameThread() || !server.isRunning() || !LegacySearches.unbounded() || UnloadingChunk.inEvent() || UnloadingChunk.leavingTile()
                || GenerationMonitors.heldHere()) return false;
        var holder = ReadyChunks.holder(level, x, z);
        if (holder != null && holder.task.get() != null || !SavedChunks.whole(level, x, z)) return false;
        for (int i = 0; i < 9; i++) if (i != 4 && !lit(level, x + i / 3 - 1, z + i % 3 - 1)) return false; // the game would make it first
        LegacySearches.suspended(() -> level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, true));
        loaded++;
        keep(level, x, z, false, fetched);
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
        keep(level, x, z, false, false);
    }

    /** Runs the handlers old mods have for a server or world tick: what they fetch in every tick is kept, see {@link #fetched}. */
    public static void inHandlers(Runnable handlers) {
        boolean outer = handler;
        handler = true;
        try {
            handlers.run();
        } finally {
            handler = outer;
        }
    }

    /** The chunks of one level that tick handlers fetched lately: in how many ticks (high half) and when last (low half). */
    private static final class Runs {
        final Long2LongOpenHashMap chunks = new Long2LongOpenHashMap();
        int swept, readIn, read;

        /** Whether one more may be read from the disk in this tick. */
        boolean mayRead(int tick) {
            if (readIn != tick) read = 0;
            readIn = tick;
            return read < READ_AT_ONCE;
        }

        int fetched(int tick, long pos) {
            if (tick - swept > GAP || tick < swept) {
                chunks.values().removeIf(run -> tick - (int) run > GAP || tick < (int) run);
                swept = tick;
            }
            long run = chunks.get(pos);
            int times = (int) (run >>> 32), last = (int) run;
            if (times > 0 && last == tick) return times;
            times = times > 0 && tick > last && tick - last <= GAP ? Math.min(times + 1, RUNNING) : 1;
            chunks.put(pos, (long) times << 32 | tick & 0xFFFFFFFFL);
            return times;
        }
    }

    /**
     * 1.12.2: {@code provideChunk} was called. When a tick handler does so for the same chunk again and again ({@link #RUNNING} ticks, {@link #GAP} apart at
     * most), the chunk is loaded if it is not there and kept from the last call, so that machines in it work as they did in every loaded chunk. One that works because
     * of something else gets nothing until that lets go: many handlers walk over all the land around players.
     */
    public static void fetched(ServerLevel level, int x, int z) {
        if (!handler) return;
        var server = level.getServer();
        if (!server.isSameThread() || !server.isRunning()) return;
        var runs = RUNS.computeIfAbsent(level, l -> new Runs());
        if (runs.fetched(server.getTickCount(), ChunkPos.asLong(x, z)) < RUNNING) return;
        // asked before it is loaded: one that finds no room would be let go of at once, and read again in the next tick
        if (!ReadyChunks.ready(level, x, z) && (!room(level, x, z) || !runs.mayRead(server.getTickCount()))) return;
        long before = loaded;
        boolean there = now(level, x, z, false, true);
        if (loaded != before) runs.read++;
        if (there) return;
        asked++;
        keep(level, x, z, false, true);
    }

    /**
     * A tile entity waited for the chunk in its own tick ({@link TileTickReads}) and has it now. The game lets go of it at once: one it waits for again and again, a quarry
     * that holds only the chunk it stands in, is kept like those of a tick handler. 1.7.10 and 1.12.2 had such a chunk until the next save at least.
     */
    static void awaited(ServerLevel level, int x, int z) {
        if (AWAITED.computeIfAbsent(level, l -> new Runs()).fetched(level.getServer().getTickCount(), ChunkPos.asLong(x, z)) >= WAITED) keep(level, x, z, false, true);
    }

    /** Whether a chunk of a tick handler is kept already or can be. */
    private static boolean room(ServerLevel level, int x, int z) {
        int tick = level.getServer().getTickCount();
        synchronized (OPEN) {
            var open = FETCHED.get(level);
            if (open == null) return true;
            open.values().removeIf(until -> until - tick <= 0);
            if (open.size() < MOST_FETCHED || open.containsKey(ChunkPos.asLong(x, z))) return true;
        }
        noRoom(level, x, z);
        return false;
    }

    private static void noRoom(ServerLevel level, int x, int z) {
        refused++;
        if (told) return;
        told = true;
        LOG.warn("Old mods keep more than {} chunks of {} loaded from their tick handlers: chunk {}, {} and others are not (said once)", MOST_FETCHED,
                level.dimension().location(), x, z);
    }

    /**
     * A chunk that a mod loads with {@code loadChunk} in one of the server's start events ({@link LegacySearches#starting()}), which has loaded it already unless it
     * is out of bounds. It is kept like the others: the first tick would let go of it. One that is not there is asked for.
     */
    public static void whileStarting(ServerLevel level, int x, int z) {
        if (!LegacySearches.starting()) return;
        var holder = ReadyChunks.holder(level, x, z);
        // a chunk that was only read has a ticket of the lowest level for a full chunk
        if (holder != null && holder.getTicketLevel() < ChunkLevel.byStatus(FullChunkStatus.FULL) && ReadyChunks.ready(level, x, z)) return; // others keep it
        if (!ReadyChunks.ready(level, x, z)) asked++;
        keep(level, x, z, false, false);
    }

    /** Keeps the chunk from now on for {@link #KEPT} ticks; with {@code again} only one that is kept already. */
    private static void keep(ServerLevel level, int x, int z, boolean again, boolean fetched) {
        var server = level.getServer();
        if (!server.isSameThread() || !server.isRunning() || LegacySearches.searching()) return;
        int tick = server.getTickCount();
        synchronized (OPEN) {
            var open = (fetched ? FETCHED : OPEN).computeIfAbsent(level, l -> new Long2IntOpenHashMap());
            open.values().removeIf(until -> until - tick <= 0);
            if (!open.containsKey(ChunkPos.asLong(x, z))) {
                if (again) return;
                if (open.size() >= (fetched ? MOST_FETCHED : MOST)) {
                    if (fetched) noRoom(level, x, z);
                    else refused++;
                    return;
                }
                kept++;
            }
            open.put(ChunkPos.asLong(x, z), tick + KEPT);
        }
        var at = new ChunkPos(x, z);
        // the same ticket again starts its time anew; one step nearer the block entities of the chunk are ticked, for which the game wants the chunks around it too
        level.getChunkSource().addRegionTicket(ASKED, at, machines(level, x, z) ? 1 : 0, at);
    }

    /** Whether the chunk has block entities; one that is saved and not there yet may have some. Far from players nothing else ran in the old games either. */
    private static boolean machines(ServerLevel level, int x, int z) {
        var chunk = ReadyChunks.now(level, x, z);
        return chunk != null ? !chunk.getBlockEntities().isEmpty() : SavedChunks.whole(level, x, z);
    }

    /** For a look at a running game. */
    public static String counts() {
        return "loaded on the spot " + loaded + ", asked for " + asked + " times, kept " + kept + ", over the bound " + refused;
    }
}
