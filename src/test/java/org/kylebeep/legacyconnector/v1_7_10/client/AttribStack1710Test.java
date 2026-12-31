package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** What {@code glPopAttrib} brings back (the list of the glPushAttrib reference page of OpenGL 2.1). */
class AttribStack1710Test {
    private static final int CURRENT = 0x1, PIXEL_MODE = 0x20, ENABLE = 0x2000, EVAL = 0x10000;

    @AfterEach
    void reset() {
        PixelTransfer.reset();
        RenderContext.immediate().cancel();
    }

    @Test
    void thePixelTransferComesBack() {
        int[] names = {GL11.GL_RED_SCALE, GL11.GL_ALPHA_BIAS, GL11.GL_DEPTH_SCALE, GL11.GL_INDEX_SHIFT, GL11.GL_INDEX_OFFSET, GL11.GL_MAP_COLOR, GL11.GL_MAP_STENCIL};
        GL11.glPixelTransferf(GL11.GL_GREEN_BIAS, 0.5F);
        RenderContext.pushAttrib(PIXEL_MODE);
        float[] was = new float[names.length];
        for (int i = 0; i < names.length; i++) {
            was[i] = PixelTransfer.get(names[i]);
            GL11.glPixelTransferf(names[i], 3);
        }
        GL11.glPixelTransferf(GL11.GL_GREEN_BIAS, 0);
        RenderContext.popAttrib();
        for (int i = 0; i < names.length; i++) assertEquals(was[i], PixelTransfer.get(names[i]), "name " + names[i]);
        assertEquals(0.5F, PixelTransfer.get(GL11.GL_GREEN_BIAS));

        PixelTransfer.reset();
        RenderContext.pushAttrib(PIXEL_MODE);
        GL11.glPixelTransferf(GL11.GL_RED_SCALE, 2);
        RenderContext.popAttrib();
        assertFalse(PixelTransfer.active(), "uploads after the pop are untouched");

        RenderContext.pushAttrib(ENABLE);
        GL11.glPixelTransferf(GL11.GL_RED_SCALE, 2);
        RenderContext.popAttrib();
        assertEquals(2, PixelTransfer.get(GL11.GL_RED_SCALE), "not saved by another bit");
    }

    /** GL_TEXTURE_BIT saves the bound texture, one bound by its number too. */
    @Test
    void theTextureBoundByItsNumberComesBack() throws ReflectiveOperationException {
        var thread = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
        thread.setAccessible(true);
        Object before = thread.get(null);
        int bound = RenderContext.mcc$boundById();
        thread.set(null, Thread.currentThread());
        try {
            RenderContext.mcc$boundById(5);
            RenderContext.pushAttrib(0x40000);
            RenderContext.mcc$boundById(7);
            RenderContext.popAttrib();
            assertEquals(5, RenderContext.mcc$boundById());
            RenderContext.mcc$boundById(-1); // bound by name
            RenderContext.pushAttrib(0x40000);
            RenderContext.mcc$boundById(7);
            RenderContext.popAttrib();
            assertEquals(-1, RenderContext.mcc$boundById());
            RenderContext.pushAttrib(PIXEL_MODE);
            RenderContext.mcc$boundById(7);
            RenderContext.popAttrib();
            assertEquals(7, RenderContext.mcc$boundById(), "not saved by another bit");
        } finally {
            RenderContext.mcc$boundById(bound);
            thread.set(null, before);
        }
    }

    @Test
    void thePolygonModeComesBack() {
        try {
            for (int mask : new int[] {0x8, 0xFFFFF}) { // GL_POLYGON_BIT, GL_ALL_ATTRIB_BITS
                RenderContext.pushAttrib(mask);
                GL11.glPolygonMode(1032, GL11.GL_LINE);
                assertEquals(GL11.GL_LINE, GL11.glGetInteger(GL11.GL_POLYGON_MODE));
                RenderContext.popAttrib();
                assertEquals(GL11.GL_FILL, GL11.glGetInteger(GL11.GL_POLYGON_MODE), "mask " + mask);
                GL11.glPolygonMode(1032, GL11.GL_LINE);
                RenderContext.pushAttrib(mask);
                GL11.glPolygonMode(1032, GL11.GL_FILL);
                RenderContext.popAttrib();
                assertEquals(GL11.GL_LINE, GL11.glGetInteger(GL11.GL_POLYGON_MODE), "mask " + mask);
                GL11.glPolygonMode(1032, GL11.GL_FILL);
            }
            RenderContext.pushAttrib(ENABLE);
            GL11.glPolygonMode(1032, GL11.GL_POINT);
            RenderContext.popAttrib();
            assertEquals(GL11.GL_POINT, GL11.glGetInteger(GL11.GL_POLYGON_MODE), "not saved by another bit");
        } finally {
            GL11.glPolygonMode(1032, GL11.GL_FILL);
        }
    }

    @Test
    void theBackFacesHaveAPolygonModeOfTheirOwn() {
        RenderContext.State s = RenderContext.state();
        boolean cull = s.cull;
        int face = s.cullFace;
        try {
            GL11.glPolygonMode(1029, GL11.GL_LINE); // GL_BACK
            s.cull = true;
            s.cullFace = 1029;
            assertEquals(GL11.GL_FILL, RenderContext.polygonMode(s), "the front faces are seen");
            s.cullFace = 1028; // GL_FRONT
            assertEquals(GL11.GL_LINE, RenderContext.polygonMode(s), "the back faces are seen");
        } finally {
            s.cull = cull;
            s.cullFace = face;
            GL11.glPolygonMode(1032, GL11.GL_FILL);
        }
    }

    private static double curveAt(int gridPoint) {
        RenderContext.immediate().begin(GL11.GL_POINTS);
        GL11.glEvalPoint1(gridPoint);
        double x = RenderContext.immediate().mcc$vertices().get(0)[0];
        RenderContext.immediate().cancel();
        return x;
    }

    @Test
    void theEvaluatorsComeBack() {
        int[] caps = {GL11.GL_MAP1_VERTEX_3, GL11.GL_MAP2_NORMAL, GL11.GL_AUTO_NORMAL};
        GL11.glMap1f(GL11.GL_MAP1_VERTEX_3, 0, 1, 3, 2, java.nio.FloatBuffer.wrap(new float[] {0, 0, 0, 8, 0, 0}));
        try {
            for (int mask : new int[] {EVAL, ENABLE}) {
                Evaluators.enable(GL11.GL_MAP1_VERTEX_3, true);
                GL11.glMapGrid1f(4, 0, 1);
                RenderContext.pushAttrib(mask);
                Evaluators.enable(GL11.GL_MAP1_VERTEX_3, false);
                Evaluators.enable(GL11.GL_MAP2_NORMAL, true);
                Evaluators.enable(GL11.GL_AUTO_NORMAL, true);
                GL11.glMapGrid1f(2, 0, 1);
                RenderContext.popAttrib();
                for (int cap : caps) assertEquals(cap == GL11.GL_MAP1_VERTEX_3, Evaluators.enabled(cap), "mask " + mask + " switch " + cap);
                assertEquals(mask == EVAL ? 2 : 4, curveAt(1), 1e-6, "the grid belongs to GL_EVAL_BIT alone");
            }
        } finally {
            for (int cap : caps) Evaluators.enable(cap, false);
            GL11.glMapGrid1f(1, 0, 1);
        }
    }

    @Test
    void theCurrentFogCoordinateAndEdgeFlagComeBack() {
        RenderContext.mcc$fogCoord(3);
        GL11.glEdgeFlag(false);
        try {
            RenderContext.pushAttrib(CURRENT);
            RenderContext.mcc$fogCoord(7);
            GL11.glEdgeFlag(true);
            RenderContext.popAttrib();
            assertEquals(3, RenderContext.state().fogAt);
            RenderContext.immediate().begin(GL11.GL_POINTS);
            GL11.glVertex3f(0, 0, 0);
            assertEquals(1, RenderContext.immediate().mcc$vertices().get(0)[LegacyVertices.NO_EDGE]);
        } finally {
            GL11.glEdgeFlag(true);
            RenderContext.mcc$fogCoord(0);
        }
    }
}
