package org.kylebeep.legacyconnector.v1_19_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** Which windows stood in the game's own matrix, and why the order matters: numbers of Silent Gear 1.13.2's crafting station at 426 by 240. */
class WindowMatrix1192Test {
    @Test
    void windowsStoodInTheGamesMatrixUpTo1193() {
        for (String v : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.1", "1.16.5", "1.17.1", "1.18", "1.18.2", "1.19", "1.19.2", "1.19.3"}) {
            assertTrue(WindowMatrix1192.inGameMatrix(v), v);
        }
        for (String v : new String[] {"1.19.4", "1.20.1", "1.21.1", "1.12.2", "1.7.10", "b1.7.3", "", "1.", null}) assertFalse(WindowMatrix1192.inGameMatrix(v), v);
        assertFalse(WindowMatrix1192.old(net.minecraft.client.gui.screens.inventory.ContainerScreen.class), "the game's own window");
    }

    @Test
    void aScaleInTheLabelsStaysInsideTheWindow() {
        Matrix4f place = new Matrix4f().translation(85.0F, 37.0F, 0.0F);
        Matrix4f scale = new Matrix4f().scaling(0.8F, 0.8F, 1.0F);
        Vector3f text = new Vector3f(174.0F / 0.8F, 6.0F / 0.8F, 0.0F);
        // the shader multiplies the game's matrix with the vertex the stack has already moved
        assertEquals(new Vector3f(85.0F + 174.0F, 37.0F + 6.0F, 0.0F), rounded(new Matrix4f(place).mul(scale).transformPosition(new Vector3f(text))));
        assertEquals(new Vector3f(242.0F, 36.0F, 0.0F), rounded(new Matrix4f(scale).mul(place).transformPosition(new Vector3f(text))), "17 to the left, 7 up");
    }

    private static Vector3f rounded(Vector3f v) {
        return new Vector3f(Math.round(v.x), Math.round(v.y), Math.round(v.z));
    }
}
