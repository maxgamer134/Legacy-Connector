package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** What is drawn with GL lighting off has its full colour under each pair of lights the game sets ({@code Lighting}). */
class UnlitNormalTest {
    private static Vector3f v(float x, float y, float z) {
        return new Vector3f(x, y, z).normalize();
    }

    private static void full(Vector3f a, Vector3f b) {
        float[] n = UnlitNormal.of(a, b);
        assertEquals(1.0F, UnlitNormal.light(new Vector3f(n[0], n[1], n[2]), a, b), 2e-3);
        assertEquals(1.0F, new Vector3f(n[0], n[1], n[2]).length(), 1e-4);
    }

    @Test
    void straightUpStaysInTheLevel() {
        assertSame(UnlitNormal.UP, UnlitNormal.of(v(0.2F, 1.0F, -0.7F), v(-0.2F, 1.0F, 0.7F)));
    }

    @Test
    void theFigureInTheInventoryIsFullyLit() {
        Vector3f a = v(0.2F, -1.0F, 1.0F), b = v(-0.2F, -1.0F, 0.0F);
        assertEquals(0.4F, UnlitNormal.light(new Vector3f(0, 1, 0), a, b), 1e-6); // what it was
        full(a, b);
    }

    @Test
    void oppositeLightsOfTheNether() {
        full(v(0.2F, 1.0F, -0.7F), v(-0.2F, -1.0F, 0.7F));
    }

    @Test
    void theAnswerFollowsTheLights() {
        full(v(0.2F, -1.0F, 1.0F), v(-0.2F, -1.0F, 0.0F));
        assertSame(UnlitNormal.UP, UnlitNormal.of(v(0.2F, 1.0F, -0.7F), v(-0.2F, 1.0F, 0.7F)));
    }

    /** A list keeps "straight up" and is drawn turned: what was drawn with lighting off stays full, what was lit follows the turn. */
    @Test
    void aTurnedListKeepsItsUnlitPartsFull() {
        Vector3f[] level = {v(0.2F, 1.0F, -0.7F), v(-0.2F, 1.0F, 0.7F)};
        Vector3f up = new Vector3f(UnlitNormal.UP[0], UnlitNormal.UP[1], UnlitNormal.UP[2]);
        for (int x = 0; x < 360; x += 30) {
            for (int z = 0; z < 360; z += 30) {
                org.joml.Matrix3f turn = new org.joml.Matrix3f().rotateXYZ((float) Math.toRadians(x), 0.3F, (float) Math.toRadians(z));
                Vector3f[] unlit = BakedLists.lights(true, level, turn), lit = BakedLists.lights(false, level, turn);
                assertEquals(1.0F, UnlitNormal.light(up, unlit[0], unlit[1]), 1e-6);
                Vector3f turned = turn.transform(new Vector3f(up));
                assertEquals(UnlitNormal.light(turned, level[0], level[1]), UnlitNormal.light(up, lit[0], lit[1]), 1e-5);
            }
        }
    }
}
