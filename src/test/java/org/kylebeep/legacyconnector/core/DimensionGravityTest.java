package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** The numbers of a reduction of 0.062 and 0.058, as the 1.7.10 and 1.12.2 hooks compute them, and the base value older versions saved. */
class DimensionGravityTest {
    /** One tick of an item: gravity, drag, then what is given back. */
    private static double speedAfter(int ticks, float reduction) {
        double v = 0;
        for (int i = 0; i < ticks; i++) v = (v - 0.03999999910593033D) * 0.98D + DimensionGravity.givenToItem(reduction);
        return v;
    }

    @Test
    void anItemFallsWithTheModsFormula() {
        for (float reduction : new float[] {0.062F, 0.058F}) {
            double gravity = 0.03999999910593033D - reduction / 1.75D;
            double v = 0;
            for (int i = 0; i < 40; i++) v = (v - gravity) * 0.98D;
            assertEquals(v, speedAfter(40, reduction), 1.0E-9D);
            assertTrue(speedAfter(40, reduction) < 0, "it falls");
        }
    }

    @Test
    void aStrongReductionStillFalls() {
        assertEquals(-0.002D * 0.98D, speedAfter(1, 0.5F), 1.0E-9D);
    }

    @Test
    void onlyAValueWrittenBeforeIsPutBack() {
        assertEquals(0.018D, DimensionGravity.living(0.062F), 1.0E-8D);
        assertTrue(DimensionGravity.writtenBefore(0.08D - 0.062F, 0.062F));
        assertFalse(DimensionGravity.writtenBefore(0.018D, 0.062F), "a value somebody else chose");
        assertFalse(DimensionGravity.writtenBefore(0.08D, 0.062F));
    }
}
