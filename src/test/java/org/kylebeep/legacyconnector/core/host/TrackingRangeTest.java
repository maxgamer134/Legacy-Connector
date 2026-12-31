package org.kylebeep.legacyconnector.core.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TrackingRangeTest {
    @Test
    void aShortRangeStaysShort() {
        assertEquals(1, TrackingRange.chunks(10));
        assertEquals(1, TrackingRange.chunks(16));
        assertEquals(2, TrackingRange.chunks(17));
        assertEquals(3, TrackingRange.chunks(48));
        assertEquals(4, TrackingRange.chunks(64));
        assertEquals(16, TrackingRange.chunks(256));
        assertEquals(4, TrackingRange.chunks(0), "none given");
    }

    /** The sum of ChunkMap and DedicatedServer.getScaledTrackingDistance, at the highest broadcast percentage a server may set. */
    @Test
    void aRangeWithoutEndReachesEverybody() {
        for (int blocks : new int[] {1 << 20, 1 << 24, Integer.MAX_VALUE - 15, Integer.MAX_VALUE}) {
            int distance = 1000 * (TrackingRange.chunks(blocks) * 16) / 100;
            assertTrue(distance >= 1 << 20, blocks + " blocks became " + distance);
        }
    }
}
