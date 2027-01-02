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

    /** 1.12.2's orientCamera for a sleeper, in the order of its calls: the bed, the entity's yaw and pitch taken back, roll, pitch and yaw of the event. */
    private static org.joml.Matrix3f sleeper(float bed, float yaw, float pitch, float newYaw, float newPitch, float newRoll) {
        double r = Math.PI / 180.0;
        return new org.joml.Matrix3f().rotateY((float) ((bed + 180.0F) * r)).rotateY((float) (-(yaw + 180.0F) * r)).rotateX((float) (-pitch * r))
                .rotateZ((float) (newRoll * r)).rotateX((float) (newPitch * r)).rotateY((float) ((newYaw + 180.0F) * r));
    }

    @Test
    void aSleepersViewIsOffTheBedByTheChange() {
        float[][] answers = {{30, 12, 0}, {37, 12, 0}, {30, 17, 0}, {30, 12, 8}, {41, 5, -9}, {-170, 60, 20}};
        for (float[] a : answers) {
            var angles = OldCameraAngles.inBed(OldCameraAngles.view(-90.0F, 0.0F, 0.0F), OldCameraAngles.view(30.0F, 12.0F, 0.0F), OldCameraAngles.view(a[0], a[1], a[2]));
            assertTrue(sleeper(-90.0F, 30.0F, 12.0F, a[0], a[1], a[2]).equals(OldCameraAngles.view(angles.x, angles.y, angles.z), 1.0E-4F), java.util.Arrays.toString(a) + " " + angles);
        }
        var still = OldCameraAngles.inBed(OldCameraAngles.view(-90.0F, 0.0F, 0.0F), OldCameraAngles.view(30.0F, 12.0F, 0.0F), OldCameraAngles.view(30.0F, 12.0F, 0.0F));
        assertEquals(-90.0F, still.x, 1.0E-3F);
        assertEquals(0.0F, still.y, 1.0E-3F);
        assertEquals(0.0F, still.z, 1.0E-3F);
    }

    /** One mod steers the camera by hand, another answers the event: the answer turns the level, the first one's rotation stays. */
    @Test
    void anAnswerKeepsARotationWrittenByHand() throws ReflectiveOperationException {
        var camera = new net.minecraft.client.Camera();
        int[] turns = {0};
        OldCameraAngles.turn(camera, event(15.0F, 5.0F), () -> turns[0]++);
        assertEquals(1, turns[0], "the game's own turn");
        var written = new org.joml.Quaternionf().rotationYXZ(1.0F, 0.5F, 0.0F);
        OldCameraFrame.setRotation(camera, written);
        OldCameraAngles.turn(camera, event(15.0F, 5.0F), () -> turns[0]++);
        assertEquals(1, turns[0]);
        assertEquals(15.0F, OldCameraFrame.yRot(camera));
        assertEquals(5.0F, OldCameraFrame.xRot(camera));
        assertTrue(written.equals(OldCameraFrame.rotation(camera), 1.0E-6F));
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
