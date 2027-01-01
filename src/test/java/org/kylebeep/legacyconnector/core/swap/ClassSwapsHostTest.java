package org.kylebeep.legacyconnector.core.swap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Coremods of 1.6.4, 1.5.2 and 1.4.7 mods change the 1.7.10 shim classes those mods run on: their in-place swaps are the 1.7.10 player swaps'
 * (Player API 1.6.4 listed its EntityPlayerSP methods under 1.6.4, which no swap runtime asked for, and Smart Moving 14.6 never ran).
 */
class ClassSwapsHostTest {
    @Test
    void preSevenSwapsAreTheHostShimsSwaps() {
        assertEquals("1.7.10", ClassSwaps.host("1.6.4"));
        assertEquals("1.7.10", ClassSwaps.host("1.5.2"));
        assertEquals("1.7.10", ClassSwaps.host("1.4.7"));
        assertEquals("1.12.2", ClassSwaps.host("1.12.2"));
        String vanilla = "net/minecraft/client/entity/TestOnlyPlayerSP";
        ClassSwaps.read("1.6.4", List.of("inplace\t" + vanilla + "\tapi/player/client/ClientPlayerAPI\tmoveEntityWithHeading/2\t"));
        assertTrue(ClassSwaps.inPlace("1.7.10", vanilla).contains("moveEntityWithHeading/2"));
        assertTrue(ClassSwaps.inPlaceClasses("1.7.10").contains(vanilla));
        // the other version's player view is not asked for (it was made for every player, many times a frame)
        assertTrue(ClassSwaps.listed("1.7.10"));
        assertFalse(ClassSwaps.listed("1.12.2"));
    }

    @Test
    void codeBeforeTheReturnIsNoSwapButAnotherAnswer() {
        String vanilla = "net/minecraft/item/TestOnlyEnds";
        ClassSwaps.read("1.12.2", List.of("ends\t" + vanilla + "\t-\tisInfinite/3\t-"));
        assertTrue(ClassSwaps.changed("1.12.2", vanilla).contains("isInfinite/3"));
        assertTrue(ClassSwaps.changedClasses("1.12.2").contains(vanilla));
        assertTrue(ClassSwaps.inPlace("1.12.2", vanilla).isEmpty());
        assertFalse(ClassSwaps.inPlaceClasses("1.12.2").contains(vanilla));
        assertFalse(ClassSwaps.listed("1.12.2"));
    }
}
