package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's ForgeEventFactory.onPlaySoundAtEntity posts one event; the modern event it now also fires is not to post another. */
class EventsToldOnce1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theSoundHandedOverIsSkippedOnceAndOthersAreNot() {
        boolean[] seen = ForgeEvents1122.mcc$soundTold(null, null, () -> new boolean[] {
                ForgeEvents1122.mcc$soundWasTold(new Object(), null), ForgeEvents1122.mcc$soundWasTold(null, null), ForgeEvents1122.mcc$soundWasTold(null, null)});
        assertArrayEquals(new boolean[] {false, true, false}, seen);
        assertFalse(ForgeEvents1122.mcc$soundWasTold(null, null));
    }

    /** {@code BlockEndPortal} called {@code changeDimension(1)} on both sides, for players and everything else. */
    @Test
    void theEndPortalAlwaysNamesDimensionOne() {
        org.junit.jupiter.api.Assertions.assertEquals(1, ForgeEvents1122.dimensionAsked(true, () -> 0));
        org.junit.jupiter.api.Assertions.assertEquals(-1, ForgeEvents1122.dimensionAsked(false, () -> -1));
    }
}
