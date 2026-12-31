package org.kylebeep.legacyconnector.core.worldgen;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.minecraft.server.level.ChunkResult;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * A legacy generator that asks the real level for a chunk on a generation worker, although its world is the generation region. The chunk often waits for
 * the very chunk the generator makes, so neither ever arrived: no chunk was made any more, and the server thread waited with them (#770). Every way the
 * layer hands out the level is meant to answer from the region; where one is missed, or a mod found a way of its own, the wait ends after a while with an
 * error in that generator, as any other fault of a mod, and the world goes on.
 */
public final class GenerationChunkWait {
    private static final Logger LOG = LogManager.getLogger("LegacyConnector/GenerationWait");
    /** Long enough for a chunk that really is on its way. */
    static final long FIRST_MILLIS = 20_000;
    /** Once a wait was in vain the next ones of the same kind are too, and a building asks for thousands of blocks. */
    static final long NEXT_MILLIS = 2_000;
    static volatile boolean inVain;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onServerStopped(() -> inVain = false); // the next world gets the long limit again
    }

    private GenerationChunkWait() {}

    /** The threads that wait here now. */
    private static final java.util.Set<Thread> WAITING = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static boolean waits(Thread thread) {
        return WAITING.contains(thread);
    }

    /** The same for a thread known by its id. */
    public static boolean waits(long thread) {
        for (Thread waiting : WAITING) if (waiting.threadId() == thread) return true;
        return false;
    }

    private static void over() {
        WAITING.remove(Thread.currentThread());
        org.kylebeep.legacyconnector.core.RingLock.takeBack();
    }

    /** {@code future.join()} on a worker, for a step of terrain that others work out. */
    public static <T> T join(CompletableFuture<T> future) {
        boolean first = WAITING.add(Thread.currentThread());
        try {
            return future.join();
        } finally {
            if (first) over();
        }
    }

    /** The chunk when it arrives in time (null when there is none and it was not to be loaded), else an {@link IllegalStateException}. */
    public static <T> T await(CompletableFuture<ChunkResult<T>> chunk, int x, int z, boolean load) {
        return await(chunk, x, z, load, inVain ? NEXT_MILLIS : FIRST_MILLIS);
    }

    static <T> T await(CompletableFuture<ChunkResult<T>> chunk, int x, int z, boolean load, long millis) {
        ChunkResult<T> result;
        boolean first = WAITING.add(Thread.currentThread());
        try {
            result = chunk.get(millis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            var error = new IllegalStateException("A legacy generator asked the world itself for chunk [" + x + ", " + z + "] and got none in " + millis
                    + " ms: the chunk most likely waits for the one this generator is making. The generator is stopped here.");
            if (!inVain) LOG.error("A legacy generator waited for a chunk that cannot arrive (logged once; the stack says who asked)", error);
            inVain = true;
            throw error;
        } catch (ExecutionException e) {
            throw new CompletionException(e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for chunk [" + x + ", " + z + "]", e);
        } finally {
            if (first) over();
        }
        T got = result.orElse(null);
        if (got == null && load) throw new IllegalStateException("Chunk [" + x + ", " + z + "] was not there: " + result.getError());
        return got;
    }
}
