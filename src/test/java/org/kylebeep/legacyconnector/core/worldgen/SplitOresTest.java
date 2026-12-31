package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Split deep layer: an ore written at one old height stands in the world as often as the mod wrote it, over the cells of both passes. */
class SplitOresTest {
    /** How many of the two cells keep an ore of that old height, both passes together: 2 is the original's amount. */
    private static int kept(int legacyY, int startY) {
        int kept = 0;
        for (boolean toDeep : new boolean[] {false, true}) {
            if (!OreSpread.refuseSplit(false, legacyY, legacyY, startY, 64, toDeep)) kept++;
            int modern = legacyY - 64;
            if (modern < 16 && !OreSpread.refuseSplit(true, legacyY, modern, startY, 64, toDeep)) kept++;
        }
        return kept;
    }

    @Test
    void everyHeightKeepsItsAmount() {
        for (int y = 0; y < 128; y++) assertEquals(2, kept(y, y), "old height " + y);
    }

    /** A vein of the deep layer does not end flat at modern 0. */
    @Test
    void aVeinFromBelowGoesOn() {
        assertEquals(3, kept(65, 60));
    }

    @Test
    void theStartIsTheVeins() {
        assertEquals(70, OreSpread.vein(3, 70, 3, () -> OreSpread.startY(3, 63, 3)));
        assertEquals(500, OreSpread.startY(1000, 500, 1000), "the first write of a vein nobody announced");
        assertEquals(500, OreSpread.startY(1002, 504, 1001));
        assertEquals(520, OreSpread.startY(1002, 520, 1001), "too far to be the same vein");
    }

    /** What one pass wrote says nothing about the next, which may be another chunk's or another world's. */
    @Test
    void aPassStartsWithoutTheVeinsOfTheLast() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        for (int again = 0; again < 2; again++) {
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$enterDeepPass(-64);
            try {
                int y = again == 0 ? 60 : 66;
                assertEquals(y, OreSpread.startY(5, y, 5));
            } finally {
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$leaveDeepPass();
            }
        }
    }
}
