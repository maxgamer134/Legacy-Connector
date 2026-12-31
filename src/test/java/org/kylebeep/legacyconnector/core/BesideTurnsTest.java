package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** Calls that need no turn: beside each other and beside turns, never beside the mod's own tick, packet, command and event code. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class BesideTurnsTest {
    private final ReentrantLock mod = LegacyModLocks.of(java.sql.Driver.class);
    private final AtomicReference<Throwable> failed = new AtomicReference<>();
    private long lent;

    @BeforeEach
    void noServer() {
        lent = LegacyModLocks.lentNanos;
        LegacyModLocks.lentNanos = TimeUnit.HOURS.toNanos(1); // a wait that ends by the clock fails the test
        LegacyModLocks.serverForTests = new Thread(() -> {});
    }

    @AfterEach
    void reset() {
        LegacyModLocks.lentNanos = lent;
        LegacyModLocks.serverForTests = null;
        assertNull(failed.get());
        assertFalse(mod.isLocked());
    }

    private Thread thread(Runnable body) {
        Thread t = new Thread(() -> {
            try {
                body.run();
            } catch (Throwable e) {
                failed.compareAndSet(null, e);
            }
        });
        t.setDaemon(true);
        return t;
    }

    private Thread start(Runnable body) {
        Thread t = thread(body);
        t.start();
        return t;
    }

    private static void meet(CyclicBarrier barrier) {
        try {
            barrier.await(20, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(20, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void join(Thread... threads) throws InterruptedException {
        for (Thread t : threads) t.join(20_000);
        for (Thread t : threads) assertFalse(t.isAlive(), () -> t + " waits for ever at " + java.util.List.of(t.getStackTrace()));
    }

    /** Until the thread stands still at something. */
    private static void stands(Thread t) {
        while (t.getState() != Thread.State.TIMED_WAITING && t.getState() != Thread.State.WAITING) Thread.onSpinWait();
    }

    @Test
    void callsRunBesideEachOtherAndBesideATurn() throws Exception {
        var together = new CyclicBarrier(3);
        join(start(() -> LegacyModLocks.beside(mod, () -> meet(together))), start(() -> LegacyModLocks.beside(mod, () -> meet(together))),
                start(() -> LegacyModLocks.generation(mod, () -> meet(together))));
    }

    /** What a tick handler changes is not changed under a running generator, and none starts before the handler is through. */
    @Test
    void theModsOwnCodeRunsAlone() throws Exception {
        var running = new CountDownLatch(1);
        var on = new CountDownLatch(1);
        var inTick = new CountDownLatch(1);
        var tickOn = new CountDownLatch(1);
        var calls = new AtomicInteger();
        var tick = new AtomicBoolean();
        Runnable call = () -> {
            assertFalse(tick.get());
            calls.incrementAndGet();
            running.countDown();
            await(on);
            assertFalse(tick.get());
            calls.decrementAndGet();
        };
        Thread first = start(() -> LegacyModLocks.beside(mod, call));
        await(running);
        Thread server = thread(() -> LegacyModLocks.serverSide(mod, () -> {
            tick.set(true);
            assertEquals(0, calls.get());
            inTick.countDown();
            while (tickOn.getCount() > 0) Thread.onSpinWait(); // a thread that stands still would be passed over
            tick.set(false);
        }));
        LegacyModLocks.serverForTests = server;
        server.start();
        while (!mod.isLocked()) Thread.onSpinWait();
        stands(server);
        assertFalse(tick.get(), "waits for the running call");
        on.countDown();
        await(inTick);
        Thread second = start(() -> LegacyModLocks.beside(mod, call));
        stands(second);
        assertEquals(0, calls.get());
        tickOn.countDown();
        join(first, server, second);
    }

    /** The server thread waits for a chunk in the middle of the mod's code: the call that makes it goes on, and the code only when the call is through. */
    @Test
    void aCallGoesOnWhileTheServerThreadWaitsForItsChunk() throws Exception {
        var chunk = new CountDownLatch(1);
        var waits = new CountDownLatch(1);
        var over = new AtomicBoolean();
        Thread server = thread(() -> LegacyModLocks.serverSide(mod, () -> {
            LegacyModLocks.lending(() -> chunk.getCount() == 0, done -> {
                waits.countDown();
                while (!done.getAsBoolean()) Thread.onSpinWait();
            });
            assertTrue(over.get(), "a call beside the mod's own code");
        }));
        LegacyModLocks.serverForTests = server;
        server.start();
        await(waits);
        Thread call = start(() -> LegacyModLocks.beside(mod, () -> {
            chunk.countDown();
            for (int i = 0; i < 100; i++) Thread.yield();
            over.set(true);
        }));
        join(call, server);
    }

    /** An event of the call's own blocks reaches a handler of the same mod, while the server thread wants to run its tick: neither waits for the other for ever. */
    @Test
    void aHandlerInsideACallTakesItsTurn() throws Exception {
        var inside = new CountDownLatch(1);
        var handled = new AtomicInteger();
        Thread server = thread(() -> LegacyModLocks.serverSide(mod, handled::incrementAndGet));
        LegacyModLocks.serverForTests = server;
        Thread call = start(() -> LegacyModLocks.beside(mod, () -> {
            inside.countDown();
            while (!mod.isLocked()) Thread.onSpinWait(); // the server thread has the turn and waits for this call
            var turn = LegacyModLocks.forHandler(mod);
            handled.incrementAndGet();
            if (turn != null) turn.unlock();
        }));
        await(inside);
        server.start();
        join(call, server);
        assertEquals(2, handled.get());
    }

    /** A handler of the mod runs under the lock of placed blocks, and a call of the mod wants to place such a block: the handler goes on, the call waits. */
    @Test
    void aHandlerDoesNotWaitForACallThatStandsAtTheLockItHas() throws Exception {
        var placed = new RingLock();
        var has = new CountDownLatch(1);
        var inside = new CountDownLatch(1);
        var handled = new AtomicBoolean();
        Thread call = thread(() -> LegacyModLocks.beside(mod, () -> {
            inside.countDown();
            await(has);
            ReentrantLock turn = placed.enter();
            assertTrue(handled.get(), "the block's code ran beside the handler");
            turn.unlock();
        }));
        Thread handler = thread(() -> {
            await(inside);
            ReentrantLock block = placed.enter();
            has.countDown();
            var turn = LegacyModLocks.forHandler(mod);
            handled.set(true);
            turn.unlock();
            block.unlock();
        });
        call.start();
        handler.start();
        join(handler, call);
    }

    @Test
    void aCallWithinACallAndOneThatThrowsLeaveNothingBehind() throws Exception {
        LegacyModLocks.beside(mod, () -> LegacyModLocks.beside(mod, () -> LegacyModLocks.generation(mod, () -> LegacyModLocks.beside(mod, () -> { }))));
        try {
            LegacyModLocks.beside(mod, () -> {
                throw new IllegalStateException();
            });
        } catch (IllegalStateException e) {
            // the generator's own
        }
        var ran = new AtomicBoolean();
        join(start(() -> LegacyModLocks.serverSide(mod, () -> ran.set(true))));
        assertTrue(ran.get());
    }
}
