package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.junit.jupiter.api.Test;

/** Where 1.20.1's draw state said a mesh's vertices and indices were: {@code BufferBuilder$DrawState}, four vertices of 32 bytes and six short indices. */
class DrawState1201Test {
    private static MeshData.DrawState quad() {
        return new MeshData.DrawState(DefaultVertexFormat.BLOCK, 4, 6, VertexFormat.Mode.QUADS, VertexFormat.IndexType.SHORT);
    }

    @Test
    void theVerticesComeFirstAndOnlySortedQuadsHaveIndicesBehindThem() {
        MeshData.DrawState state = quad();
        assertEquals(128, DrawState1201.vertexBufferSize(state));
        assertEquals(0, DrawState1201.vertexBufferStart(state));
        assertEquals(128, DrawState1201.vertexBufferEnd(state));
        assertEquals(128, DrawState1201.indexBufferStart(state));
        assertEquals(128, DrawState1201.indexBufferEnd(state));
        assertEquals(128, DrawState1201.bufferSize(state));
        assertFalse(DrawState1201.indexOnly(state));
        MixinTargetCompat.markSortedIndices(state);
        assertEquals(128, DrawState1201.indexBufferStart(state));
        assertEquals(140, DrawState1201.indexBufferEnd(state));
        assertEquals(140, DrawState1201.bufferSize(state));
    }
}
