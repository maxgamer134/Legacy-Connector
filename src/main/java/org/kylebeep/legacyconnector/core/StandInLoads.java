package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import java.util.Comparator;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * Chunks loaded because old mod code wrote into one that was not there ({@code Chunk} and {@code EmptyChunk} stand-ins). The game lets go of a chunk loaded
 * like this in the next tick, and a builder comes back to it for many ticks, so each is kept for a short while from the last write. How many are loaded, and
 * how long the server thread waits for them, is counted. Server thread only.
 */
public final class StandInLoads {
    /** How long a chunk is kept, in ticks from the last write (refreshed at most every {@link #AGAIN} ticks). */
    static final int KEPT = 100;
    static final int AGAIN = 20;
    /** How many chunks of a level are kept at a time. */
    static final int MOST = 512;
    private static final TicketType<ChunkPos> WRITTEN = TicketType.create("legacyconnector_written", Comparator.comparingLong(ChunkPos::toLong), KEPT);
    /** The kept chunks, with the tick each got its ticket last. */
    private static final Map<ServerLevel, Long2IntOpenHashMap> TICKETS = new WeakHashMap<>();
    private static final Counts COUNTS = new Counts();
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    private StandInLoads() {}

    /** Runs {@code loader}, which loads or makes the chunk and says whether it is there; counts it and keeps the chunk. */
    public static boolean load(ServerLevel level, int x, int z, BooleanSupplier loader) {
        long start = System.nanoTime();
        if (!loader.getAsBoolean()) return false;
        int tick = level.getServer().getTickCount();
        if (COUNTS.loaded(tick, System.nanoTime() - start)) {
            LOG.info("Old mod code writes into chunks that are not loaded, and each is loaded or made on the spot: {}", counts());
        }
        var kept = TICKETS.computeIfAbsent(level, l -> new Long2IntOpenHashMap());
        kept.values().removeIf(since -> tick - since >= KEPT);
        if (kept.size() < MOST || kept.containsKey(ChunkPos.asLong(x, z))) ticket(level, kept, x, z, tick);
        return true;
    }

    /** A further write into a chunk that is there: one kept here is kept from now. */
    public static void written(ServerLevel level, int x, int z) {
        var kept = TICKETS.get(level);
        if (kept == null) return;
        long at = ChunkPos.asLong(x, z);
        int tick = level.getServer().getTickCount();
        if (kept.containsKey(at) && tick - kept.get(at) >= AGAIN) ticket(level, kept, x, z, tick);
    }

    private static void ticket(ServerLevel level, Long2IntOpenHashMap kept, int x, int z, int tick) {
        kept.put(ChunkPos.asLong(x, z), tick);
        var pos = new ChunkPos(x, z);
        level.getChunkSource().addRegionTicket(WRITTEN, pos, 0, pos);
    }

    /** For a look at a running game. */
    public static String counts() {
        return COUNTS.toString();
    }

    static final class Counts {
        /** A tick with more loads than this is worth a log line, at most one a minute. */
        static final int MANY = 4;
        private long loads, nanos;
        private int tick = -1, inTick, most, told = -1;

        /** One more; whether to log. */
        boolean loaded(int now, long took) {
            loads++;
            nanos += took;
            inTick = now == tick ? inTick + 1 : 1;
            tick = now;
            most = Math.max(most, inTick);
            if (inTick <= MANY || told >= 0 && now - told >= 0 && now - told < 1200) return false;
            told = now;
            return true;
        }

        @Override
        public String toString() {
            return loads + " loads, " + nanos / 1_000_000 + " ms, at most " + most + " in one tick";
        }
    }
}
