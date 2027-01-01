package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.systems.RenderSystem;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.joml.Matrix4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A renderer that sets a projection of its own between glPushMatrix and glPopMatrix (#397): the camera is still in the model-view that comes back. */
class ProjectionInsidePush1710Test {
    private static final int MODELVIEW = 5888;
    private static final int PROJECTION = 5889;
    private Thread before;
    private Matrix4f saved;

    private static java.lang.reflect.Field renderThread() throws ReflectiveOperationException {
        var f = RenderSystem.class.getDeclaredField("renderThread");
        f.setAccessible(true);
        return f;
    }

    @BeforeEach
    void camera() throws ReflectiveOperationException {
        before = (Thread) renderThread().get(null);
        renderThread().set(null, Thread.currentThread());
        saved = new Matrix4f(RenderSystem.getProjectionMatrix());
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().rotateX(0.4F).rotateY(2.5F);
        RenderSystem.applyModelViewMatrix();
        RenderContext.beginCapture();
    }

    @AfterEach
    void restore() throws ReflectiveOperationException {
        gameProjection();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        renderThread().set(null, before); // first: a frame that ends on the render thread sets the depth test, and there is no window here
        RenderContext.endCapture();
    }

    /** The legacy pose without the camera: what is drawn with the game's model-view lands there. */
    private static Matrix4f place() {
        return RenderContext.modernPose();
    }

    private static void ownProjection() {
        GL11.glMatrixMode(PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(-1, 1, -1, 1, 0.5, 40);
        GL11.glMatrixMode(MODELVIEW);
    }

    /** The game's own projection again, as the frame's end does it. */
    private void gameProjection() {
        GL11.glMatrixMode(PROJECTION);
        RenderContext.loadMatrix(saved);
        GL11.glPushMatrix();
        GL11.glPopMatrix();
        GL11.glMatrixMode(MODELVIEW);
    }

    private static void same(Matrix4f expected, Matrix4f actual) {
        assertTrue(expected.equals(actual, 1.0E-4F), () -> "expected\n" + expected + "but was\n" + actual);
    }

    @Test
    void thePopBringsTheCameraBack() {
        GL11.glPushMatrix();
        GL11.glTranslatef(1, 2, -3);
        var outside = place();
        GL11.glPushMatrix();
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        ownProjection();
        GL11.glTranslatef(0, 0, -7);
        GL11.glPopMatrix();
        same(outside, place());
        GL11.glPopMatrix();
        same(outside, place());
        GL11.glTranslatef(5, 0, 0);
        same(new Matrix4f(outside).translate(5, 0, 0), place());
        gameProjection();
        same(new Matrix4f(outside).translate(5, 0, 0), place());
        GL11.glPopMatrix();
    }

    @Test
    void aProjectionPoppedInTimeChangesNothing() {
        GL11.glPushMatrix();
        GL11.glTranslatef(1, 2, -3);
        var outside = place();
        GL11.glMatrixMode(PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glMatrixMode(MODELVIEW);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        GL11.glPopMatrix();
        same(outside, place());
        GL11.glMatrixMode(PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(MODELVIEW);
        same(outside, place());
        GL11.glPopMatrix();
    }

    /** setupOverlayRendering in the world: the screen's own view until both matrices are popped, as a mod that draws a panel over the world has it. */
    @Test
    void theScreensViewOverTheWorld() {
        GL11.glPushMatrix();
        GL11.glTranslatef(1, 2, -3);
        var outside = place();
        GL11.glMatrixMode(PROJECTION);
        GL11.glPushMatrix();
        GL11.glMatrixMode(MODELVIEW);
        GL11.glPushMatrix();
        assertTrue(RenderContext.overlayInWorld(RenderContext.st(), 400, 200));
        var corner = new org.joml.Vector4f(0, 0, 0, 1).mul(new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix())
                .mul(RenderContext.pose().last().pose()));
        assertTrue(corner.equals(new org.joml.Vector4f(-1, 1, 0, 1), 1.0E-4F), () -> "the upper left corner: " + corner);
        GL11.glMatrixMode(PROJECTION);
        GL11.glPopMatrix();
        GL11.glMatrixMode(MODELVIEW);
        GL11.glPopMatrix();
        same(outside, place());
        same(saved, RenderSystem.getProjectionMatrix());
        GL11.glPopMatrix();
    }
}
