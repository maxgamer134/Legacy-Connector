package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class ScreenLayeringTest {
    /** What the screen draws: the interface's view (a push back along z), the layering's shrink, then the pose. */
    private static Vector3f drawn(Matrix4f pose, Vector3f vertex) {
        return new Matrix4f().translation(0.0F, 0.0F, -11000.0F).scale(ScreenLayering.SCALE).mul(pose).transformPosition(new Vector3f(vertex));
    }

    @Test
    void inAScreenArmourOnTheBodyEndsUpNearerNotSideways() {
        Matrix4f screen = new Matrix4f().setOrtho(0.0F, 640.0F, 360.0F, 0.0F, 1000.0F, 21000.0F);
        Matrix4f pose = new Matrix4f().translation(330.0F, 120.0F, 50.0F).scale(30.0F, 30.0F, -30.0F);
        Matrix4f armour = new Matrix4f(pose);
        ScreenLayering.armor(armour, screen);
        Vector3f vertex = new Vector3f(0.25F, 1.5F, 0.125F);
        Vector3f body = new Matrix4f().translation(0.0F, 0.0F, -11000.0F).mul(pose).transformPosition(new Vector3f(vertex));
        Vector3f worn = drawn(armour, vertex);
        assertEquals(body.x, worn.x, 0.002F);
        assertEquals(body.y, worn.y, 0.002F);
        assertTrue(worn.z > body.z + 0.02F, "nearer to the viewer: " + (worn.z - body.z));
    }

    @Test
    void inTheWorldThePoseIsLeftAlone() {
        Matrix4f camera = new Matrix4f().setPerspective(1.2F, 16.0F / 9.0F, 0.05F, 1000.0F);
        Matrix4f pose = new Matrix4f().translation(1.0F, 2.0F, -3.0F);
        Matrix4f armour = new Matrix4f(pose);
        ScreenLayering.armor(armour, camera);
        assertEquals(pose, armour);
    }
}
