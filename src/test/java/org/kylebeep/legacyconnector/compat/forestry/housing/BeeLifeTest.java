package org.kylebeep.legacyconnector.compat.forestry.housing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A queen of an old mod's housing or frame lives as long over Forestry CE as in Forestry 4. */
class BeeLifeTest {
    /** The health a cycle takes on average in Forestry 4's IndividualLiving.age: 1 / factor. */
    private static float taken(float lifespan) {
        return 1f / lifespan;
    }

    @Test
    void aLongerLifeAgesSlower() {
        // the bee house: 3 in Forestry 4, "current / 3" in CE
        for (float factor : new float[] {3f, 1.5f, 1f, 0.5f, 0.1f}) assertEquals(taken(factor), BeeLife.aging(1f, factor), 1.0e-5f, "factor " + factor);
    }

    @Test
    void factorsMultiply() {
        assertEquals(taken(3f * 0.5f), BeeLife.aging(BeeLife.aging(1f, 3f), 0.5f), 1.0e-5f);
        assertEquals(1.5f, BeeLife.lifespan(0.5f, 1f / 3f), 1.0e-5f);
    }

    @Test
    void aFactorOfNothingKillsAtOnceWhateverElseIsThere() {
        assertTrue(BeeLife.aging(1f, 0f) < 0);
        assertTrue(BeeLife.aging(BeeLife.aging(1f, 0f), 3f) < 0);
        assertTrue(BeeLife.aging(BeeLife.aging(1f, 0f), 0f) < 0);
        assertEquals(0f, BeeLife.lifespan(3f, -1f));
    }

    @Test
    void thereAndBack() {
        for (float factor : new float[] {3f, 1f, 0.25f}) assertEquals(factor, BeeLife.lifespan(1f, BeeLife.aging(1f, factor)), 1.0e-4f);
        assertTrue(Float.isFinite(BeeLife.lifespan(1f, 0f)) && BeeLife.lifespan(1f, 0f) > 1000f);
    }
}
