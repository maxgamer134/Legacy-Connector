package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The line at a mod's generator, and the rings that go through it and a mod's turn. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class GeneratorLockTest {
    private static final Class<?> MOD = String.class, OTHER = java.sql.Connection.class;
    private final GeneratorLock order = new GeneratorLock();
    private final AtomicInteger ran = new AtomicInteger();
    private final AtomicBoolean got = new AtomicBoolean();

    @BeforeEach
    void noServer() {
        LegacyModLocks.serverForTests = new Thread(() -> {});
    }

    @AfterEach
    void reset() {
        LegacyModLocks.serverForTests = null;
        LegacyModLocks.looksAt = null;
        assertTrue(GeneratorLock.WAITS.isEmpty());
    }

    private static Thread start(Runnable body) {
        Thread t = new Thread(body);
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void join(Thread... threads) throws InterruptedException {
        for (Thread t : threads) t.join(15_000);
        for (Thread t : threads) assertFalse(t.isAlive(), () -> t + " waits for ever at " + List.of(t.getStackTrace()));
    }

    private void farRead() {
        if (!order.lockWriteUnlessStuck(Long.MAX_VALUE)) return;
        got.set(true);
        order.unlockWrite();
    }

    private void withGenerator(Runnable body) {
        order.lockWrite();
        try {
            body.run();
        } finally {
            order.unlockWrite();
        }
    }

    @Test
    void theOneThatWantsTheTurnGivesWay() throws Exception {
        ReentrantLock mod = LegacyModLocks.of(MOD);
        var both = new CyclicBarrier(2);
        Thread far = start(() -> LegacyModLocks.generation(mod, () -> {
            meet(both);
            farRead();
        }));
        Thread terrain = start(() -> withGenerator(() -> {
            meet(both);
            LegacyModLocks.generation(mod, ran::incrementAndGet);
        }));
        join(far, terrain);
        assertTrue(got.get(), "the far read needs what the generator makes");
        assertEquals(1, ran.get());
    }

    /** Three in the ring, two of them want a turn: one gives way, whichever has the lower id. */
    @Test
    void aRingOfThreeOpens() throws Exception {
        ReentrantLock mod = LegacyModLocks.of(MOD), other = LegacyModLocks.of(OTHER);
        for (boolean terrainFirst : new boolean[] {true, false}) {
            got.set(false);
            var all = new CyclicBarrier(3);
            Runnable terrain = () -> withGenerator(() -> {
                meet(all);
                LegacyModLocks.generation(other, ran::incrementAndGet);
            });
            Runnable middle = () -> LegacyModLocks.generation(other, () -> {
                meet(all);
                LegacyModLocks.generation(mod, ran::incrementAndGet);
            });
            Thread a = start(terrainFirst ? terrain : middle), b = start(terrainFirst ? middle : terrain);
            Thread far = start(() -> LegacyModLocks.generation(mod, () -> {
                meet(all);
                farRead();
            }));
            join(a, b, far);
            assertTrue(got.get());
        }
        assertEquals(4, ran.get());
    }

    /** The server thread lends the mod's turn to a worker, which reads far while the one with the generator wants the turn. */
    @Test
    void aLentTurnIsSeenToo() throws Exception {
        ReentrantLock mod = LegacyModLocks.of(MOD);
        var both = new CyclicBarrier(2);
        var chunk = new CountDownLatch(1);
        var lends = new CountDownLatch(1);
        Thread server = new Thread(() -> LegacyModLocks.serverSide(mod, () -> LegacyModLocks.lending(() -> chunk.getCount() == 0, done -> {
            lends.countDown();
            while (!done.getAsBoolean()) sleep(1);
        })));
        server.setDaemon(true);
        LegacyModLocks.serverForTests = server;
        server.start();
        assertTrue(lends.await(5, TimeUnit.SECONDS));
        Thread far = start(() -> LegacyModLocks.generation(mod, () -> {
            meet(both);
            farRead();
        }));
        Thread terrain = start(() -> withGenerator(() -> {
            meet(both);
            LegacyModLocks.generation(mod, ran::incrementAndGet);
        }));
        join(far, terrain);
        chunk.countDown();
        join(server);
        assertTrue(got.get());
        assertEquals(1, ran.get());
    }

    /** The server thread lays out structures with the generator in its hands, and a mod's handler runs. */
    @Test
    void theServerThreadGivesWayToo() throws Exception {
        ReentrantLock mod = LegacyModLocks.of(MOD);
        var both = new CyclicBarrier(2);
        Thread server = new Thread(() -> withGenerator(() -> {
            meet(both);
            LegacyModLocks.serverSide(mod, ran::incrementAndGet);
            var turn = LegacyModLocks.forHandler(mod);
            ran.incrementAndGet();
            if (turn != null) turn.unlock();
        }));
        server.setDaemon(true);
        LegacyModLocks.serverForTests = server;
        Thread far = start(() -> LegacyModLocks.generation(mod, () -> {
            meet(both);
            farRead();
        }));
        server.start();
        join(far, server);
        assertTrue(got.get());
        assertEquals(2, ran.get());
    }

    /** Runs {@code body} once, when the look comes to {@code whom}: between what it knew of that thread and the thread's state. */
    private static void whenLookedAt(Thread whom, Runnable body) {
        var once = new AtomicBoolean();
        LegacyModLocks.looksAt = id -> {
            if (id == whom.threadId() && once.compareAndSet(false, true)) body.run();
        };
    }

    /** Until {@code thread} stands at something this thread has, or is through already. */
    private void standsAtMine(Thread thread) {
        var threads = java.lang.management.ManagementFactory.getThreadMXBean();
        while (ran.get() == 0) {
            var info = threads.getThreadInfo(thread.threadId());
            if (info != null && info.getLockOwnerId() == Thread.currentThread().threadId()) return;
            Thread.yield();
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The one with the generator lines up for the mod's turn in the middle of the far read's look: it gives way by itself, so the read waits. */
    @Test
    void oneThatLinesUpDuringTheLookIsNoRing() throws Exception {
        ReentrantLock mod = LegacyModLocks.of(MOD);
        var both = new CyclicBarrier(2);
        var looked = new CountDownLatch(1);
        Thread terrain = new Thread(() -> withGenerator(() -> {
            meet(both);
            await(looked);
            LegacyModLocks.generation(mod, ran::incrementAndGet);
        }));
        terrain.setDaemon(true);
        whenLookedAt(terrain, () -> {
            looked.countDown();
            standsAtMine(terrain);
        });
        Thread far = start(() -> LegacyModLocks.generation(mod, () -> {
            meet(both);
            farRead();
        }));
        terrain.start();
        join(far, terrain);
        assertTrue(got.get(), "the far read needs what the generator makes");
        assertEquals(1, ran.get());
    }

    /** The generator is given back in the middle of the look, and then its holder stops at a monitor of the far read: nothing is in the way any more. */
    @Test
    void oneThatGaveTheGeneratorBackDuringTheLookIsNoRing() throws Exception {
        Object block = new Object();
        var both = new CyclicBarrier(2);
        var looked = new CountDownLatch(1);
        Thread terrain = new Thread(() -> {
            withGenerator(() -> {
                meet(both);
                await(looked);
            });
            synchronized (block) {
                ran.incrementAndGet();
            }
        });
        terrain.setDaemon(true);
        whenLookedAt(terrain, () -> {
            looked.countDown();
            standsAtMine(terrain);
        });
        Thread far = start(() -> {
            synchronized (block) {
                meet(both);
                farRead();
            }
        });
        terrain.start();
        join(far, terrain);
        assertTrue(got.get(), "the generator is free");
        assertEquals(1, ran.get());
    }

    /** Nobody else can open a ring through a monitor: the far read does without. */
    @Test
    void aRingThroughAMonitorEndsTheRead() throws Exception {
        got.set(true);
        Object block = new Object();
        var both = new CyclicBarrier(2);
        Thread far = start(() -> {
            synchronized (block) {
                meet(both);
                got.set(order.lockWriteUnlessStuck(Long.MAX_VALUE));
            }
        });
        Thread terrain = start(() -> withGenerator(() -> {
            meet(both);
            synchronized (block) {
                ran.incrementAndGet();
            }
        }));
        join(far, terrain);
        assertFalse(got.get());
        assertEquals(1, ran.get());
    }

    /** The one with the generator stands at a monitor of the server thread, which waits for the chunk the far read is in the middle of. */
    @Test
    void aRingThroughAMonitorAndAChunkWaitEndsTheRead() throws Exception {
        got.set(true);
        Object block = new Object();
        var chunk = new CountDownLatch(1);
        var lends = new CountDownLatch(1);
        Thread server = new Thread(() -> {
            synchronized (block) {
                LegacyModLocks.lending(() -> chunk.getCount() == 0, done -> {
                    lends.countDown();
                    while (!done.getAsBoolean()) sleep(1);
                });
            }
        });
        server.setDaemon(true);
        LegacyModLocks.serverForTests = server;
        server.start();
        assertTrue(lends.await(5, TimeUnit.SECONDS));
        var both = new CyclicBarrier(2);
        Thread terrain = start(() -> withGenerator(() -> {
            meet(both);
            synchronized (block) {
                ran.incrementAndGet();
            }
        }));
        Thread far = start(() -> {
            meet(both);
            got.set(order.lockWriteUnlessStuck(Long.MAX_VALUE));
            chunk.countDown(); // its chunk is made
        });
        join(far, terrain, server);
        assertFalse(got.get());
        assertEquals(1, ran.get());
    }

    @Test
    void firstComeFirstServedAndLanesBesideEachOther() throws Exception {
        List<String> seen = Collections.synchronizedList(new ArrayList<>());
        var lanes = new CyclicBarrier(2);
        order.lockWrite();
        order.lockWrite(); // again by the same thread
        order.lockRead();
        List<Thread> threads = new ArrayList<>();
        for (String name : List.of("w1", "r", "r", "w2")) {
            threads.add(start(() -> {
                if (name.equals("r")) {
                    order.lockRead();
                    order.lockRead();
                    meet(lanes); // both at once
                    assertTrue(order.reading());
                    order.unlockRead();
                } else {
                    order.lockWrite();
                }
                seen.add(name);
                if (name.equals("r")) order.unlockRead();
                else order.unlockWrite();
            }));
            Thread.sleep(100); // stands in line before the next comes
        }
        assertTrue(seen.isEmpty());
        order.unlockRead();
        order.unlockWrite();
        Thread.sleep(200);
        assertTrue(seen.isEmpty(), "still taken once");
        order.unlockWrite();
        join(threads.toArray(Thread[]::new));
        assertEquals(List.of("w1", "r", "r", "w2"), seen);
        assertTrue(order.tryWrite());
        order.unlockWrite();
        assertFalse(GeneratorLock.heldHere());
    }

    @Test
    void neverTwoAtOnce() throws Exception {
        var inside = new AtomicInteger();
        var bad = new AtomicInteger();
        List<Thread> threads = new ArrayList<>();
        for (int t = 0; t < 8; t++) {
            boolean write = t % 2 == 0;
            threads.add(start(() -> {
                for (int i = 0; i < 2_000; i++) {
                    if (write) order.lockWrite();
                    else order.lockRead();
                    if (inside.addAndGet(write ? 1000 : 1) > 1000 || write && inside.get() != 1000) bad.incrementAndGet();
                    inside.addAndGet(write ? -1000 : -1);
                    if (write) order.unlockWrite();
                    else order.unlockRead();
                }
            }));
        }
        join(threads.toArray(Thread[]::new));
        assertEquals(0, bad.get());
    }
}
