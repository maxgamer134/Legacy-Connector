package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A player standing still in a tiny gravity on the server: what 1.7.10's order (drop small speeds, then fall) leaves after many ticks. */
class KeptFallSpeed1710Test {
    private static double after(int ticks, double gravity, boolean repaired) {
        double v = 0;
        for (int i = 0; i < ticks; i++) {
            double size = Math.abs(v);
            if (repaired) size = CoremodSites.keptFallSpeed(size, gravity);
            if (size < 0.003) v = 0;
            v = (v - gravity) * 0.98F;
        }
        return v;
    }

    @Test
    void aStationsGravityNeverAddsUp() {
        assertEquals(-0.0049, after(400, 0.005, true), 1.0E-4);
        assertTrue(after(400, 0.005, false) < -0.2, "without the limit the fall adds up");
    }

    @Test
    void theMoonStillPulls() {
        assertEquals(after(60, 0.018, false), after(60, 0.018, true), 1.0E-9);
    }

    @Test
    void ordinaryGravityKeepsTheGamesOwnLimit() {
        assertEquals(0.004, CoremodSites.keptFallSpeed(0.004, 0.08));
        assertEquals(0.006, CoremodSites.keptFallSpeed(0.006, 0.005));
    }
}
