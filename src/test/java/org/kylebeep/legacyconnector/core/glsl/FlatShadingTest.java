package org.kylebeep.legacyconnector.core.glsl;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import org.junit.jupiter.api.Test;

/** GL flat shading: every vertex of a primitive takes the colour and normal of the primitive's provoking (last) vertex. */
class FlatShadingTest {
    /** Vertices of 12 bytes: colour at 0 (4 bytes), normal at 4 (3 bytes + padding), 4 bytes of texture data at 8; vertex i's bytes all equal i. */
    private static ByteBuffer vertices(int count) {
        ByteBuffer b = ByteBuffer.allocate(count * 12);
        for (int i = 0; i < count * 12; i++) b.put(i, (byte) (i / 12));
        return b;
    }

    private static void assertVertex(ByteBuffer b, int vertex, int colourFrom, int normalFrom, String what) {
        for (int k = 0; k < 4; k++) assertEquals(colourFrom, b.get(vertex * 12 + k), what + ": colour of " + vertex);
        for (int k = 4; k < 7; k++) assertEquals(normalFrom, b.get(vertex * 12 + k), what + ": normal of " + vertex);
        assertEquals(vertex, b.get(vertex * 12 + 7), what + ": the padding stays");
        for (int k = 8; k < 12; k++) assertEquals(vertex, b.get(vertex * 12 + k), what + ": texture data stays per vertex");
    }

    @Test
    void quadsTakeTheFourthVertex() {
        ByteBuffer b = vertices(9); // two quads and a vertex of an unfinished one
        assertTrue(FlatShading.apply(b, 9, 12, 0, 4, VertexFormat.Mode.QUADS));
        for (int v = 0; v < 4; v++) assertVertex(b, v, 3, 3, "quad 0");
        for (int v = 4; v < 8; v++) assertVertex(b, v, 7, 7, "quad 1");
        assertVertex(b, 8, 8, 8, "an unfinished primitive is left alone");
    }

    @Test
    void trianglesAndLinesTakeTheirLastVertex() {
        ByteBuffer t = vertices(6);
        assertTrue(FlatShading.apply(t, 6, 12, 0, 4, VertexFormat.Mode.TRIANGLES));
        for (int v = 0; v < 3; v++) assertVertex(t, v, 2, 2, "triangle 0");
        for (int v = 3; v < 6; v++) assertVertex(t, v, 5, 5, "triangle 1");

        ByteBuffer d = vertices(4);
        assertTrue(FlatShading.apply(d, 4, 12, 0, 4, VertexFormat.Mode.DEBUG_LINES));
        assertVertex(d, 0, 1, 1, "line 0");
        assertVertex(d, 2, 3, 3, "line 1");

        // LINES: each line vertex is in the buffer twice (a, a, b, b): the second end point's copy
        ByteBuffer l = vertices(4);
        assertTrue(FlatShading.apply(l, 4, 12, 0, 4, VertexFormat.Mode.LINES));
        for (int v = 0; v < 4; v++) assertVertex(l, v, 3, 3, "segment");
    }

    /** Strips and fans become independent primitives in GL's order: same triangles, same winding, the provoking vertex last. */
    @Test
    void connectedPrimitivesAreRewrittenInGlsOrder() {
        assertEquals(VertexFormat.Mode.TRIANGLES, FlatShading.independent(VertexFormat.Mode.TRIANGLE_STRIP));
        assertEquals(VertexFormat.Mode.TRIANGLES, FlatShading.independent(VertexFormat.Mode.TRIANGLE_FAN));
        assertEquals(VertexFormat.Mode.LINES, FlatShading.independent(VertexFormat.Mode.LINE_STRIP));
        assertEquals(VertexFormat.Mode.DEBUG_LINES, FlatShading.independent(VertexFormat.Mode.DEBUG_LINE_STRIP));
        assertNull(FlatShading.independent(VertexFormat.Mode.QUADS));
        assertNull(FlatShading.order(VertexFormat.Mode.TRIANGLES, 6));

        // strip 0 1 2 3 4: (0 1 2), then (2 1 3): an odd triangle swaps its first two, keeping the winding, as GL does
        assertArrayEquals(new int[] {0, 1, 2, 2, 1, 3, 2, 3, 4}, FlatShading.order(VertexFormat.Mode.TRIANGLE_STRIP, 5));
        assertArrayEquals(new int[] {0, 1, 2, 0, 2, 3, 0, 3, 4}, FlatShading.order(VertexFormat.Mode.TRIANGLE_FAN, 5));
        // a line strip a b c is written a a b b c c: segments (a a b b) and (b b c c)
        assertArrayEquals(new int[] {0, 1, 2, 3, 2, 3, 4, 5}, FlatShading.order(VertexFormat.Mode.LINE_STRIP, 6));
        assertArrayEquals(new int[] {0, 1, 1, 2, 2, 3}, FlatShading.order(VertexFormat.Mode.DEBUG_LINE_STRIP, 4));
        assertEquals(0, FlatShading.order(VertexFormat.Mode.TRIANGLE_STRIP, 2).length, "no triangle");
    }

    /** A rewritten strip made flat: every triangle has the colour of the strip vertex that completed it. */
    @Test
    void rewrittenStripTakesEachTrianglesCompletingVertex() {
        ByteBuffer strip = vertices(5);
        int[] order = FlatShading.order(VertexFormat.Mode.TRIANGLE_STRIP, 5);
        ByteBuffer out = ByteBuffer.allocate(order.length * 12);
        for (int i = 0; i < order.length; i++) for (int k = 0; k < 12; k++) out.put(i * 12 + k, strip.get(order[i] * 12 + k));
        assertTrue(FlatShading.apply(out, order.length, 12, 0, 4, VertexFormat.Mode.TRIANGLES));
        for (int t = 0; t < 3; t++) {
            for (int v = 0; v < 3; v++) assertEquals(t + 2, out.get((t * 3 + v) * 12), "triangle " + t + " vertex " + v);
        }
    }

    @Test
    void connectedPrimitivesAndFormatsWithoutColourStayAsTheyAre() {
        for (VertexFormat.Mode mode : new VertexFormat.Mode[] {VertexFormat.Mode.TRIANGLE_STRIP, VertexFormat.Mode.TRIANGLE_FAN, VertexFormat.Mode.LINE_STRIP,
                VertexFormat.Mode.DEBUG_LINE_STRIP}) {
            ByteBuffer b = vertices(4);
            assertFalse(FlatShading.apply(b, 4, 12, 0, 4, mode), mode.name());
            for (int v = 0; v < 4; v++) assertVertex(b, v, v, v, mode.name());
        }
        ByteBuffer none = vertices(4);
        assertTrue(FlatShading.apply(none, 4, 12, -1, -1, VertexFormat.Mode.QUADS));
        for (int v = 0; v < 4; v++) assertVertex(none, v, v, v, "no colour, no normal");
        ByteBuffer colourOnly = vertices(4);
        FlatShading.apply(colourOnly, 4, 12, 0, -1, VertexFormat.Mode.QUADS);
        for (int v = 0; v < 4; v++) assertVertex(colourOnly, v, 3, v, "colour only");
    }
}
