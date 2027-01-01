package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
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

    /** Run in a Java of its own with {@code -Xss}: how deep a thread without a size of its own gets, and how deep the server thread. */
    public static final class Depths {
        private static int depth(java.util.function.Function<Runnable, Thread> make) throws InterruptedException {
            var test = new ServerStackTest();
            Thread t = make.apply(() -> {
                try {
                    test.down(Integer.MAX_VALUE);
                } catch (StackOverflowError e) {
                    // the depth it got to is what counts
                }
            });
            t.start();
            t.join();
            return test.depth;
        }

        public static void main(String[] args) throws InterruptedException {
            int usual = depth(Thread::new), server = depth(r -> ServerStack.thread(Thread.currentThread().getThreadGroup(), r, "Server thread"));
            System.out.println("DEPTHS " + ServerStack.asked() + " " + usual + " " + server);
        }
    }

    /** A player's own larger stack is not made smaller. Interpreted only ({@code -Xint}), so that each step takes the same room. */
    @Test
    void aLargerStackThePlayerAskedForStays() throws Exception {
        var path = new java.util.ArrayList<String>(); // only what it needs: the whole class path is too long for a command line on Windows
        for (Class<?> c : java.util.List.of(ServerStack.class, ServerStackTest.class, Test.class, org.junit.jupiter.api.Assertions.class)) {
            path.add(Path.of(c.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
        }
        Process second = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xint", "-Xss64m", "-cp", String.join(java.io.File.pathSeparator, path),
                Depths.class.getName()).redirectErrorStream(true).start();
        String out = new String(second.getInputStream().readAllBytes());
        assertEquals(0, second.waitFor(), out);
        String line = out.lines().filter(l -> l.startsWith("DEPTHS ")).findFirst().orElseThrow(() -> new AssertionError(out));
        String[] n = line.split(" ");
        assertEquals(64L << 20, Long.parseLong(n[1]));
        int usual = Integer.parseInt(n[2]), server = Integer.parseInt(n[3]);
        assertTrue(server > usual * 0.9, line);
    }
}
