package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** A writer is looked for, counted and queued in one step: whoever queues another at that moment waits for the queue. */
class ThreadedFileIOQueueTest {
    /** What the queue's own thread and other callers wait for is the list itself. */
    private static final class Queue extends ArrayList<Object> {
        final List<String> seen = new ArrayList<>();
        java.util.function.LongSupplier counted;

        @Override
        public boolean contains(Object writer) {
            seen.add("looked for " + Thread.holdsLock(this) + " " + counted.getAsLong());
            return super.contains(writer);
        }

        @Override
        public boolean add(Object writer) {
            seen.add("queued " + Thread.holdsLock(this) + " " + counted.getAsLong());
            return super.add(writer);
        }
    }

    private static <T> void check(Class<T> type, java.util.function.Consumer<T> queueOne) throws Exception {
        T io = Allocated.of(type); // without the thread that empties the queue
        var queue = new Queue();
        Allocated.set(io, type, "threadedIOQueue", queue);
        var count = type.getDeclaredField("writeQueuedCounter");
        count.setAccessible(true);
        queue.counted = () -> {
            try {
                return count.getLong(io);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        };
        queueOne.accept(io);
        assertEquals(List.of("looked for true 0", "queued true 1"), queue.seen);
        queueOne.accept(io);
        assertEquals(1, queue.size(), "one writer is queued once");
        assertEquals(1, count.getLong(io));
    }

    @Test
    void of1710() throws Exception {
        legacyconnector.v1_7_10.net.minecraft.world.storage.IThreadedFileIO writer = () -> false;
        check(legacyconnector.v1_7_10.net.minecraft.world.storage.ThreadedFileIOBase.class, io -> io.queueIO(writer));
    }

    @Test
    void of1122() throws Exception {
        legacyconnector.v1_12_2.net.minecraft.world.storage.IThreadedFileIO writer = () -> false;
        check(legacyconnector.v1_12_2.net.minecraft.world.storage.ThreadedFileIOBase.class, io -> io.queueIO(writer));
    }
}
