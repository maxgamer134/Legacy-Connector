package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class StandInLoadsTest {
    @Test
    void aTickWithManyLoadsIsToldOnceAMinute() {
        var counts = new StandInLoads.Counts();
        for (int i = 0; i < StandInLoads.Counts.MANY; i++) assertFalse(counts.loaded(10, 1_000_000));
        assertTrue(counts.loaded(10, 1_000_000));
        assertFalse(counts.loaded(10, 0));
        for (int i = 0; i < 10; i++) assertFalse(counts.loaded(11, 0));
        for (int i = 0; i < StandInLoads.Counts.MANY; i++) assertFalse(counts.loaded(2000, 0));
        assertTrue(counts.loaded(2000, 0));
        assertEquals("21 loads, 5 ms, at most 10 in one tick", counts.toString());
    }
}
