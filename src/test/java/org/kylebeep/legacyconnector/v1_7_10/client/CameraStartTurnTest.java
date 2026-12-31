package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.joml.Matrix3f;
import org.junit.jupiter.api.Test;

/** A coremod's GL turn drawn before orientCamera (CoremodSites.Client.CAMERA_START) composed with the camera's angles. */
class CameraStartTurnTest {
    private static Matrix3f view(float roll, float pitch, float yaw) {
        return new Matrix3f().rotationZ((float) Math.toRadians(roll)).rotateX((float) Math.toRadians(pitch)).rotateY((float) Math.toRadians(yaw + 180.0F));
    }

    private static void assertSameView(Matrix3f expected, float[] angles) {
        Matrix3f got = view(angles[0], angles[1], angles[2]);
        for (int c = 0; c < 3; c++)
            for (int r = 0; r < 3; r++) assertEquals(expected.get(c, r), got.get(c, r), 1.0E-4F, "view element " + c + "," + r);
    }

    @Test
    void noTurnKeepsTheAngles() {
        float[] a = CoremodClientSites.turnView(new Matrix3f(), 3.0F, -20.0F, 135.0F);
        assertEquals(3.0F, a[0], 1.0E-3F);
        assertEquals(-20.0F, a[1], 1.0E-3F);
        assertEquals(135.0F, a[2], 1.0E-3F);
    }

    /** glRotatef(angle, 0, 0, 1) before orientCamera banks the view: only the roll changes. */
    @Test
    void aViewRollIsTheCameraRoll() {
        float[] a = CoremodClientSites.turnView(new Matrix3f().rotationZ((float) Math.toRadians(12.0F)), 0.0F, 30.0F, -60.0F);
        assertEquals(12.0F, a[0], 1.0E-3F);
        assertEquals(30.0F, a[1], 1.0E-3F);
        assertEquals(-60.0F, a[2], 1.0E-3F);
    }

    /** Any turn (a shake rotates about several axes) gives the same view as 1.7.10's matrix product, and the yaw stays next to the camera's. */
    @Test
    void anyTurnGivesTheLegacyView() {
        float[][] cameras = {{0.0F, 10.0F, 170.0F}, {5.0F, -45.0F, -179.0F}, {0.0F, 80.0F, 720.0F + 30.0F}};
        Matrix3f turn = new Matrix3f().rotationZ((float) Math.toRadians(8.0F)).rotateX((float) Math.toRadians(-3.0F)).rotateY((float) Math.toRadians(4.0F));
        for (float[] c : cameras) {
            float[] a = CoremodClientSites.turnView(new Matrix3f(turn), c[0], c[1], c[2]);
            assertSameView(new Matrix3f(turn).mul(view(c[0], c[1], c[2])), a);
            assertEquals(0.0F, a[2] - c[2], 90.0F, "yaw stays next to the camera's (no jump of 360; near the poles a small turn moves the yaw more)");
        }
    }

    /** The view from the front: the game turns yaw + 180, -pitch and -roll out of what the event answers, and the hook's turn stands before that view. */
    @Test
    void theViewFromTheFrontLeansTheSameWay() {
        Matrix3f bank = new Matrix3f().rotationZ((float) Math.toRadians(12.0F));
        float[] a = CoremodClientSites.turnView(new Matrix3f(bank), 0.0F, 30.0F, -60.0F, true);
        assertEquals(12.0F, -a[0], 1.0E-3F, "the roll that is seen");
        Matrix3f turn = new Matrix3f(bank).rotateX((float) Math.toRadians(-3.0F)).rotateY((float) Math.toRadians(4.0F));
        for (float pitch : new float[] {0.0F, 45.0F, -45.0F}) {
            a = CoremodClientSites.turnView(new Matrix3f(turn), 5.0F, pitch, 170.0F, true);
            assertSameView(new Matrix3f(turn).mul(view(-5.0F, -pitch, 350.0F)), new float[] {-a[0], -a[1], a[2] + 180.0F});
            assertEquals(170.0F, a[2], 30.0F, "yaw stays next to the camera's");
            a = CoremodClientSites.turnView(new Matrix3f(turn), 5.0F, pitch, 170.0F, false);
            assertSameView(new Matrix3f(turn).mul(view(5.0F, pitch, 170.0F)), a);
        }
    }

    /** Straight up and down (where the mouse stops) roll and yaw turn about one axis: the turn goes into the roll and the yaw stays the camera's. */
    @Test
    void aTurnAtThePolesGivesTheLegacyView() {
        for (float pitch : new float[] {90.0F, -90.0F}) {
            for (float turned : new float[] {12.0F, 45.0F, 180.0F}) {
                Matrix3f turn = new Matrix3f().rotationZ((float) Math.toRadians(turned));
                float[] a = CoremodClientSites.turnView(new Matrix3f(turn), 0.0F, pitch, 30.0F);
                assertSameView(new Matrix3f(turn).mul(view(0.0F, pitch, 30.0F)), a);
                assertEquals(30.0F, a[2], 1.0E-3F);
                assertEquals(turned, Math.abs(a[0]), 1.0E-2F);
            }
        }
    }
}
