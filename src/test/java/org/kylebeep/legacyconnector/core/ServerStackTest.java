package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class ServerStackTest {
    private int depth;

    private void down(int left) {
        depth++;
        if (left > 0) down(left - 1);
    }

    /** What overflows a thread of the usual size fits several times over. */
    @Test
    void aCascadeThatOverflowsAUsualThreadFits() throws InterruptedException {
        Thread usual = new Thread(null, () -> {
            try {
                down(Integer.MAX_VALUE);
            } catch (StackOverflowError e) {
                // the depth it got to is what counts
            }
        }, "usual", 1L << 20);
        usual.start();
        usual.join();
        int reached = depth;

        depth = 0;
        AtomicReference<Throwable> failed = new AtomicReference<>();
        Thread server = ServerStack.thread(Thread.currentThread().getThreadGroup(), () -> down(4 * reached), "Server thread");
        server.setUncaughtExceptionHandler((t, e) -> failed.set(e));
        server.start();
        server.join();
        assertNull(failed.get());
        assertEquals(4 * reached + 1, depth);
        assertEquals("Server thread", server.getName());
    }
}
