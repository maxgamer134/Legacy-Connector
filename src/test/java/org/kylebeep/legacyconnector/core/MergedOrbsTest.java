package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MergedOrbsTest {
    @Test
    void mergedOrbsAreWorthTheirSum() {
        assertEquals(7, MergedOrbs.whole(7, 1));
        assertEquals(35, MergedOrbs.whole(7, 5));
        assertEquals(2477, MergedOrbs.whole(2477, 20)); // the sum would not fit the saved short: left as it is
        assertEquals(0, MergedOrbs.whole(0, 3));
    }
}
