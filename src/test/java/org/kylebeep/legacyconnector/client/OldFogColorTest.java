package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Values worked out from the bytecode of EntityRenderer.updateFogColor and updateRenderer (1.7.10, 1.12.2). */
class OldFogColorTest {
    /** {@code fogColor1 += (light * (1 - far) + far - fogColor1) * 0.1F}, a tick after a mod wrote 0.5 to it. */
    @Test
    void theLightIsFollowedOnFromWhatAModWrote() {
        OldFogColor.follow(1, true, 0.5F, 0.25F);
        assertEquals(0.5F, OldFogColor.brightness(1, 1.0F, 0.25F), 1.0E-5F);
        OldFogColor.tick(1.0F, 1.0F);
        assertEquals(0.5F, OldFogColor.brightness(1, 0.0F, 0.25F), 1.0E-5F);
        assertEquals(0.55F, OldFogColor.brightness(1, 1.0F, 0.25F), 1.0E-5F);
    }

    private static final float[] COLOR = {128 / 255.0F, 64 / 255.0F, 32 / 255.0F};

    @Test
    void aFluidsColourIsAsDarkAsItsPlace() {
        assertArrayEquals(new float[] {0.25098F, 0.12549F, 0.06275F}, OldFogColor.shade(COLOR, 0.5F, 64 * 0.03125D, 0, 0), 1.0E-4F);
        assertArrayEquals(new float[] {0.06275F, 0.03137F, 0.01569F}, OldFogColor.shade(COLOR, 0.5F, 16 * 0.03125D, 0, 0), 1.0E-4F);
        assertArrayEquals(new float[] {0, 0, 0}, OldFogColor.shade(COLOR, 0.5F, -1, 0, 1), 0);
    }

    @Test
    void aBossDarkensAndNightVisionBrightens() {
        assertArrayEquals(new float[] {0.35137F, 0.15059F, 0.07529F}, OldFogColor.shade(COLOR, 1, 1, 1, 0), 1.0E-4F);
        assertArrayEquals(new float[] {1, 0.5F, 0.25F}, OldFogColor.shade(COLOR, 0.5F, 1, 0, 1), 1.0E-4F);
    }

    @Test
    void theLightIsReadWhereEachGameReadIt() {
        assertEquals(1, OldFogColor.place(true, true));
        assertEquals(0, OldFogColor.place(true, false));
        assertEquals(1, OldFogColor.place(false, true), "1.12.2: getPositionEyes, not the slab the player stands in");
        assertEquals(1, OldFogColor.place(false, false));
    }

    @Test
    void theLightIsFollowedSlowlyAndCountsLessFarOut() {
        for (int i = 0; i < 400; i++) OldFogColor.tick(0, 1);
        assertEquals(0.25F, OldFogColor.brightness(0, 1, 0.25F), 1.0E-4F);
        assertEquals(1.0F, OldFogColor.brightness(1, 1, 0), 1.0E-4F, "the eyes have their own");
        assertEquals(1.0F, OldFogColor.brightness(0, 1, 2), 0, "32 chunks are no brighter than 16");
        OldFogColor.tick(1, 1);
        assertEquals(0.05F, OldFogColor.brightness(0, 0.5F, 0), 1.0E-4F);
        assertEquals(0.1F * 0.75F + 0.25F, OldFogColor.brightness(0, 1, 0.25F), 1.0E-4F);
    }
}
