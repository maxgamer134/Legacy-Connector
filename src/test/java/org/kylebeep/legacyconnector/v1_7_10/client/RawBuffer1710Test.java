package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator;
import org.junit.jupiter.api.Test;

/** 1.7.10's raw buffer: its size as the game grew it, and vertices a mod's own Tessellator writes into it. */
class RawBuffer1710Test {
    /** What GTNHLib's Tessellator does before each vertex, by the game's fields. */
    private static void ensure(Tessellator t) {
        if (Tessellator.mcc$get$rawBufferIndex(t) < Tessellator.mcc$get$rawBufferSize(t) - 32) return;
        if (Tessellator.mcc$get$rawBufferSize(t) == 0) {
            Tessellator.mcc$set$rawBufferSize(t, 65536);
            Tessellator.mcc$set$rawBuffer(t, new int[65536]);
        } else {
            Tessellator.mcc$set$rawBufferSize(t, Tessellator.mcc$get$rawBufferSize(t) * 2);
            Tessellator.mcc$set$rawBuffer(t, Arrays.copyOf(Tessellator.mcc$get$rawBuffer(t), Tessellator.mcc$get$rawBufferSize(t)));
        }
    }

    private static void own(Tessellator t, float x, int abgr) {
        ensure(t);
        int at = Tessellator.mcc$get$rawBufferIndex(t);
        Tessellator.mcc$get$rawBuffer(t)[at] = Float.floatToRawIntBits(x);
        Tessellator.mcc$get$rawBuffer(t)[at + 1] = Float.floatToRawIntBits(2F);
        Tessellator.mcc$get$rawBuffer(t)[at + 3] = Float.floatToRawIntBits(0.5F);
        Tessellator.mcc$get$rawBuffer(t)[at + 5] = abgr;
        Tessellator.mcc$get$rawBuffer(t)[at + 6] = 127 << 8;
        Tessellator.mcc$get$rawBuffer(t)[at + 7] = 240;
        t.hasColor = t.hasNormals = t.hasBrightness = t.hasTexture = true;
        Tessellator.mcc$set$rawBufferIndex(t, at + 8);
        t.vertexCount++;
    }

    @Test
    void theSizeGrowsAsTheGamesDid() {
        var t = new Tessellator();
        assertEquals(0, Tessellator.mcc$get$rawBufferSize(t));
        t.startDrawingQuads();
        assertEquals(0, Tessellator.mcc$get$rawBufferSize(t));
        t.addVertex(0, 0, 0);
        assertEquals(65536, Tessellator.mcc$get$rawBufferSize(t));
        assertEquals(65536, Tessellator.mcc$get$rawBuffer(t).length);
        for (int i = 1; i < 8188; i++) t.addVertex(i, 0, 0);
        assertEquals(65536, Tessellator.mcc$get$rawBufferSize(t), "8188 vertices leave the 32 free the game kept");
        t.addVertex(1, 0, 0);
        assertEquals(131072, Tessellator.mcc$get$rawBufferSize(t));
    }

    @Test
    void verticesAModWritesItselfAreInTheDraw() {
        var t = new Tessellator();
        t.startDrawingQuads();
        for (int i = 0; i < 4; i++) own(t, i, 0xFF0000FF);
        assertEquals(32, Tessellator.mcc$get$rawBufferIndex(t));
        t.isDrawing = true;
        var drawn = t.mcc$take().vertices();
        assertEquals(4, drawn.size());
        double[] v = drawn.get(3);
        assertEquals(3, v[0]);
        assertEquals(2, v[1]);
        assertEquals(0.5, v[3]);
        boolean little = java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN;
        if (little) assertEquals(0xFFFF0000L, (long) v[5]);
        assertEquals(240, v[6]);
        assertEquals(0x1000000 | 127 << 8, (int) v[9]);
    }

    @Test
    void bothWaysMixInOneDraw() {
        var t = new Tessellator();
        t.startDrawingQuads();
        t.addVertex(7, 0, 0);
        own(t, 1, -1);
        t.addVertex(8, 0, 0);
        Tessellator.mcc$get$rawBuffer(t)[0] = Float.floatToRawIntBits(9F);
        own(t, 2, -1);
        var drawn = t.mcc$take().vertices();
        assertEquals("9.0 1.0 8.0 2.0", drawn.get(0)[0] + " " + drawn.get(1)[0] + " " + drawn.get(2)[0] + " " + drawn.get(3)[0]);
    }

    @Test
    void anIndexSetBackDropsVerticesAndTheNextOnesTakeTheirPlace() {
        var t = new Tessellator();
        t.startDrawingQuads();
        for (int i = 0; i < 4; i++) t.addVertex(i, 0, 0);
        assertTrue(Tessellator.mcc$get$rawBuffer(t).length >= 32);
        Tessellator.mcc$set$rawBufferIndex(t, 16);
        t.addVertex(5, 0, 0);
        assertEquals(5F, Float.intBitsToFloat(Tessellator.mcc$get$rawBuffer(t)[16]));
        var drawn = t.mcc$take().vertices();
        assertEquals(3, drawn.size());
        assertEquals(5, drawn.get(2)[0]);
    }
}
