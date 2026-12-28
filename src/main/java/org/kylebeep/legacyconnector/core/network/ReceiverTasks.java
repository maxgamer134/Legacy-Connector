package org.kylebeep.legacyconnector.core.network;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.util.thread.ReentrantBlockableEventLoop;

/**
 * Keeps the order a packet receiver of an old mod had. Up to 1.20.1 it ran on the network thread, so the work it gave the game thread
 * ({@code client.execute(...)}) was queued before the packets that came after it. Here the receiver runs on the game thread, in a task, where
 * the same call queues the work behind packets that already wait: a mod's own entity spawn packet was applied after the game's packet that
 * seats a player on that entity. What the receiver queues for its own thread runs right after it instead: after the receiver has returned, never
 * inside it, and before the next packet. What those tasks queue in turn is queued as usual. Only the game loops ({@code Minecraft}, the server) are
 * concerned, not other executors of the thread (the chunk source's, which the thread waits on); and a receiver that starts waiting
 * ({@code managedBlock}) gets what it queued back into the loop, or it would wait for itself.
 */
public final class ReceiverTasks {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
    private static final ThreadLocal<List<Runnable>> QUEUED = new ThreadLocal<>();

    private ReceiverTasks() {}

    public static void run(Runnable receiver) {
        if (QUEUED.get() != null) {
            receiver.run();
            return;
        }
        List<Runnable> queued = new ArrayList<>();
        QUEUED.set(queued);
        try {
            receiver.run();
        } finally {
            QUEUED.remove(); // what these tasks queue in turn waits its turn, as it did
            for (Runnable task : queued) {
                try {
                    task.run();
                } catch (Exception e) {
                    LOGGER.error("A task a packet receiver queued failed", e);
                }
            }
        }
    }

    /** From the event loop: true when the task is kept for the receiver that is running on this loop's thread. */
    public static boolean keep(BlockableEventLoop<?> loop, Runnable task) {
        List<Runnable> queued = QUEUED.get();
        if (queued == null || !(loop instanceof ReentrantBlockableEventLoop<?>) || !loop.isSameThread()) return false;
        queued.add(task);
        return true;
    }

    /** From the event loop, as its thread starts to wait on it: what was kept goes into the queue, and the rest of the receiver queues as usual. */
    public static <R extends Runnable> void release(BlockableEventLoop<R> loop) {
        List<Runnable> queued = QUEUED.get();
        if (queued == null || !(loop instanceof ReentrantBlockableEventLoop<?>) || !loop.isSameThread()) return;
        QUEUED.remove();
        @SuppressWarnings("unchecked") // they were handed to this loop's tell, so they are its own kind of task
        List<R> tasks = (List<R>) (List<?>) queued;
        tasks.forEach(loop::schedule);
        queued.clear();
    }
}
