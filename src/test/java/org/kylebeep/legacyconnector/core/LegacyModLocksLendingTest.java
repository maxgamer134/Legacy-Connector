package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * A mod's tick handler that asks for a chunk nobody made yet waits for workers that need the same mod's turn for its generation handlers. The old game
 * made the chunk in the middle of the call; here every handler waited five seconds for the lock, and a new world stood still.
 */
class LegacyModLocksLendingTest {
    private static final int WORKERS = 4, EVENTS = 25;
    /** Seconds for what has to come to an end at all: a full computer takes long over a hundred turns. */
    private static final int LIMIT = 60;

    private final AtomicInteger running = new AtomicInteger(), most = new AtomicInteger(), runs = new AtomicInteger();

    private void handler() {
        most.accumulateAndGet(running.incrementAndGet(), Math::max);
        runs.incrementAndGet();
        Thread.yield();
        running.decrementAndGet();
    }

    private List<Thread> workers(Runnable event) {
        var workers = new ArrayList<Thread>();
        for (int i = 0; i < WORKERS; i++) {
            var worker = new Thread(() -> {
                for (int n = 0; n < EVENTS; n++) event.run();
            });
            worker.setDaemon(true);
            worker.start();
            workers.add(worker);
        }
        return workers;
    }

    private static boolean finished(List<Thread> workers, long seconds) {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        try {
            for (var worker : workers) worker.join(Math.max(1, TimeUnit.NANOSECONDS.toMillis(end - System.nanoTime())));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return workers.stream().noneMatch(Thread::isAlive);
    }

    /** What the game's wait does: asks again and again until the condition holds. */
    private static boolean waitFor(java.util.function.BooleanSupplier until, long seconds) {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        while (!until.getAsBoolean()) {
            if (System.nanoTime() - end >= 0) return false;
            Thread.yield();
        }
        return true;
    }

    /** One worker at a time in {@code handler}, which takes a few milliseconds. */
    private void slowHandler() {
        most.accumulateAndGet(running.incrementAndGet(), Math::max);
        runs.incrementAndGet();
        pause(5);
        running.decrementAndGet();
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void turn(Runnable body) {
        var turn = LegacyModLocks.forHandler(LegacyModLocks.of(getClass()));
        try {
            body.run();
        } finally {
            if (turn != null) turn.unlock();
        }
    }

    /** The chunk is there while workers are in the mod's code and stand in line for it: the tick goes on alone. */
    private void checkTickGoesOnAlone(Runnable event) {
        var beside = new boolean[1];
        var workers = new ArrayList<Thread>();
        LegacyTickTurns.run(getClass(), () -> {
            workers.addAll(workers(event));
            LegacyModLocks.lending(() -> runs.get() >= 3, until -> assertTrue(waitFor(until, LIMIT), "the tick does not get its turn back"));
            int before = runs.get();
            for (int i = 0; i < 30; i++) {
                if (running.get() != 0) beside[0] = true;
                pause(1);
            }
            if (runs.get() != before) beside[0] = true;
        });
        assertFalse(beside[0], "a worker ran the mod's code beside its tick");
        assertTrue(finished(workers, LIMIT));
        assertEquals(WORKERS * EVENTS, runs.get());
        assertEquals(1, most.get());
    }

    @Test
    void theTickGoesOnWhenTheLastLentHandlerIsThrough() {
        checkTickGoesOnAlone(() -> turn(this::slowHandler));
    }

    @Test
    void theTickGoesOnWhenTheLastLentGeneratorIsThrough() {
        checkTickGoesOnAlone(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), this::slowHandler));
    }

    @Test
    void aWorkerInTheMiddleOfItsTurnGetsAnotherOneInside() {
        checkTickGoesOnAlone(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), () -> {
            pause(2);
            turn(this::slowHandler);
        }));
    }

    @Test
    void aHandlerOfTheWaitingThreadRunsAlone() {
        var finished = new boolean[1];
        LegacyTickTurns.run(getClass(), () -> {
            List<Thread> workers = workers(() -> turn(this::slowHandler));
            LegacyModLocks.lending(() -> workers.stream().noneMatch(Thread::isAlive), until -> {
                // the game's wait works off chunk tasks, which post events of their own
                for (int i = 0; i < 20 && !until.getAsBoolean(); i++) {
                    turn(this::slowHandler);
                    pause(3);
                }
                finished[0] = waitFor(until, LIMIT);
            });
        });
        assertTrue(finished[0]);
        assertEquals(1, most.get(), "a chunk event of the waiting thread ran beside a worker's");
    }

    @Test
    void aHandlerOfTheWaitingThreadMayWaitForAChunkItself() {
        var inner = new boolean[1];
        LegacyTickTurns.run(getClass(), () -> LegacyModLocks.lending(() -> inner[0], until -> {
            turn(() -> {
                List<Thread> workers = workers(() -> turn(this::handler));
                LegacyModLocks.lending(() -> workers.stream().noneMatch(Thread::isAlive), nested -> inner[0] = waitFor(nested, LIMIT));
            });
            assertTrue(waitFor(until, LIMIT));
        }));
        assertTrue(inner[0], "the workers got no turn from the inner wait");
        assertEquals(1, most.get());
    }

    @AfterEach
    void noServer() {
        LegacyModLocks.serverForTests = null;
        LegacyModLocks.lentNanos = TimeUnit.SECONDS.toNanos(5);
    }

    /** The others in line must not take the server thread, which waits for one long turn before its own handler, for one that stands still. */
    @Test
    void nobodyRunsBesideALongLentTurn() {
        LegacyModLocks.serverForTests = Thread.currentThread();
        var workers = new ArrayList<Thread>();
        LegacyTickTurns.run(getClass(), () -> {
            for (int i = 0; i < WORKERS; i++) {
                var worker = new Thread(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), () -> {
                    most.accumulateAndGet(running.incrementAndGet(), Math::max);
                    long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(600);
                    while (System.nanoTime() - end < 0) Thread.onSpinWait();
                    running.decrementAndGet();
                    runs.incrementAndGet();
                }));
                worker.setDaemon(true);
                worker.start();
                workers.add(worker);
            }
            LegacyModLocks.lending(() -> runs.get() > WORKERS, until -> { // the handler counts as a run too
                while (running.get() == 0) Thread.yield();
                turn(this::slowHandler);
                assertTrue(waitFor(until, LIMIT));
            });
        });
        assertTrue(finished(workers, LIMIT));
        assertEquals(1, most.get(), "generators ran at once while the server thread waited for one of them");
    }

    /** The tick gave up on one worker that stood still; when that one is gone it waits for the next as always. */
    @Test
    void theNextWorkerIsWaitedForAgain() {
        LegacyModLocks.lentNanos = TimeUnit.SECONDS.toNanos(1);
        var goOn = new java.util.concurrent.CountDownLatch(1);
        var inTurn = new java.util.concurrent.CountDownLatch(1);
        var stuck = new Thread(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), () -> {
            inTurn.countDown();
            try {
                goOn.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        var next = new Thread(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), () -> {
            running.incrementAndGet();
            runs.incrementAndGet();
            pause(300);
            running.decrementAndGet();
        }));
        stuck.setDaemon(true);
        next.setDaemon(true);
        int[] beside = {-1};
        LegacyTickTurns.run(getClass(), () -> {
            stuck.start();
            LegacyModLocks.lending(() -> inTurn.getCount() == 0, until -> assertTrue(waitFor(until, LIMIT)));
            goOn.countDown();
            assertTrue(finished(List.of(stuck), LIMIT));
            next.start();
            LegacyModLocks.lending(() -> runs.get() > 0, until -> assertTrue(waitFor(until, LIMIT)));
            beside[0] = running.get();
        });
        assertTrue(finished(List.of(next), LIMIT));
        assertEquals(0, beside[0], "the tick went on beside a worker it never waited for");
    }

    /** A worker in a lent turn that waits for the tick itself costs the tick its full patience once, not at every chunk. */
    @Test
    void aBlockedWorkerIsWaitedForOncePerTick() {
        LegacyModLocks.lentNanos = TimeUnit.SECONDS.toNanos(1);
        var tickOver = new java.util.concurrent.CountDownLatch(1);
        var inTurn = new java.util.concurrent.CountDownLatch(1);
        var worker = new Thread(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), () -> {
            inTurn.countDown();
            try {
                tickOver.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        worker.setDaemon(true);
        long[] took = new long[1];
        LegacyTickTurns.run(getClass(), () -> {
            worker.start();
            long start = System.nanoTime();
            for (int chunk = 0; chunk < 4; chunk++) LegacyModLocks.lending(() -> inTurn.getCount() == 0, until -> assertTrue(waitFor(until, LIMIT)));
            took[0] = System.nanoTime() - start;
        });
        tickOver.countDown();
        assertTrue(finished(List.of(worker), LIMIT));
        assertTrue(took[0] >= TimeUnit.MILLISECONDS.toNanos(900), "the first wait gave the worker its time");
        assertTrue(took[0] < TimeUnit.MILLISECONDS.toNanos(3900), "every chunk of the tick waited again: " + took[0] / 1_000_000 + " ms");
    }

    private void checkTickThatWaitsFor(Runnable event) {
        var done = new boolean[1];
        LegacyTickTurns.run(getClass(), () -> {
            List<Thread> workers = workers(event);
            LegacyModLocks.lending(() -> workers.stream().noneMatch(Thread::isAlive), until -> done[0] = waitFor(until, LIMIT));
        });
        assertTrue(done[0], "the workers did not get the mod's turn while its tick waited for them");
        assertEquals(WORKERS * EVENTS, runs.get());
        assertEquals(1, most.get(), "one at a time, as on the old game's one thread");
    }

    @Test
    void generationHandlersRunWhileTheTickWaitsForTheChunk() {
        checkTickThatWaitsFor(() -> {
            var turn = LegacyModLocks.forHandler(LegacyModLocks.of(getClass()));
            try {
                handler();
            } finally {
                if (turn != null) turn.unlock();
            }
        });
    }

    @Test
    void generatorsRunWhileTheTickWaitsForTheChunk() {
        checkTickThatWaitsFor(() -> LegacyModLocks.generation(LegacyModLocks.of(getClass()), this::handler));
    }

    @Test
    void aTickThatDoesNotWaitForAChunkKeepsItsTurn() {
        var early = new boolean[1];
        var workers = new ArrayList<Thread>();
        LegacyTickTurns.run(getClass(), () -> {
            workers.addAll(workers(() -> {
                var turn = LegacyModLocks.forHandler(LegacyModLocks.of(getClass()));
                try {
                    handler();
                } finally {
                    if (turn != null) turn.unlock();
                }
            }));
            finished(workers, 1);
            early[0] = runs.get() > 0;
        });
        assertFalse(early[0], "a handler ran in the middle of the mod's tick");
        assertTrue(finished(workers, LIMIT));
        assertEquals(WORKERS * EVENTS, runs.get());
    }
}
