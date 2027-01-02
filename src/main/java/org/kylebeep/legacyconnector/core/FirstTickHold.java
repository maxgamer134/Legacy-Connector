package org.kylebeep.legacyconnector.core;

import it.unimi.dsi.fastutil.longs.Long2BooleanOpenHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Whether an old mod's tile entity that world generation placed waits with its first tick. Such a one may reach far in that tick or soon after (a
 * village's wall is built by a tile entity, chunks away from it), and what it reaches into is read and written at once, as 1.7.10 did, whose chunks
 * cost a fraction of today's: beside land still being generated the server stood seconds waiting. While chunks around it are on their way it does not
 * tick; the worker threads finish them meanwhile, for {@value #MAX_TICKS} ticks at most.
 *
 * <p>Generation placed it when it came with a new chunk, or a generator's late write made it. One that a player, a mod's tick or a command places starts
 * at once. The marks are in memory only: a chunk that is unloaded while one waits saves its tile entity as any other, and it ticks at once when loaded
 * again.
 */
public final class FirstTickHold {
    private FirstTickHold() {}

    static final int RADIUS = 6, MAX_TICKS = 200;
    /** What {@link #next} answers once the tile entity ticks. */
    public static final int STARTED = -1;

    /** The new count of ticks waited, or {@link #STARTED}. {@code generated} is asked before the first tick only. */
    public static int next(int waited, BooleanSupplier generated, BooleanSupplier onTheWay) {
        if (waited == STARTED || waited == 0 && !generated.getAsBoolean()) return STARTED;
        return waited < MAX_TICKS && onTheWay.getAsBoolean() ? waited + 1 : STARTED;
    }

    /** By level and chunk, the places of the tile entities generation made that have not ticked. On the server thread. */
    private static final Map<Object, Map<Long, Set<BlockPos>>> MARKS = new WeakHashMap<>();

    public static void mark(Object level, BlockPos pos) {
        MARKS.computeIfAbsent(level, l -> new HashMap<>()).computeIfAbsent(ChunkPos.asLong(pos), c -> new HashSet<>()).add(pos.immutable());
    }

    /** Whether the place was marked; it is not any more. */
    public static boolean take(Object level, BlockPos pos) {
        Map<Long, Set<BlockPos>> chunks = MARKS.get(level);
        Set<BlockPos> here = chunks == null ? null : chunks.get(ChunkPos.asLong(pos));
        if (here == null || !here.remove(pos)) return false;
        if (here.isEmpty()) chunks.remove(ChunkPos.asLong(pos));
        return true;
    }

    public static void unloaded(Object level, ChunkPos at) {
        Map<Long, Set<BlockPos>> chunks = MARKS.get(level);
        if (chunks != null) chunks.remove(at.toLong());
    }

    private static boolean listening;

    /** From registration on: whatever a new chunk holds when it is loaded, generation placed. */
    public static synchronized void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.isNewChunk() && e.getLevel() instanceof ServerLevel level) for (BlockPos pos : e.getChunk().getBlockEntitiesPos()) mark(level, pos);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level) unloaded(level, e.getChunk().getPos());
        });
    }

    // one answer a chunk and tick: new land has many tile entities in one chunk
    private static ServerLevel cachedLevel;
    private static long cachedTick;
    private static final Long2BooleanOpenHashMap CACHE = new Long2BooleanOpenHashMap();

    /** Whether a chunk within {@value #RADIUS} of this one is asked for and not finished. On the server thread. */
    public static boolean onTheWay(ServerLevel level, ChunkPos at) {
        if (level != cachedLevel || level.getGameTime() != cachedTick) {
            CACHE.clear();
            cachedLevel = level;
            cachedTick = level.getGameTime();
        }
        long key = at.toLong();
        if (CACHE.containsKey(key)) return CACHE.get(key);
        boolean pending = false;
        for (int x = at.x - RADIUS; !pending && x <= at.x + RADIUS; x++) {
            for (int z = at.z - RADIUS; !pending && z <= at.z + RADIUS; z++) pending = level.getChunkSource().hasChunk(x, z) && !ReadyChunks.ready(level, x, z);
        }
        CACHE.put(key, pending);
        return pending;
    }

    /** At a server's stop: no level is kept. */
    public static void drop() {
        CACHE.clear();
        cachedLevel = null;
        MARKS.clear();
    }
}
