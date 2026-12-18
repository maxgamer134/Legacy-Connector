package org.kylepitcock.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 1.16 fog calls made by a fog event listener end up in the event (the range {@code endFog} answers is what the event then carries); exponential fog is
 * drawn as the linear fog that looks like it. The event itself needs a running client, so the test drives the two ends of it directly.
 */
class GlStateFog1165Test {
    @Test
    void exponentialFogOfAListenerBecomesTheEventsLinearRange() {
        GlState1165.beginFog(10.0F, 200.0F);
        GlState1165.fogMode(FogMode1165.EXP2);
        GlState1165.fogDensity(0.05F);
        assertArrayEquals(new float[] {0.0F, 40.0F}, GlState1165.endFog(), 1.0E-4F);

        GlState1165.beginFog(10.0F, 200.0F);
        assertEquals(FogMode1165.LINEAR.value, GlState1165.fogModeForTest(), "every frame starts linear, as 1.16's setupFog set it");
        GlState1165.fogi(0x0B65, 0x0800); // GL_FOG_MODE, GL_EXP
        GlState1165.fog(0x0B62, new float[] {0.1F}); // GL_FOG_DENSITY
        assertArrayEquals(new float[] {0.0F, 39.0F}, GlState1165.endFog(), 1.0E-4F);
    }

    @Test
    void linearCallsKeepTheirRangeAndAnUntouchedEventStaysVanillas() {
        GlState1165.beginFog(10.0F, 200.0F);
        GlState1165.fogEnd(64.0F);
        assertArrayEquals(new float[] {10.0F, 64.0F}, GlState1165.endFog(), "the start vanilla had set is kept");

        GlState1165.beginFog(10.0F, 200.0F);
        assertNull(GlState1165.endFog(), "no listener set fog: vanilla's own");

        GlState1165.beginFog(10.0F, 200.0F);
        GlState1165.fogMode(FogMode1165.EXP);
        GlState1165.fogDensity(0.0F);
        float[] none = GlState1165.endFog();
        assertTrue(none[0] > 1.0E5F, "density 0: no fog");

        assertNull(GlState1165.endFog(), "outside the event nothing is pending");
    }
}
