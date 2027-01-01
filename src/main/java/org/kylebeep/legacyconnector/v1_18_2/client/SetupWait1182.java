package org.kylebeep.legacyconnector.v1_18_2.client;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * The wait of a legacy stitch for the mods' client setup ({@code Client1182.lateStitch}). A start that failed never runs client setup: without looking
 * at that, every atlas held the loading screen for the whole time limit before the error screen could open.
 */
final class SetupWait1182 {
    private static final long STEP = TimeUnit.MILLISECONDS.toNanos(100);

    private SetupWait1182() {}

    /** Whether there is nothing left to wait for. */
    static boolean over(CountDownLatch setup, long deadline, BooleanSupplier failed) {
        return setup.getCount() == 0 || System.nanoTime() >= deadline || failed.getAsBoolean();
    }

    /** Waits until {@link #over}. */
    static void await(CountDownLatch setup, long deadline, BooleanSupplier failed) throws InterruptedException {
        while (!over(setup, deadline, failed)) setup.await(Math.min(STEP, Math.max(0, deadline - System.nanoTime())), TimeUnit.NANOSECONDS);
    }
}
