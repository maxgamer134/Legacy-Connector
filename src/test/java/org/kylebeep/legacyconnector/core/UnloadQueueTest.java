package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The chunks an old mod wants unloaded: a hundred at a time, until none is left. */
class UnloadQueueTest {
    private final UnloadQueue queue = new UnloadQueue();

    @Test
    void aHundredAtATimeUntilNoneIsLeft() {
        for (long key = 0; key < 250; key++) queue.asked().add(key);
        List<Long> worked = new ArrayList<>();
        int calls = 0;
        while (!queue.asked().isEmpty() && calls < 10) {
            queue.work(List.of(), worked::add);
            calls++;
            assertEquals(Math.min(250, calls * 100), worked.size());
        }
        assertEquals(3, calls);
        assertEquals(250, worked.stream().distinct().count());
    }

    @Test
    void whatATicketHoldsIsTakenOutAndStays() {
        queue.asked().addAll(List.of(1L, 2L, 3L));
        List<Long> worked = new ArrayList<>();
        queue.work(List.of(2L, 9L), worked::add);
        assertEquals(List.of(1L, 3L), worked.stream().sorted().toList());
        assertTrue(queue.asked().isEmpty());
    }

    @Test
    void aChunkAskedForAgainMeanwhileWaitsForTheNextCallAtMost() {
        queue.asked().add(1L);
        int[] times = {0};
        queue.work(List.of(), key -> {
            if (times[0]++ < 1000) queue.asked().add(key);
        });
        assertEquals(100, times[0], "the call ends");
    }

    @Test
    void goneForTheRestOfTheTickOnly() {
        queue.goes(1L, 7);
        queue.goes(2L, 7);
        assertTrue(queue.isGone(1L, 7));
        assertTrue(queue.anyGone(7));
        assertFalse(queue.isGone(1L, 8));
        assertFalse(queue.anyGone(8));
        queue.goes(3L, 8);
        assertFalse(queue.isGone(1L, 8), "what went before is not remembered");
    }

    @Test
    void aLoadTakesTheWishBack() {
        queue.asked().add(1L);
        assertFalse(queue.comes(1L));
        assertTrue(queue.asked().isEmpty());
        queue.goes(2L, 7);
        assertTrue(queue.comes(2L));
        assertFalse(queue.isGone(2L, 7));
    }
}
