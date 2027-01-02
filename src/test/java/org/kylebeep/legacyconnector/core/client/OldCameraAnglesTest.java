package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.Consumer;
import net.neoforged.neoforge.client.event.ViewportEvent.ComputeCameraAngles;
import org.junit.jupiter.api.Test;

/** Forge 1.16.5 and 1.20.1: {@code camera.setup(...); event = onCameraSetup(camera); camera.setAnglesInternal(event.yaw, event.pitch)}. */
class OldCameraAnglesTest {
    /** Without its constructor, which asks a running client for its renderer. */
    private static ComputeCameraAngles event(float yaw, float pitch) throws ReflectiveOperationException {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        var event = (ComputeCameraAngles) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(ComputeCameraAngles.class);
        event.setYaw(yaw);
        event.setPitch(pitch);
        return event;
    }

    @Test
    void anOldModIsAskedWhenTheCameraStands() throws ReflectiveOperationException {
        Consumer<ComputeCameraAngles> first = e -> e.setYaw(e.getYaw() + 5.0F), second = e -> e.setYaw(e.getYaw() * 2.0F);
        var during = event(10.0F, 20.0F);
        assertFalse(OldCameraAngles.later(during, first), "another mod posts the event itself: asked at once");
        Object outer = OldCameraAngles.open();
        try {
            assertTrue(OldCameraAngles.later(during, first));
            assertTrue(OldCameraAngles.later(during, second));
            assertEquals(10.0F, during.getYaw(), "the camera is pulled back along the player's view");
            var placed = OldCameraAngles.ask(event(190.0F, -20.0F)); // seen from the front
            assertEquals(390.0F, placed.getYaw(), "in the order they were asked, from the angles of the view");
            assertEquals(-20.0F, placed.getPitch());
        } finally {
            OldCameraAngles.close(outer);
        }
        assertFalse(OldCameraAngles.later(during, first));
    }

    /** A mod's helper camera, set up inside its listener. */
    @Test
    void aCameraSetUpInsideAListenerDoesNotAskAgain() throws ReflectiveOperationException {
        int[] asked = {0};
        Object outer = OldCameraAngles.open();
        try {
            OldCameraAngles.later(event(0, 0), e -> {
                asked[0]++;
                Object inner = OldCameraAngles.open();
                try {
                    OldCameraAngles.later(e, again -> asked[0]++);
                    assertNull(OldCameraAngles.ask(null, 1.0F));
                } finally {
                    OldCameraAngles.close(inner);
                }
            });
            OldCameraAngles.ask(event(0, 0));
        } finally {
            OldCameraAngles.close(outer);
        }
        assertEquals(1, asked[0]);
    }
}
