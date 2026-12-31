package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** The one mix of a living renderer's own colour against what 1.7.10 and 1.12.2 drew. */
class HitTintTest {
    /** What the entity shader makes of a texel. */
    private static float[] shown(float[] texel, float[] mix) {
        float[] out = new float[3];
        for (int i = 0; i < 3; i++) out[i] = texel[i] * (1.0F - mix[3]) + mix[i] * mix[3];
        return out;
    }

    private static float[] blend(float[] under, float r, float g, float b, float a) {
        return new float[] {under[0] * (1.0F - a) + r * a, under[1] * (1.0F - a) + g * a, under[2] * (1.0F - a) + b * a};
    }

    @Test
    void aRedFlashTurnsABlueTexelMagenta() {
        float[] blue = {0.0F, 0.0F, 1.0F};
        assertArrayEquals(blend(blue, 1.0F, 0.0F, 0.0F, 0.4375F), shown(blue, HitTint.over(0x70FF0000, false)), 0.0001F);
    }

    @Test
    void aColourLiesOverTheRedOfAHurtEntity() {
        float[] grey = {0.5F, 0.5F, 0.5F};
        float[] hurt = blend(grey, 1.0F, 0.0F, 0.0F, HitTint.HURT);
        assertArrayEquals(blend(hurt, 1.0F, 1.0F, 0.0F, 0.5F), shown(grey, HitTint.over(0x80FFFF00, true)), 0.0001F);
    }

    @Test
    void blackDarkensAndFullColourCovers() {
        float[] grey = {0.5F, 0.5F, 0.5F};
        assertArrayEquals(new float[] {0.25F, 0.25F, 0.25F}, shown(grey, HitTint.over(0x80000000, false)), 0.0001F);
        assertArrayEquals(new float[] {0.0F, 1.0F, 0.0F}, shown(grey, HitTint.over(0xFF00FF00, false)), 0.0001F);
    }

    @Test
    void whiteKeepsVanillasTexelsUnlessTheyEnd() {
        assertNull(HitTint.over(0x00FF0000, false));
        assertNull(HitTint.over(0x00FF0000, true));
        assertNull(HitTint.over(0x33FFFFFF, false));   // the creeper's flash
        assertNull(HitTint.over(0xBFFFFFFF, true));
        assertEquals(1.0F, HitTint.over(0xFFFFFFFF, false)[3], 0.0001F);
    }

    @Test
    void aFadingColourTakesAtMostSixteenTexels() {
        var shares = new java.util.HashSet<Float>();
        for (int alpha = 1; alpha < 256; alpha++) shares.add(HitTint.over(alpha << 24 | 0xFF0000, false)[3]);
        assertEquals(16, shares.size());
    }
}
