package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** A placed block's code runs one call at a time unless it is known to share nothing. */
class PlacedCodeTest {
    static class Plain {}

    static class Counts extends Plain {}

    static class BelowCounts extends Counts {}

    static class Unknown {}

    /** How many of two generators' calls were inside at once. */
    private static int together(Object block) throws InterruptedException {
        AtomicInteger inside = new AtomicInteger(), most = new AtomicInteger();
        CountDownLatch both = new CountDownLatch(2), done = new CountDownLatch(2);
        for (int i = 0; i < 2; i++) {
            new Thread(() -> {
                GenerationCall.run(GenerationCall.Kind.DECORATION, () -> PlacedCode.run(block, () -> {
                    most.accumulateAndGet(inside.incrementAndGet(), Math::max);
                    both.countDown();
                    try {
                        both.await(300, TimeUnit.MILLISECONDS);
                    } catch (InterruptedException e) {
                        throw new AssertionError(e);
                    }
                    inside.decrementAndGet();
                }));
                done.countDown();
            }).start();
        }
        assertTrue(done.await(20, TimeUnit.SECONDS));
        return most.get();
    }

    @Test
    void onlyHarmlessCodeRunsBesideItself() throws InterruptedException {
        PlacedCode.judged(Plain.class.getName(), true);
        PlacedCode.judged(Counts.class.getName(), false);
        PlacedCode.judged(BelowCounts.class.getName(), true);
        assertTrue(PlacedCode.ready());
        assertEquals(2, together(new Plain()));
        assertEquals(1, together(new Counts()));
        assertEquals(1, together(new BelowCounts()), "it inherits code that counts");
        assertEquals(1, together(new Unknown()));
        assertFalse(PlacedCode.harmless(Unknown.class));
        PlacedCode.judged(Unknown.class.getName(), true); // the answer came later
        assertTrue(PlacedCode.harmless(Unknown.class));
    }
}
