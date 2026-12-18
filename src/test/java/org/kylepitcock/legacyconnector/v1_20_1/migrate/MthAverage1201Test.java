package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** {@code Mth.average(long[])} of 1.20.1 and older code (ATM8 client run 29: a mod averaging the tick times failed the server tick). */
class MthAverage1201Test {
    @Test
    void theMeanOfTheValues() {
        assertEquals(2.5, Round7Compat.average(new long[] {1, 2, 3, 4}));
        assertEquals(50_000_000.0, Round7Compat.average(new long[] {40_000_000L, 60_000_000L}));
        assertTrue(Double.isNaN(Round7Compat.average(new long[0])), "as 1.20.1: 0/0");
    }
}
