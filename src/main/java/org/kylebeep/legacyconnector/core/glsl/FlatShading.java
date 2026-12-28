package org.kylebeep.legacyconnector.core.glsl;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.ByteBuffer;
import org.lwjgl.system.MemoryUtil;

/**
 * GL 1.x flat shading ({@code glShadeModel(GL_FLAT)}): every fragment of a primitive took the colour GL computed for the primitive's provoking
 * vertex, its last one (the fourth of a quad, the third of a triangle, the second of a line; in a strip or fan the vertex that completes the
 * primitive). The core profile only has {@code flat} varyings, and 1.21.1 draws a quad as the triangles (0, 1, 2) and (2, 3, 0), whose provoking
 * vertices are 2 and 0, never 3. So a flat-shaded draw is made before upload: the provoking vertex's colour and normal are copied to the other
 * vertices of its primitive. Lit or not, interpolated or not, every fragment then gets the provoking vertex's colour, whichever shader draws it (an
 * Iris shader pack's included). Texture, lightmap and overlay coordinates stay per vertex, as GL interpolated them under flat shading too.
 *
 * <p>Connected primitives (triangle strips and fans, line strips) share vertices between primitives that need different colours, so their mesh is
 * first rewritten as independent primitives (triangles, lines) in GL's order: the same triangles with the same winding and the provoking vertex
 * last.
 */
public final class FlatShading {
    private FlatShading() {}

    /** Set by a legacy render state around its draw (render thread); the next upload is made flat. */
    private static boolean armed;
    /** Holds rewritten strips and fans until their upload (render thread; each result is freed by the upload). */
    private static ByteBufferBuilder expanded;

    /** {@code glShadeModel} of the draw about to be made: true flat, false smooth (the default). Render thread only. */
    public static void arm(boolean flat) {
        armed = flat;
    }

    public static boolean armed() {
        return armed;
    }

    /**
     * The mesh to upload when a legacy state armed flat shading (render thread, before the upload): {@code mesh} made flat in place, or for a
     * connected mode a new mesh of independent primitives made flat ({@code mesh} is then closed, as its upload would have done).
     */
    public static MeshData prepare(MeshData mesh) {
        if (!armed || mesh == null) return mesh;
        MeshData.DrawState state = mesh.drawState();
        VertexFormat format = state.format();
        int color = offset(format, VertexFormatElement.COLOR), normal = offset(format, VertexFormatElement.NORMAL);
        if (color < 0 && normal < 0) return mesh;
        MeshData flat = mesh;
        VertexFormat.Mode mode = state.mode();
        VertexFormat.Mode independent = independent(mode);
        if (independent != null) {
            int[] order = order(mode, state.vertexCount());
            if (order == null || order.length == 0 || mesh.indexBuffer() != null) return mesh;
            flat = copy(mesh.vertexBuffer(), format, order, independent);
            if (flat == null) return mesh;
            mesh.close();
            mode = independent;
        }
        apply(flat.vertexBuffer(), flat.drawState().vertexCount(), format.getVertexSize(), color, normal, mode);
        return flat;
    }

    private static MeshData copy(ByteBuffer from, VertexFormat format, int[] order, VertexFormat.Mode mode) {
        int stride = format.getVertexSize();
        if (expanded == null) expanded = new ByteBufferBuilder(order.length * stride);
        long to = expanded.reserve(order.length * stride);
        long base = MemoryUtil.memAddress(from);
        for (int i = 0; i < order.length; i++) MemoryUtil.memCopy(base + (long) order[i] * stride, to + (long) i * stride, stride);
        ByteBufferBuilder.Result result = expanded.build();
        if (result == null) return null;
        int n = order.length;
        return new MeshData(result, new MeshData.DrawState(format, n, mode.indexCount(n), mode, VertexFormat.IndexType.least(n)));
    }

    private static int offset(VertexFormat format, VertexFormatElement element) {
        return format.contains(element) ? format.getOffset(element) : -1;
    }

    /** Vertices per primitive and the provoking vertex's index in it, or null for modes whose primitives share vertices. */
    static int[] layout(VertexFormat.Mode mode) {
        return switch (mode) {
            // LINES: BufferBuilder writes each line vertex twice (the line shader widens the segment), so a segment is a, a, b, b
            case QUADS, LINES -> new int[] {4, 3};
            case TRIANGLES -> new int[] {3, 2};
            case DEBUG_LINES -> new int[] {2, 1};
            case LINE_STRIP, DEBUG_LINE_STRIP, TRIANGLE_STRIP, TRIANGLE_FAN -> null;
        };
    }

    /** The mode of independent primitives a connected mode is rewritten into, or null for a mode that is not connected. */
    static VertexFormat.Mode independent(VertexFormat.Mode mode) {
        return switch (mode) {
            case TRIANGLE_STRIP, TRIANGLE_FAN -> VertexFormat.Mode.TRIANGLES;
            case LINE_STRIP -> VertexFormat.Mode.LINES;
            case DEBUG_LINE_STRIP -> VertexFormat.Mode.DEBUG_LINES;
            default -> null;
        };
    }

    /**
     * For a connected mode, the source vertex of each vertex of the independent primitives it is rewritten into (see {@link #independent}), in GL's
     * order: strip triangle {@code i} is (i, i + 1, i + 2), its first two swapped for odd {@code i} (GL's winding); fan triangle {@code i} is
     * (0, i, i + 1); line strip segment {@code k} joins its vertices {@code k} and {@code k + 1}, each written twice for {@code LINES} as
     * {@code BufferBuilder} writes a line strip's vertices twice. The provoking vertex (GL's last of the primitive) stays last. Null for a mode that
     * is not connected.
     */
    static int[] order(VertexFormat.Mode mode, int vertexCount) {
        switch (mode) {
            case TRIANGLE_STRIP -> {
                int triangles = Math.max(0, vertexCount - 2);
                int[] out = new int[triangles * 3];
                for (int i = 0; i < triangles; i++) {
                    boolean odd = (i & 1) != 0;
                    out[i * 3] = odd ? i + 1 : i;
                    out[i * 3 + 1] = odd ? i : i + 1;
                    out[i * 3 + 2] = i + 2;
                }
                return out;
            }
            case TRIANGLE_FAN -> {
                int triangles = Math.max(0, vertexCount - 2);
                int[] out = new int[triangles * 3];
                for (int i = 0; i < triangles; i++) {
                    out[i * 3] = 0;
                    out[i * 3 + 1] = i + 1;
                    out[i * 3 + 2] = i + 2;
                }
                return out;
            }
            case LINE_STRIP -> {
                // written as v0, v0, v1, v1, ...: segment k is (2k, 2k + 1, 2k + 2, 2k + 3), the a, a, b, b of LINES
                int segments = Math.max(0, vertexCount / 2 - 1);
                int[] out = new int[segments * 4];
                for (int k = 0; k < segments; k++) {
                    for (int j = 0; j < 4; j++) out[k * 4 + j] = 2 * k + j;
                }
                return out;
            }
            case DEBUG_LINE_STRIP -> {
                int segments = Math.max(0, vertexCount - 1);
                int[] out = new int[segments * 2];
                for (int k = 0; k < segments; k++) {
                    out[k * 2] = k;
                    out[k * 2 + 1] = k + 1;
                }
                return out;
            }
            default -> {
                return null;
            }
        }
    }

    /**
     * Copies, in {@code vertices} (absolute positions from 0), the provoking vertex's colour (4 bytes at {@code colorOffset}) and normal (3 bytes at
     * {@code normalOffset}) to the other vertices of each primitive; an offset of -1 means the format has no such element. Answers whether the mode
     * could be made flat in place (connected modes are rewritten first, {@link #prepare}).
     */
    public static boolean apply(ByteBuffer vertices, int vertexCount, int stride, int colorOffset, int normalOffset, VertexFormat.Mode mode) {
        int[] layout = layout(mode);
        if (layout == null) return false;
        if (colorOffset < 0 && normalOffset < 0) return true;
        int n = layout[0], provoking = layout[1];
        for (int first = 0; first + n <= vertexCount; first += n) {
            int from = (first + provoking) * stride;
            for (int v = 0; v < n; v++) {
                if (v == provoking) continue;
                int to = (first + v) * stride;
                if (colorOffset >= 0) vertices.putInt(to + colorOffset, vertices.getInt(from + colorOffset));
                if (normalOffset >= 0) {
                    for (int k = 0; k < 3; k++) vertices.put(to + normalOffset + k, vertices.get(from + normalOffset + k));
                }
            }
        }
        return true;
    }
}
