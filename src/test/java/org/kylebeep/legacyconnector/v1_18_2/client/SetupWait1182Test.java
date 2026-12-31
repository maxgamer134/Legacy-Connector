package org.kylebeep.legacyconnector.v1_18_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/** A start that failed never runs client setup: the atlases' wait for it must end at once. */
class SetupWait1182Test {
    private static long in(long seconds) {
        return System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
    }

    @Test
    void theWaitEndsWhenTheStartFails() {
        CountDownLatch setup = new CountDownLatch(1);
        AtomicBoolean failed = new AtomicBoolean();
        new Thread(() -> {
            try {
                Thread.sleep(150);
            } catch (InterruptedException ignored) {
                // the test ends
            }
            failed.set(true);
        }).start();
        assertTimeoutPreemptively(Duration.ofSeconds(10), () -> SetupWait1182.await(setup, in(120), failed::get));
        assertTrue(failed.get());
    }

    @Test
    void aGoodStartStillWaitsForClientSetup() {
        CountDownLatch setup = new CountDownLatch(1);
        assertFalse(SetupWait1182.over(setup, in(120), () -> false));
        setup.countDown();
        assertTrue(SetupWait1182.over(setup, in(120), () -> false));
    }
}
