package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The clock of mods from before the rule that stops the day. */
class OldClockTest {
    @Test
    void theClockIsTheDayWhileThatRuns() {
        var count = new OldClock.Count();
        for (long day = 100; day < 200; day++) assertFalse(count.tick(day));
        assertEquals(0, count.ahead());
    }

    @Test
    void itGrowsByOneEachTickOfAStandingDay() {
        var count = new OldClock.Count();
        long day = 6000, last = day - 1;
        for (int i = 0; i < 50; i++) {
            if (i < 10) day++;
            count.tick(day);
            long now = day + count.ahead();
            assertEquals(i == 0 ? last + 2 : last + 1, now);
            last = now;
        }
        assertEquals(40, count.ahead());
    }

    @Test
    void withTheDayItShowsTheSameTimeAgainAndNeverGoesBack() {
        var count = new OldClock.Count();
        long day = 6000, last = 0;
        count.tick(day);
        for (int i = 0; i < 500; i++) count.tick(day);
        for (int i = 0; i < 100; i++) {
            count.tick(++day);
            assertTrue(day + count.ahead() > last);
            last = day + count.ahead();
        }
        assertEquals(24000, count.ahead());
    }

    /** A day made slower moves in some ticks only: the clock goes on in the others, and no whole day is skipped again and again. */
    @Test
    void aSlowDayIsNoRunningDay() {
        var count = new OldClock.Count();
        long day = 0;
        for (int i = 0; i < 4000; i++) count.tick(i % 4 == 0 ? ++day : day);
        assertEquals(4000, day + count.ahead());
    }

    @Test
    void aTimeThatIsSetCountsNothing() {
        var count = new OldClock.Count();
        count.tick(6000);
        assertFalse(count.tick(1000));
        assertEquals(0, count.ahead());
        assertTrue(count.tick(1000));
        assertEquals(1, count.ahead());
    }
}
