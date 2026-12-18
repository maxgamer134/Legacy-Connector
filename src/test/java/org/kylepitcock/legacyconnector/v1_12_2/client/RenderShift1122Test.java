package org.kylepitcock.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The world-last floor shift: a shifted generator alone never moves a mod's drawing (Embers' particles sank 64 blocks). */
class RenderShift1122Test {
    @Test
    void modWithShiftedGeneratorDrawsAtWorldHeight() {
        assertFalse(RenderShift1122.shiftsWorldLast("embers", true));
        assertFalse(RenderShift1122.shiftsWorldLast("mist", true));
    }

    @Test
    void modWithoutShiftedGeneratorIsNeverMoved() {
        assertFalse(RenderShift1122.shiftsWorldLast("embers", false));
        assertFalse(RenderShift1122.shiftsWorldLast(null, true));
    }

    @Test
    void customOreGenWireframesMoveDown() {
        assertTrue(RenderShift1122.shiftsWorldLast("CustomOreGen", true));
        assertFalse(RenderShift1122.shiftsWorldLast("CustomOreGen", false));
    }
}
