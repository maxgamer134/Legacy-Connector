package org.kylebeep.legacyconnector.core.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Mouse.getEventDX and getEventDY of one event. */
class EventMotionTest {
    private final EventMotion motion = new EventMotion();

    private void event(int x, int y, int dx, int dy) {
        motion.begin(x, y);
        for (int i = 0; i < 2; i++) { // a handler may ask twice
            assertEquals(dx, motion.dx());
            assertEquals(dy, motion.dy());
        }
        motion.end();
    }

    @Test
    void eachEventHasItsOwnWay() {
        event(100, 50, 0, 0);
        event(103, 49, 3, -1);
        event(103, 49, 0, 0); // a click where the mouse is
        motion.reset();
        event(500, 10, 0, 0);
    }

    @Test
    void anEventSentOnIsTheSame() {
        event(0, 0, 0, 0);
        motion.begin(7, 8);
        motion.begin(7, 8);
        assertEquals(7, motion.dx());
        motion.end();
        assertTrue(motion.active());
        assertEquals(8, motion.dy());
        motion.end();
        assertFalse(motion.active());
    }
}
