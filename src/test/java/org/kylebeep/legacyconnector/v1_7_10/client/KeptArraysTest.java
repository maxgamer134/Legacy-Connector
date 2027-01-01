package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.FloatBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Which array draws are kept, and what ends their copies. The copies themselves need a client. */
class KeptArraysTest {
    private static final int TRIANGLES = 4, FLOAT = 5126, UINT = 5125, ARRAYS = ClientArrays.GL_ARRAY_BUFFER, ELEMENTS = ClientArrays.GL_ELEMENT_ARRAY_BUFFER;
    private int vertices, colours, indices;

    @BeforeEach
    void buffers() {
        vertices = filled(ARRAYS, 900);
        ClientArrays.setPointer(ClientArrays.VERTEX_ARRAY, 3, FLOAT, 0, 0L);
        ClientArrays.enable(ClientArrays.VERTEX_ARRAY, true);
        colours = filled(ARRAYS, 1200);
        ClientArrays.setPointer(ClientArrays.COLOR_ARRAY, 4, FLOAT, 0, 0L);
        ClientArrays.enable(ClientArrays.COLOR_ARRAY, true);
        indices = filled(ELEMENTS, 300);
    }

    @AfterEach
    void delete() {
        ClientArrays.enable(ClientArrays.VERTEX_ARRAY, false);
        ClientArrays.enable(ClientArrays.COLOR_ARRAY, false);
        for (int id : new int[] {vertices, colours, indices}) ClientArrays.deleteBuffer(id);
        KeptArrays.kept(new KeptArrays.Call(TRIANGLES, 0, 0, 0, 0, 0, null, null, null, null, null), 0); // looks at what was deleted
    }

    private static int filled(int target, int floats) {
        int id = ClientArrays.genBuffer();
        ClientArrays.bind(target, id);
        ClientArrays.data(target, id, FloatBuffer.allocate(floats));
        return id;
    }

    private static KeptArrays.Call call() {
        return ClientArrays.call(TRIANGLES, 0, 300, 0, 0, 0);
    }

    @Test
    void theSameDrawIsFoundAgain() {
        assertEquals(call(), call());
        assertSame(KeptArrays.kept(call(), 1), KeptArrays.kept(call(), 2));
        assertNotEquals(call(), ClientArrays.call(TRIANGLES, 3, 297, 0, 0, 0));
        KeptArrays.Call before = call();
        ClientArrays.enable(ClientArrays.COLOR_ARRAY, false);
        assertNotEquals(before, call());
    }

    @Test
    void smallDrawsLinesAndClientMemoryAreWrittenOut() {
        assertNull(ClientArrays.call(TRIANGLES, 0, KeptArrays.MIN_CORNERS - 1, 0, 0, 0));
        assertNull(ClientArrays.call(0, 0, 300, 0, 0, 0), "points");
        assertNull(ClientArrays.call(3, 0, 300, 0, 0, 0), "lines");
        ClientArrays.setPointer(ClientArrays.COLOR_ARRAY, 4, FLOAT, 0, FloatBuffer.allocate(1200));
        assertNull(call());
        ClientArrays.enable(ClientArrays.COLOR_ARRAY, false);
        assertNotNull(call(), "an array that is off is not read");
    }

    @Test
    void filledAgainOrMappedEndsTheCopies() {
        KeptArrays.Kept kept = KeptArrays.kept(call(), 1);
        assertFalse(kept.changed);
        ClientArrays.data(ARRAYS, colours, FloatBuffer.allocate(1200)); // the last one bound
        assertTrue(KeptArrays.kept(call(), 2).changed);
        kept.changed = false;
        ClientArrays.bind(ARRAYS, vertices);
        ClientArrays.boundData(ARRAYS); // what glMapBuffer and glBufferSubData write to
        assertTrue(KeptArrays.kept(call(), 3).changed);
        kept.changed = false;
        ClientArrays.dataSize(ARRAYS, 3600);
        assertTrue(KeptArrays.kept(call(), 4).changed);
    }

    /** {@code glGetBufferSubData} and {@code glGetBufferParameteri} change nothing. */
    @Test
    void lookingAtABufferKeepsTheCopies() {
        KeptArrays.Kept kept = KeptArrays.kept(call(), 1);
        kept.changed = false;
        ClientArrays.bind(ARRAYS, vertices);
        assertTrue(ClientArrays.read(ARRAYS, 0, FloatBuffer.allocate(30)));
        assertEquals(3600, legacyconnector.v1_7_10.org.lwjgl.opengl.GL15.glGetBufferParameteri(ARRAYS, 0x8764));
        assertFalse(KeptArrays.kept(call(), 2).changed);
        ClientArrays.write(ARRAYS, 0, FloatBuffer.allocate(3));
        assertTrue(KeptArrays.kept(call(), 3).changed);
    }

    @Test
    void otherCurrentTextureCoordinatesEndTheCopies() {
        KeptArrays.Kept kept = KeptArrays.kept(call(), 1);
        kept.at(0.25, 0.5, 1);
        assertTrue(kept.changed);
        kept.changed = false;
        kept.at(0.25, 0.5, 1);
        assertFalse(kept.changed);
        kept.at(0.25, 0.75, 1);
        assertTrue(kept.changed);
        kept.changed = false;
        kept.at(0.25, 0.75, 2);
        assertTrue(kept.changed, "glTexCoord4 with another q");
    }

    /** Arrays a draw reads and a call does not name: kept, their next contents were never seen. */
    @Test
    void edgeFogAndSecondaryColourArraysAreWrittenOut() {
        for (int array : new int[] {ClientArrays.EDGE_FLAG_ARRAY, ClientArrays.FOG_COORD_ARRAY, ClientArrays.SECONDARY_COLOR_ARRAY}) {
            assertNotNull(call());
            ClientArrays.enable(array, true);
            try {
                assertNull(call(), "array " + Integer.toHexString(array));
            } finally {
                ClientArrays.enable(array, false);
            }
        }
        assertNotNull(call());
    }

    @Test
    void theBoxOfACallHoldsItsOwnCornersOnly() {
        float[] corners = new float[900];
        for (int i = 0; i < 300; i++) {
            corners[i * 3] = i;
            corners[i * 3 + 1] = -i;
            corners[i * 3 + 2] = 2;
        }
        ClientArrays.bind(ARRAYS, vertices);
        ClientArrays.data(ARRAYS, vertices, FloatBuffer.wrap(corners));
        assertArrayEquals(new float[] {0, -299, 2, 299, 0, 2}, ClientArrays.box(call()));
        assertArrayEquals(new float[] {30, -119, 2, 119, -30, 2}, ClientArrays.box(ClientArrays.call(TRIANGLES, 30, 90, 0, 0, 0)));
    }

    @Test
    void otherIndicesEndTheCopiesOfADrawWithIndices() {
        KeptArrays.Call indexed = ClientArrays.call(TRIANGLES, 0, 300, indices, UINT, 0);
        KeptArrays.Kept kept = KeptArrays.kept(indexed, 1);
        KeptArrays.Kept plain = KeptArrays.kept(call(), 1);
        ClientArrays.data(ELEMENTS, indices, FloatBuffer.allocate(300));
        assertTrue(KeptArrays.kept(indexed, 2).changed);
        assertSame(kept, KeptArrays.kept(indexed, 2));
        assertFalse(plain.changed);
    }

    @Test
    void aDeletedBufferTakesItsCallsAlong() {
        KeptArrays.Call call = call();
        KeptArrays.Kept kept = KeptArrays.kept(call, 1);
        int before = KeptArrays.calls();
        ClientArrays.deleteBuffer(colours);
        assertNotSame(kept, KeptArrays.kept(call, 2));
        assertEquals(before, KeptArrays.calls());
    }

    @Test
    void callsNoLongerDrawnMakeRoom() {
        int had = KeptArrays.calls();
        for (int i = had; i < KeptArrays.MAX_CALLS; i++) assertNotNull(KeptArrays.kept(ClientArrays.call(TRIANGLES, i, 300, 0, 0, 0), 10));
        KeptArrays.Call another = ClientArrays.call(TRIANGLES, 100000, 300, 0, 0, 0);
        assertNull(KeptArrays.kept(another, 11), "all of them were drawn lately");
        assertNotNull(KeptArrays.kept(another, 11 + KeptArrays.UNUSED_FRAMES));
        assertTrue(KeptArrays.calls() < KeptArrays.MAX_CALLS / 2);
    }
}
