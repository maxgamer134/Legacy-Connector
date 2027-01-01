package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Old animation code makes a matrix with GL: glPushMatrix, glLoadIdentity, turns and moves, glGetFloat, glPopMatrix. The matrix it reads holds those
 * turns and moves only, not the place of what is being drawn, onto which it is multiplied afterwards.
 */
class ReadMatrixAfterIdentityTest {
    private static final int MODELVIEW = 5888, MODELVIEW_MATRIX = 2982;

    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    private static void reads(float... columns) {
        FloatBuffer out = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
        GL11.glGetFloat(MODELVIEW_MATRIX, out);
        float[] got = new float[16];
        out.get(0, got);
        assertArrayEquals(columns, got, 1e-4F, java.util.Arrays.toString(got));
    }

    private static float[] moved(float scaleX, float scaleY, float scaleZ, float x, float y, float z) {
        return new float[] {scaleX, 0, 0, 0, 0, scaleY, 0, 0, 0, 0, scaleZ, 0, x, y, z, 1};
    }

    private static void inHand(Runnable code) {
        RenderContext.beginCapture();
        try {
            GL11.glTranslatef(10, 20, 30);
            GL11.glScalef(-2, -2, 2);
            code.run();
        } finally {
            RenderContext.endCapture();
        }
    }

    @Test
    void holdsOnlyWhatCameAfterTheIdentity() {
        inHand(() -> {
            GL11.glPushMatrix();
            GL11.glMatrixMode(MODELVIEW);
            GL11.glLoadIdentity();
            reads(moved(1, 1, 1, 0, 0, 0));
            GL11.glTranslatef(1, 2, 3);
            GL11.glScalef(4, 5, 6);
            reads(moved(4, 5, 6, 1, 2, 3));
            GL11.glPopMatrix();
            reads(moved(-2, -2, 2, 10, 20, 30));
        });
    }

    @Test
    void holdsItInMatricesPushedOnTop() {
        inHand(() -> {
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glTranslatef(1, 2, 3);
            GL11.glPushMatrix();
            GL11.glTranslatef(1, 1, 1);
            reads(moved(1, 1, 1, 2, 3, 4));
            GL11.glPopMatrix();
            reads(moved(1, 1, 1, 1, 2, 3));
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            reads(moved(-2, -2, 2, 10, 20, 30));
            GL11.glPopMatrix();
        });
    }

    @Test
    void anInnerIdentityEndsWithItsMatrix() {
        inHand(() -> {
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glTranslatef(1, 2, 3);
            GL11.glPushMatrix();
            GL11.glLoadIdentity();
            GL11.glTranslatef(7, 8, 9);
            reads(moved(1, 1, 1, 7, 8, 9));
            GL11.glPopMatrix();
            reads(moved(1, 1, 1, 1, 2, 3));
            GL11.glPopMatrix();
            reads(moved(-2, -2, 2, 10, 20, 30));
        });
    }

    @Test
    void theIdentityOfAnotherMatrixChangesNothing() {
        inHand(() -> {
            GL11.glMatrixMode(5890);
            GL11.glLoadIdentity();
            GL11.glMatrixMode(MODELVIEW);
            reads(moved(-2, -2, 2, 10, 20, 30));
        });
    }

    @Test
    void oneFrameDoesNotReadTheIdentityOfAnother() {
        inHand(GL11::glLoadIdentity);
        inHand(() -> reads(moved(-2, -2, 2, 10, 20, 30)));
    }
}
