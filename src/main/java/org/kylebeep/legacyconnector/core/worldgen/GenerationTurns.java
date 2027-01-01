package org.kylebeep.legacyconnector.core.worldgen;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The order in which generation workers waiting for one legacy mod's generation (its monitor, its generator lock) get their turn: the chunk
 * nearest a player first. The legacy code itself still runs one call at a time; only the queue in front of it is ordered, so the chunks a
 * player stands in are generated before the rest of the view distance. Used by {@code LegacyGeneration} (1.7.10 terrain, biomes, population)
 * and {@code LegacyModLocks.generation} (the mods' world generators).
 */
public final class GenerationTurns {
    private GenerationTurns() {}

    private static final Map<Object, Gate> GATES = new ConcurrentHashMap<>();

    /** A turn at a generation monitor; {@link #close} gives it back. */
    public interface Turn extends AutoCloseable {
        @Override
        void close();
    }

    public static final Turn NONE = () -> {};

    /** A turn at {@code monitor} (a generation monitor or a mod's generation lock) for chunk {@code cx, cz} of {@code level}; see {@code LegacyGeneration.turn}. */
    public static Turn turn(Object monitor, net.minecraft.server.level.ServerLevel level, int cx, int cz) {
        if (level == null || held(monitor) || level.getServer().isSameThread()) return NONE;
        boolean preview = RegionChunks.inPreview();
        Turn hold = GenerationHolds.take();
        Turn turn = GATES.computeIfAbsent(monitor, k -> new Gate()).enter(() -> preview ? PREVIEW : priority(level, cx, cz));
        if (hold == NONE) return turn;
        return () -> {
            turn.close();
            hold.close();
        };
    }

    /** A turn at {@code key} with a given priority (lower goes first). */
    public static Turn turn(Object key, int priority) {
        if (held(key)) return NONE;
        return GATES.computeIfAbsent(key, k -> new Gate()).enter(() -> priority);
    }

    public static boolean held(Object monitor) {
        return monitor instanceof java.util.concurrent.locks.ReentrantLock lock ? lock.isHeldByCurrentThread() : Thread.holdsLock(monitor);
    }

    /** Behind every chunk of the level: a server thread may stand still until one of those is done, and nobody waits for a picture of far land. */
    static final int PREVIEW = Integer.MAX_VALUE;

    private record Players(long time, int[] chunks) {}

    private static final Map<net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level>, Players> PLAYERS = new ConcurrentHashMap<>();

    /** Chebyshev distance in chunks to the nearest player of the level (players looked up at most every 50 ms). */
    public static int priority(net.minecraft.server.level.ServerLevel level, int cx, int cz) {
        long now = System.nanoTime();
        Players p = PLAYERS.get(level.dimension());
        if (p == null || now - p.time() > 50_000_000L) {
            int[] chunks = new int[0];
            try {
                var list = level.players().toArray(new net.minecraft.server.level.ServerPlayer[0]); // a copy: the list is the server thread's
                int[] c = new int[list.length * 2];
                int n = 0;
                for (var player : list) {
                    if (player == null) continue;
                    var pos = player.chunkPosition();
                    c[n++] = pos.x;
                    c[n++] = pos.z;
                }
                chunks = java.util.Arrays.copyOf(c, n);
            } catch (RuntimeException e) {
                // a list changing under the copy: no players this time
            }
            PLAYERS.put(level.dimension(), p = new Players(now, chunks));
        }
        int[] c = p.chunks();
        int best = Integer.MAX_VALUE / 2;
        for (int i = 0; i + 1 < c.length; i += 2) best = Math.min(best, Math.max(Math.abs(c[i] - cx), Math.abs(c[i + 1] - cz)));
        return best;
    }

    /** One monitor's queue: the turn goes to the waiting caller with the lowest priority value, then the earliest. */
    private static final class Gate {
        private static final long STALL_NANOS = 1_000_000_000L;
        private final java.util.PriorityQueue<long[]> waiting = new java.util.PriorityQueue<>(
                (a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
        private Thread owner;
        private int depth;
        private long seq;
        private long progress;

        synchronized Turn enter(java.util.function.IntSupplier priority) { // computed only when the caller has to wait
            Thread self = Thread.currentThread();
            if (owner == self) {
                depth++;
                return this::leave;
            }
            if (owner == null && waiting.isEmpty()) {
                take(self);
                return this::leave;
            }
            long[] me = {priority.getAsInt(), seq++};
            waiting.add(me);
            long seen = progress, since = System.nanoTime();
            try {
                while (owner != null || waiting.peek() != me) {
                    if (progress != seen) {
                        seen = progress;
                        since = System.nanoTime();
                    }
                    long left = STALL_NANOS - (System.nanoTime() - since);
                    if (left <= 0) {
                        waiting.remove(me);
                        notifyAll();
                        return NONE; // no progress for a second: straight to the monitor
                    }
                    wait(Math.max(1L, left / 1_000_000L));
                }
            } catch (InterruptedException e) {
                waiting.remove(me);
                notifyAll();
                Thread.currentThread().interrupt();
                return NONE;
            }
            waiting.poll();
            take(self);
            return this::leave;
        }

        private void take(Thread self) {
            owner = self;
            depth = 1;
            progress++;
        }

        synchronized void leave() {
            if (owner != Thread.currentThread()) return;
            if (--depth == 0) {
                owner = null;
                progress++;
                notifyAll();
            }
        }
    }
}
