package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import legacyconnector.v1_6_4.cpw.mods.fml.common.ITickHandler;
import legacyconnector.v1_6_4.cpw.mods.fml.common.TickType;
import legacyconnector.v1_7_10.cpw.mods.fml.relauncher.Side;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_6_4.bridge.ModLoaderHooks125;
import org.kylebeep.legacyconnector.v1_6_4.bridge.TickDispatch;

/** The tick callbacks that are no events (1.6.4's tick handlers, ModLoader's hooks) stay out of the chunk their mod is generating, too. */
public class LegacyTickTurnsTest {
    /** Runs {@code during} while a worker is in the middle of a chunk of this test's "mod" ({@code own}: of its dimension's populate, else of a generator). */
    public static void whileGenerating(Object mod, boolean own, Runnable during) throws InterruptedException {
        var started = new CountDownLatch(1);
        var done = new CountDownLatch(1);
        Runnable chunk = () -> {
            started.countDown();
            try {
                done.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        };
        ReentrantLock lock = LegacyModLocks.of(mod);
        var worker = new Thread(() -> {
            if (own) {
                LegacyModLocks.population(mod, null, 0, 0, chunk);
                return;
            }
            lock.lock();
            try {
                chunk.run();
            } finally {
                lock.unlock();
            }
        });
        worker.start();
        assertTrue(started.await(60, TimeUnit.SECONDS));
        try {
            during.run();
        } finally {
            done.countDown();
            worker.join(60_000);
        }
    }

    @AfterEach
    void drop() {
        LegacyTickTurns.drop();
    }

    private static ITickHandler handler(Consumer<String> calls) {
        return new ITickHandler() {
            @Override
            public void tickStart(EnumSet<TickType> type, Object... tickData) {
                calls.accept("start " + type);
            }

            @Override
            public void tickEnd(EnumSet<TickType> type, Object... tickData) {
                calls.accept("end " + type);
            }

            @Override
            public EnumSet<TickType> ticks() {
                return EnumSet.of(TickType.SERVER, TickType.WORLD, TickType.CLIENT);
            }

            @Override
            public String getLabel() {
                return "test";
            }
        };
    }

    @Test
    void tickHandlersOf164() throws InterruptedException {
        List<String> calls = new ArrayList<>();
        var dispatch = new TickDispatch();
        dispatch.add(handler(calls::add), Side.SERVER);
        dispatch.add(handler(calls::add), Side.CLIENT);
        whileGenerating(this, true, () -> {
            dispatch.fire(Side.SERVER, TickType.SERVER, false);
            dispatch.fire(Side.SERVER, TickType.WORLD, false);
            assertEquals(List.of(), calls);
            dispatch.fire(Side.CLIENT, TickType.CLIENT, false); // the client's ticks do not wait
            assertEquals(List.of("start [CLIENT]"), calls);
        });
        dispatch.fire(Side.SERVER, TickType.SERVER, true);
        assertEquals(List.of("start [CLIENT]", "start [SERVER]", "start [WORLD]", "end [SERVER]"), calls);
    }

    @Test
    void modLoaderHooks() throws InterruptedException {
        var hooks = new ModLoaderHooks125.Hooks<LegacyTickTurnsTest>();
        hooks.add(this, true);
        int[] calls = {0};
        whileGenerating(this, false, () -> {
            hooks.runInTurns(m -> ++calls[0] > 0);
            assertEquals(0, calls[0]);
        });
        hooks.runInTurns(m -> ++calls[0] > 0);
        assertEquals(2, calls[0]);
    }

    @Test
    void aCallbackThatCannotBeKeptIsRefused() throws InterruptedException {
        int[] calls = {0};
        whileGenerating(this, true, () -> assertFalse(LegacyTickTurns.runNow(LegacyTickTurnsTest.class, () -> calls[0]++)));
        assertEquals(0, calls[0]);
        assertTrue(LegacyTickTurns.runNow(LegacyTickTurnsTest.class, () -> calls[0]++));
        assertEquals(1, calls[0]);
    }

    /** Work the game can do without for now has the mod's turn for longer than a callback waits for a chunk: the server thread goes on, the work is told to end. */
    @Test
    void aTickNeverWaitsForSpareTimeWork() throws InterruptedException {
        List<Integer> calls = new ArrayList<>();
        var started = new CountDownLatch(1);
        var goOn = new CountDownLatch(1);
        boolean[] over = {true, false};
        ReentrantLock lock = LegacyModLocks.of(this);
        var worker = new Thread(() -> LegacyModLocks.inSpareTime(() -> {
            lock.lock();
            try {
                over[0] = LegacyModLocks.spareTimeOver();
                started.countDown();
                goOn.await(60, TimeUnit.SECONDS);
                over[1] = LegacyModLocks.spareTimeOver();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                lock.unlock();
            }
        }));
        worker.start();
        assertTrue(started.await(60, TimeUnit.SECONDS));
        LegacyTickTurns.run(LegacyTickTurnsTest.class, () -> calls.add(1));
        assertFalse(LegacyTickTurns.runNow(LegacyTickTurnsTest.class, () -> calls.add(-1)));
        Thread.sleep(300);
        long begun = System.nanoTime();
        LegacyTickTurns.run(LegacyTickTurnsTest.class, () -> calls.add(2));
        assertFalse(LegacyTickTurns.runNow(LegacyTickTurnsTest.class, () -> calls.add(-1)));
        assertTrue(System.nanoTime() - begun < 1_000_000_000L, "stood in line");
        assertEquals(List.of(), calls);
        assertFalse(LegacyModLocks.spareTimeOver(), "asked by a thread that does no such work");
        goOn.countDown();
        worker.join(60_000);
        assertFalse(over[0], "nobody asked yet");
        assertTrue(over[1], "not told to end");
        LegacyTickTurns.run(LegacyTickTurnsTest.class, () -> calls.add(3));
        assertEquals(List.of(1, 2, 3), calls);
    }
}
