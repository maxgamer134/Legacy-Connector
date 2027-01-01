package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.org.lwjgl.input.Mouse;
import org.junit.jupiter.api.Test;

/** A mouse event that is no scroll has wheel 0, whatever was scrolled in screens before (#151: every turn of the view repeated a scroll step). */
class MouseEventWheelTest {
    @Test
    void aMovementHasNoWheel() {
        Mouse.getDWheel();
        Mouse.mcc$scrolled(-1);
        try {
            assertEquals(-120, Mouse.getEventDWheel());
            Mouse.mcc$setEventWheel(0, true);
            assertEquals(0, Mouse.getEventDWheel());
            Mouse.mcc$setEventWheel(0, false);
            assertEquals(-120, Mouse.getDWheel(), "polling still gets the scrolling");
        } finally {
            Mouse.mcc$setEventWheel(0, false);
            Mouse.getDWheel();
        }
    }

    private static void write(String field, int value) throws Exception {
        var f = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(Mouse.class, field);
        org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setInt(f, null, value);
    }

    /** TooManyItems turns its page and zeroes both wheel values, so the screen does not scroll as well. */
    @Test
    void aModTakesTheWheelByReflection() throws Exception {
        try {
            Mouse.mcc$scrolled(1);
            Mouse.mcc$setEventWheel(120, true);
            write("event_dwheel", 0);
            write("dwheel", 0);
            assertEquals(0, Mouse.getEventDWheel());
            assertEquals(0, Mouse.getDWheel());
            Mouse.mcc$setEventWheel(-120, true);
            assertEquals(-120, Mouse.getEventDWheel(), "the next event has its own");
        } finally {
            Mouse.mcc$setEventWheel(0, true);
            Mouse.mcc$setEventWheel(0, false);
            Mouse.getDWheel();
        }
    }

    /** The same by a 1.12.2 mod: that version's class has a field of its own, and what is written there is the event's wheel. */
    @Test
    void aModOf1122TakesTheWheelByReflection() throws Exception {
        var f = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(
                legacyconnector.v1_12_2.org.lwjgl.input.Mouse.class, "event_dwheel");
        legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$setEventWheel(120);
        try {
            assertEquals(120, org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getInt(f, null));
            org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.setInt(f, null, 0);
            assertEquals(0, legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$getEventWheel());
        } finally {
            legacyconnector.v1_12_2.org.lwjgl.input.Mouse.mcc$setEventWheel(0);
        }
    }

    /** Logistics Pipes moves the pointer away while it draws the screen under a sub window. */
    @Test
    void aWrittenPositionHoldsForTheFrame() throws Exception {
        write("x", 7);
        write("y", 9);
        assertEquals(7, Mouse.getX());
        assertEquals(9, Mouse.getY());
        Mouse.mcc$beginFrame();
        assertEquals(0, Mouse.getX(), "no window in a test");
    }
}
