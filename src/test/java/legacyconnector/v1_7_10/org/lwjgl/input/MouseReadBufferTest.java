package legacyconnector.v1_7_10.org.lwjgl.input;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

/** LWJGL 2's Mouse.readBuffer, read by reflection: one pending byte from a handled screen event until that frame's draw ends. */
class MouseReadBufferTest {
    private static ByteBuffer buffer() throws ReflectiveOperationException {
        Field f = Mouse.class.getDeclaredField("readBuffer");
        f.setAccessible(true);
        return (ByteBuffer) f.get(null);
    }

    @Test
    void heldEventIsPendingForOneDraw() throws ReflectiveOperationException {
        ByteBuffer buf = buffer();
        Mouse.mcc$frameDrawn();
        assertFalse(buf.hasRemaining());
        assertEquals(-1, Mouse.getEventButton());

        Mouse.mcc$holdEvent(1, true, 0);
        assertSame(buf, buffer(), "the field keeps one buffer, as mods cache it");
        assertTrue(buf.hasRemaining());
        assertEquals(1, Mouse.getEventButton());
        assertTrue(Mouse.getEventButtonState());

        Mouse.mcc$frameDrawn();
        assertFalse(buf.hasRemaining());
        assertEquals(-1, Mouse.getEventButton());
        assertFalse(Mouse.getEventButtonState());
    }

    @Test
    void eventBeingDispatchedWinsOverHeldOne() throws ReflectiveOperationException {
        Mouse.mcc$holdEvent(0, true, 0);
        Mouse.mcc$setEvent(2, false);
        try {
            assertEquals(2, Mouse.getEventButton());
            assertFalse(Mouse.getEventButtonState());
        } finally {
            Mouse.mcc$setEvent(-1, false);
            Mouse.mcc$frameDrawn();
        }
        assertFalse(buffer().hasRemaining());
    }

    @Test
    void heldWheelIsTheEventWheel() {
        Mouse.mcc$holdEvent(-1, false, 120);
        try {
            assertEquals(120, Mouse.getEventDWheel());
        } finally {
            Mouse.mcc$frameDrawn();
        }
    }
}
