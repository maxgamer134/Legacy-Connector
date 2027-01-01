package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** {@link VeinCalls}: the vein of a mod's own generator belongs to one pass, whichever of its blocks a pass finds rock for first. */
class VeinCallsTest {
    private static final int PASSES = 4;

    @AfterEach
    void leave() {
        for (int i = 0; i < 4; i++) VeinCalls.exit(); // whatever a test left open, near this place or not
        OreSpread.reset();
    }

    /** The pass of a vein called at the position, whose first ore stands so far from it. */
    private static int pass(boolean said, int x, int y, int z, int dx, int dy, int dz) {
        OreSpread.reset(); // each pass starts anew
        if (said) VeinCalls.enter(x, y, z);
        try {
            return OreSpread.veinPass(x + dx, y + dy, z + dz, PASSES);
        } finally {
            if (said) VeinCalls.exit();
        }
    }

    @Test
    void everyPassGivesTheSameAnswerWhateverItFindsFirst() {
        int torn = 0;
        int[] kept = new int[PASSES + 1];
        for (int x = -400; x < 400; x += 16) {
            for (int y = 5; y < 60; y += 7) {
                int a = pass(true, x, y, -x, 8, 0, 9), b = pass(true, x, y, -x, 6, -2, 7), c = pass(true, x, y, -x, 20, 6, 3), d = pass(true, x, y, -x, -12, 3, 24);
                assertTrue(a == b && b == c && c == d, "the vein called at " + x + " " + y + " " + -x + " is kept by " + a + ", " + b + ", " + c + " and " + d);
                assertEquals(OreSpread.decide(x, y, -x, PASSES), a, "the choice is that of the position");
                kept[a]++;
                if (pass(false, x, y, -x, 8, 0, 9) != pass(false, x, y, -x, 6, -2, 7)) torn++;
            }
        }
        assertTrue(torn > 200, "without the position most of them differ: " + torn + " of 400");
        for (int k : kept) assertTrue(k > 40, "every height still gets its share: " + java.util.Arrays.toString(kept));
    }

    @Test
    void oresFarFromThePositionAreNoPartOfIt() {
        VeinCalls.enter(0, 40, 0);
        int differ = 0;
        for (int i = 0; i < 40; i++) {
            OreSpread.reset();
            int x = 60 + 30 * i;
            assertEquals(OreSpread.decide(x, 20, 5, PASSES), OreSpread.veinPass(x, 20, 5, PASSES), "a vein of its own");
            if (OreSpread.veinPass(x, 20, 5, PASSES) != OreSpread.decide(0, 40, 0, PASSES)) differ++;
        }
        assertTrue(differ > 15, "they are spread: " + differ);
        assertNull(VeinCalls.of(0, 57, 0));
        assertNull(VeinCalls.of(25, 40, 0));
        assertNull(VeinCalls.of(0, 40, -17));
    }

    @Test
    void theInnermostCallCountsAndTheOuterOneAfterIt() {
        VeinCalls.enter(0, 30, 0);
        VeinCalls.enter(4, 31, 4);
        assertEquals(4, VeinCalls.of(5, 31, 5)[0]);
        VeinCalls.enterNowhere();
        assertNull(VeinCalls.of(5, 31, 5), "a call without a position");
        VeinCalls.exit();
        VeinCalls.exit();
        assertEquals(0, VeinCalls.of(5, 31, 5)[0]);
        VeinCalls.exit();
        assertNull(VeinCalls.of(5, 31, 5));
        VeinCalls.exit(); // one too many does no harm
    }

    @Test
    void theGamesOwnVeinInsideACallKeepsItsOwnStart() {
        for (int x = 0; x < 320; x += 16) {
            int at = x;
            VeinCalls.enter(at, 20, 0);
            assertEquals(OreSpread.decide(at + 3, 25, 2, PASSES), OreSpread.vein(at + 3, 25, 2, () -> OreSpread.veinPass(at + 9, 25, 9, PASSES)));
            assertEquals(25, OreSpread.vein(at + 3, 25, 2, () -> OreSpread.startY(at + 9, 24, 9)));
            assertEquals(20, OreSpread.startY(at + 9, 24, 9), "the height the call was given");
            VeinCalls.exit();
        }
    }

    @Test
    void anOreThatTakesTheVeinsPlaceGoesWithIt() {
        for (int x = 0; x < 320; x += 16) {
            OreSpread.reset();
            VeinCalls.enter(x, 20, 0);
            int kept = OreSpread.veinPass(x + 8, 20, 8, PASSES);
            for (int p = 0; p <= PASSES; p++) assertEquals(p != kept, OreSpread.refuseSwap(x + 9, 21, 8, p, -64));
            VeinCalls.exit();
        }
    }
}
