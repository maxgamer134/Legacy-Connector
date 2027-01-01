package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.blaze3d.vertex.MeshData;

/**
 * 1.20.1's {@code BufferBuilder.DrawState} told where a mesh's vertices and indices lay in its one buffer: the vertices from 0, the indices behind them. 1.21.1
 * keeps the two apart and its draw state only counts them; the places follow from the counts.
 */
public final class DrawState1201 {
    private DrawState1201() {}

    public static int vertexBufferSize(MeshData.DrawState state) {
        return state.vertexCount() * state.format().getVertexSize();
    }

    public static int vertexBufferStart(MeshData.DrawState state) {
        return 0;
    }

    public static int vertexBufferEnd(MeshData.DrawState state) {
        return vertexBufferSize(state);
    }

    public static int indexBufferStart(MeshData.DrawState state) {
        return indexOnly(state) ? 0 : vertexBufferEnd(state);
    }

    public static int indexBufferEnd(MeshData.DrawState state) {
        return indexBufferStart(state) + (MixinTargetCompat.sequentialIndex(state) ? 0 : state.indexCount() * state.indexType().bytes);
    }

    public static int bufferSize(MeshData.DrawState state) {
        return indexBufferEnd(state);
    }

    /** A 1.20.1 buffer sorted again held indices alone; 1.21.1 answers those as a bare buffer without a draw state. */
    public static boolean indexOnly(MeshData.DrawState state) {
        return false;
    }
}
