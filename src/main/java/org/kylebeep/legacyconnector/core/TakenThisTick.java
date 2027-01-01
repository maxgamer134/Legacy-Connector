package org.kylebeep.legacyconnector.core;

import com.google.common.collect.MapMaker;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.world.level.Level;

/**
 * Lists the old game kept and this layer makes from the present game's at each read ({@code Chunk.entityLists}, {@code ChunkProviderServer.loadedChunks},
 * {@code World.activeChunkSet}). What a mod takes out of one stays out for the rest of the tick, so that a loop until it is empty ends; the game itself
 * keeps its chunk or entity. Held by number, never by object: a value that reached its key would keep a closed world.
 */
public final class TakenThisTick {
    private static final Map<Object, TakenThisTick> OF = new MapMaker().weakKeys().makeMap();
    private static final Map<Object, Kept> KEPT = new MapMaker().weakKeys().makeMap();

    private record Kept(long tick, Set<?> set) {}

    private final LongOpenHashSet out = new LongOpenHashSet();
    private long tick;

    private TakenThisTick() {}

    public static void take(Object holder, Level level, long number) {
        TakenThisTick t = OF.computeIfAbsent(holder, h -> new TakenThisTick());
        synchronized (t) {
            long now = LevelMoves.tick(level);
            if (t.tick != now) t.out.clear();
            t.tick = now;
            t.out.add(number);
        }
    }

    public static void putBack(Object holder, long number) {
        TakenThisTick t = OF.get(holder);
        if (t == null) return;
        synchronized (t) {
            t.out.remove(number);
        }
    }

    public static boolean isOut(Object holder, Level level, long number) {
        TakenThisTick t = OF.isEmpty() ? null : OF.get(holder);
        if (t == null) return false;
        synchronized (t) {
            return t.tick == LevelMoves.tick(level) && t.out.contains(number);
        }
    }

    /** The set the old game filled once per tick and kept: the same object, with what a mod did to it, until the next. It must not reach the level. */
    @SuppressWarnings("unchecked")
    public static <E> Set<E> kept(Level level, Supplier<Set<E>> made) {
        long now = LevelMoves.tick(level);
        Kept kept = KEPT.get(level);
        if (kept == null || kept.tick != now) KEPT.put(level, kept = new Kept(now, made.get()));
        return (Set<E>) kept.set;
    }
}
