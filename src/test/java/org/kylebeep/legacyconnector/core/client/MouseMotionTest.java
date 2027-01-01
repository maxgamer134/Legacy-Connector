package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** What old code gets when it asks for the mouse motion: that of one frame, as the old game asked on every frame itself. */
class MouseMotionTest {
    @Test
    void theFirstQuestionBringsOneFrameOnly() {
        var motion = new MouseMotion();
        motion.startAt(960, 540);
        for (int frame = 1; frame <= 1000; frame++) assertArrayEquals(new int[] {3, -2}, motion.gameAsks(960 + 3 * frame, 540 + 2 * frame));
        assertEquals(3, motion.askX(960 + 3 * 1001));
        assertEquals(-2, motion.askY(540 + 2 * 1001));
    }

    @Test
    void whatAModTookIsNotTakenAgain() {
        var motion = new MouseMotion();
        motion.startAt(0, 0);
        assertEquals(5, motion.askX(5.75));
        assertNull(motion.gameAsks(5.75, 8), "the mod had this frame's motion");
        assertEquals(0, motion.askY(8), "nobody asked for the way up, so the game took it");
        assertNull(motion.gameAsks(5.75, 8));
        assertArrayEquals(new int[] {1, 0}, motion.gameAsks(6.0, 8), "part of a pixel is kept");
    }

    @Test
    void puttingThePointerSomewhereIsNoMotion() {
        for (var motion : new MouseMotion[] {MouseMotion.HELPER_1710, MouseMotion.HELPER_1122, MouseMotion.LIBRARY}) {
            motion.startAt(10, 10);
            MouseMotion.gameStartsAt(960, 540);
            assertEquals(2, motion.askX(962));
            assertEquals(1, motion.askY(539));
            motion.forget();
            assertEquals(0, motion.askX(5000));
        }
    }
}
