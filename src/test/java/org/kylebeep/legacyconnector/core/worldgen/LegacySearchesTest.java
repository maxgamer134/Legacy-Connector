package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** A generator's structure search runs out of chunks, and is not run again from about the same place. */
class LegacySearchesTest {
    /** A search that loads chunks until it gets no more; answers how many it got. */
    private static int greedy() {
        int got = 0;
        while (got < 10_000 && LegacySearches.take()) got++;
        return got;
    }

    @Test
    void aSearchEndsWithItsChunksAndItsAnswerIsKeptNearby() {
        Object generator = new Object();
        AtomicInteger runs = new AtomicInteger();
        java.util.function.Supplier<Integer> search = () -> runs.incrementAndGet() * 1000 + greedy();
        assertEquals(1000 + LegacySearches.MAX_CHUNKS, LegacySearches.run(generator, "Stronghold", 0, 0, true, search));
        assertEquals(1000 + LegacySearches.MAX_CHUNKS, LegacySearches.run(generator, "Stronghold", 200, -200, true, search), "the answer is kept");
        assertEquals(2000 + LegacySearches.MAX_CHUNKS, LegacySearches.run(generator, "Village", 0, 0, true, search), "another name is another search");
        assertEquals(3000 + LegacySearches.MAX_CHUNKS, LegacySearches.run(generator, "Stronghold", 5000, 0, true, search), "far away it is asked again");
        assertEquals(4000 + LegacySearches.MAX_CHUNKS, LegacySearches.run(generator, "Stronghold", 5000, 0, false, search), "a map asks every time");
    }

    /** Makes the search now running look as if it had begun this long ago: a slow or busy machine. */
    private static void secondsPass(int seconds) {
        try {
            java.lang.reflect.Field running = LegacySearches.class.getDeclaredField("RUNNING");
            running.setAccessible(true);
            Object budget = ((ThreadLocal<?>) running.get(null)).get();
            java.lang.reflect.Field start = budget.getClass().getDeclaredField("start");
            start.setAccessible(true);
            start.setLong(budget, start.getLong(budget) - seconds * 1_000_000_000L);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void timeDoesNotEndASearch() {
        assertEquals(LegacySearches.MAX_CHUNKS, LegacySearches.<Integer>run(new Object(), "Stronghold", 0, 0, true, () -> {
            secondsPass(60);
            return greedy();
        }));
    }

    @Test
    void aSlowSearchThatGotAllItAskedForIsAskedAgain() {
        Object generator = new Object();
        AtomicInteger runs = new AtomicInteger();
        java.util.function.Supplier<Integer> slow = () -> {
            secondsPass(60);
            LegacySearches.take();
            return runs.incrementAndGet();
        };
        assertEquals(1, LegacySearches.run(generator, "Stronghold", 0, 0, true, slow));
        assertEquals(2, LegacySearches.run(generator, "Stronghold", 200, -200, true, slow), "no answer is kept for having taken long");
    }

    @Test
    void aCheapSearchIsAskedEveryTimeAndNothingIsBoundedOutside() {
        Object generator = new Object();
        AtomicInteger runs = new AtomicInteger();
        for (int i = 1; i <= 3; i++) assertEquals(i, LegacySearches.run(generator, "Stronghold", 0, 0, true, runs::incrementAndGet));
        for (int i = 0; i < 500; i++) assertTrue(LegacySearches.take());
    }

    @Test
    void aSearchInsideASearchSharesItsChunks() {
        assertEquals(LegacySearches.MAX_CHUNKS - 1, LegacySearches.<Integer>run(new Object(), "Stronghold", 0, 0, true, () -> {
            LegacySearches.take();
            return LegacySearches.run(new Object(), "Stronghold", 0, 0, true, LegacySearchesTest::greedy);
        }));
    }
}
