package org.kylepitcock.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The modern level field behind legacy skylightSubtracted writes exists under its runtime name. */
class SkyDarkenTest {
    @Test
    void fieldFound() {
        assertTrue(SkyDarken.available());
    }
}
