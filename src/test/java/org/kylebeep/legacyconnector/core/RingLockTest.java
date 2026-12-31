package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Workers at something they share: one at a time without a time limit, and no ring stands still. */
@Timeout(value = 40, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class RingLockTest {
    private final RingLock lock = new RingLock();
    private final CountDownLatch held = new CountDownLatch(1), release = new CountDownLatch(1);

    @AfterEach
    void reset() {
        LegacyModLocks.serverForTests = null;
        RingLock.serverNanos = TimeUnit.SECONDS.toNanos(5);
        release.countDown();
    }

    private static Thread start(Runnable body) {
        Thread t = new Thread(body);
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(15, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void join(Thread thread) throws InterruptedException {
        thread.join(15_000);
        assertFalse(thread.isAlive(), () -> "waits for ever at " + java.util.List.of(thread.getStackTrace()));
    }

    private Thread holder(Runnable inside) {
        Thread t = start(() -> {
            var mine = lock.enter();
            held.countDown();
            inside.run();
            mine.unlock();
        });
        await(held);
        return t;
    }

    @Test
    void aSlowHolderIsWaitedFor() throws Exception {
        holder(() -> sleep(6_000));
        var mine = lock.enter();
        assertSame(lock, mine);
        assertSame(lock, lock.enter());
        mine.unlock();
        mine.unlock();
        assertFalse(lock.isLocked());
    }

    @Test
    void theServerThreadDoesNotWaitForEver() {
        holder(() -> await(release));
        RingLock.serverNanos = TimeUnit.MILLISECONDS.toNanos(300);
        LegacyModLocks.serverForTests = Thread.currentThread();
        assertNull(lock.enter());
    }

    @Test
    void ringsThroughALockAndAMonitorEnd() throws Exception {
        ReentrantLock block = new ReentrantLock();
        block.lock();
        Thread behindLock = holder(() -> {
            block.lock();
            block.unlock();
        });
        assertNull(lock.enter());
        block.unlock();
        join(behindLock);

        Object monitor = new Object();
        var again = new CountDownLatch(1);
        Thread behindMonitor;
        synchronized (monitor) {
            behindMonitor = start(() -> {
                var mine = lock.enter();
                again.countDown();
                synchronized (monitor) {
                    mine.unlock();
                }
            });
            await(again);
            assertNull(lock.enter());
        }
        join(behindMonitor);
    }

    /** The holder wants a mod's turn that the one at the lock has. */
    @Test
    void aRingThroughAModsTurnEnds() throws Exception {
        LegacyModLocks.serverForTests = new Thread(() -> {});
        ReentrantLock mod = LegacyModLocks.of(String.class);
        var got = new AtomicReference<Object>("nothing");
        var inTurn = new CountDownLatch(1);
        Thread other = start(() -> LegacyModLocks.generation(mod, () -> {
            inTurn.countDown();
            await(held);
            got.set(lock.enter());
        }));
        await(inTurn);
        join(holder(() -> LegacyModLocks.generation(mod, () -> {})));
        join(other);
        assertNull(got.get());
    }

    /** The holder stands at a monitor of a thread that waits for a chunk: perhaps for the one the thread in line is in the middle of. */
    @Test
    void aRingThroughAMonitorAndAChunkWaitEnds() throws Exception {
        for (boolean server : new boolean[] {true, false}) {
            var ring = new RingLock();
            Object monitor = new Object();
            var chunk = new CompletableFuture<String>();
            var waits = new CountDownLatch(1);
            var inside = new CountDownLatch(1);
            Thread asks = new Thread(() -> {
                synchronized (monitor) {
                    waits.countDown();
                    LegacyModLocks.join(chunk);
                }
            });
            asks.setDaemon(true);
            LegacyModLocks.serverForTests = server ? asks : new Thread(() -> {});
            asks.start();
            await(waits);
            Thread holder = start(() -> {
                var mine = ring.enter();
                inside.countDown();
                synchronized (monitor) {
                    mine.unlock();
                }
            });
            await(inside);
            var got = new AtomicReference<Object>("nothing");
            Thread makes = start(() -> {
                got.set(ring.enter());
                chunk.complete("chunk");
            });
            join(makes);
            assertNull(got.get(), server ? "server" : "worker");
            join(asks);
            join(holder);
        }
    }

    /** The holder waits for a chunk: others go on one at a time, and when it has its chunk it waits for the one in the middle. */
    @Test
    void whatIsLentIsTakenBack() throws Exception {
        for (boolean server : new boolean[] {true, false}) {
            var ring = new RingLock();
            var chunk = new CompletableFuture<String>();
            var waits = new CountDownLatch(1);
            var inside = new AtomicInteger();
            var most = new AtomicInteger();
            Thread holder = new Thread(() -> {
                var mine = ring.enter();
                waits.countDown();
                assertEquals("chunk", LegacyModLocks.join(chunk));
                most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                sleep(100);
                inside.decrementAndGet();
                mine.unlock();
            });
            holder.setDaemon(true);
            LegacyModLocks.serverForTests = server ? holder : new Thread(() -> {});
            holder.start();
            await(waits);
            var turn = new CountDownLatch(1);
            Runnable worker = () -> {
                var mine = ring.enter();
                assertNotNull(mine);
                assertNotSame(ring, mine);
                most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                assertSame(mine, ring.enter());
                mine.unlock();
                turn.countDown();
                sleep(700);
                inside.decrementAndGet();
                mine.unlock();
            };
            Thread first = start(worker);
            await(turn);
            chunk.complete("chunk");
            Thread third = start(() -> {
                var mine = ring.enter();
                assertSame(ring, mine);
                most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                inside.decrementAndGet();
                mine.unlock();
            });
            join(first);
            join(holder);
            join(third);
            assertEquals(1, most.get(), server ? "server" : "worker");
        }
    }
}
