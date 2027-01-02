package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class Probed1152Test {
    @Test
    void theEndPortalHasFewerLayersFartherAway() {
        assertEquals(15, Probed1152.passes(0));
        assertEquals(15, Probed1152.passes(256));
        assertEquals(14, Probed1152.passes(257));
        assertEquals(1, Probed1152.passes(40000));
    }
}
