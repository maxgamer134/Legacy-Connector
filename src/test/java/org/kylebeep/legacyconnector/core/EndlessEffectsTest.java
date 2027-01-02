package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EndlessEffectsTest {
    @Test
    void anEndlessEffectReadsAsAVeryLongOne() {
        assertEquals(EndlessEffects.SHOWN, EndlessEffects.shown(-1));
        assertEquals(200, EndlessEffects.shown(200));
        assertEquals(-1, EndlessEffects.given(EndlessEffects.SHOWN, true));
        assertEquals(EndlessEffects.SHOWN, EndlessEffects.given(EndlessEffects.SHOWN, false));
        assertEquals(200, EndlessEffects.given(200, true));
    }
}
