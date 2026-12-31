package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Map;
import java.util.WeakHashMap;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;
import org.kylebeep.legacyconnector.v1_20_1.migrate.VertexCompat;

/**
 * 1.14's {@code BufferBuilder} chain: {@code vertex(x, y, z)}, {@code uv(u, v)} (doubles), {@code uv2}, {@code color}, {@code normal} answered the builder
 * itself; 1.15 moved them to {@code IVertexBuilder} (answering that) and {@code uv} takes floats. The calls come here (forward/1.14.4/mc-calls.tsv; the
 * builder is the layer's {@link CompatBufferBuilder} in mod code, see forward/1.20.1), write through the same vertex helpers a 1.16 to 1.20 mod's calls
 * reach, and answer the builder again so the rest of the chain keeps its 1.14 shape. {@code offset(x, y, z)} (1.14's translation of every following
 * vertex, gone in 1.15) is kept per builder and added in {@link #vertex}.
 */
public final class Buffer1144 {
    private static final Map<CompatBufferBuilder, double[]> OFFSETS = new WeakHashMap<>();

    private Buffer1144() {}

    public static CompatBufferBuilder vertex(CompatBufferBuilder b, double x, double y, double z) {
        double[] o;
        synchronized (OFFSETS) {
            o = OFFSETS.isEmpty() ? null : OFFSETS.get(b);
        }
        if (o != null) {
            x += o[0];
            y += o[1];
            z += o[2];
        }
        VertexCompat.vertex(b, x, y, z);
        return b;
    }

    public static CompatBufferBuilder uv(CompatBufferBuilder b, double u, double v) {
        VertexCompat.uv(b, (float) u, (float) v);
        return b;
    }

    public static CompatBufferBuilder uv2(CompatBufferBuilder b, int u, int v) {
        VertexCompat.uv2(b, u, v);
        return b;
    }

    public static CompatBufferBuilder color(CompatBufferBuilder b, float r, float g, float bl, float a) {
        if (isColorDisabled(b)) VertexCompat.color(b, 255, 255, 255, 255);
        else VertexCompat.color(b, r, g, bl, a);
        return b;
    }

    public static CompatBufferBuilder color(CompatBufferBuilder b, int r, int g, int bl, int a) {
        if (isColorDisabled(b)) VertexCompat.color(b, 255, 255, 255, 255);
        else VertexCompat.color(b, r, g, bl, a);
        return b;
    }

    public static CompatBufferBuilder normal(CompatBufferBuilder b, float x, float y, float z) {
        VertexCompat.normal(b, x, y, z);
        return b;
    }

    /** 1.14's {@code offset(x, y, z)} (MCP {@code setTranslation}): every following vertex of this builder is moved by it, until the next call sets another. */
    public static void offset(CompatBufferBuilder b, double x, double y, double z) {
        synchronized (OFFSETS) {
            if (x == 0 && y == 0 && z == 0) OFFSETS.remove(b);
            else OFFSETS.put(b, new double[] {x, y, z});
        }
    }

    /** The translation set by {@link #offset}, or zeros. */
    static double[] offsetOf(CompatBufferBuilder b) {
        synchronized (OFFSETS) {
            double[] o = OFFSETS.get(b);
            return o != null ? o : new double[3];
        }
    }

    /** {@code begin(mode, format)}: a format the mod built element by element is the game's own one with these elements, so its shader is found. */
    public static void begin(CompatBufferBuilder b, int mode, VertexFormat format) {
        if (anyColorless) COLORLESS.remove(b);
        if (!b.isBuilding()) dropFinished(b);
        org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.begin(b, mode, Vf1144.known(format));
    }

    /**
     * Up to 1.14.4 {@code begin} set the one buffer back, so a draw that was finished ({@code end()}) and never uploaded was gone (read in 1.13.2's and
     * 1.14.4's {@code BufferBuilder}); 1.15 began to queue them, and there a later draw would show it.
     */
    public static void dropFinished(CompatBufferBuilder b) {
        for (var ended = org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.poll(b); ended != null; ended = org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.poll(b)) {
            if (ended.mesh() != null) ended.mesh().close();
        }
    }

    /**
     * {@code endVertex()}: 1.14's {@code BLOCK} format had no normal, today's has, and 1.21.1 refuses a vertex that lacks an element of its format. A normal
     * already written stays (a second write of an element is ignored).
     */
    public static void endVertex(CompatBufferBuilder b) {
        if (b.format != null && b.format.contains(VertexFormatElement.NORMAL) && b.isBuilding()) VertexCompat.normal(b, 0.0F, 1.0F, 0.0F);
        VertexCompat.endVertex(b);
    }

    /** {@code putBulkData(ints)}: raw vertices; a quad in 1.14's block layout (7 ints a vertex) is brought to today's, and the translation is added. */
    public static void putBulkData(CompatBufferBuilder b, int[] data) {
        int[] ints = DefaultVertexFormat.BLOCK.equals(b.format) ? org.kylebeep.legacyconnector.v1_14_4.client.model.Quads1144.toBlock(data, b.format) : data;
        double[] o = offsetOf(b);
        int stride = b.format.getVertexSize() / 4;
        ByteBuffer bytes = ByteBuffer.allocate(ints.length * 4).order(ByteOrder.nativeOrder());
        for (int i = 0; i < ints.length; i++) {
            int in = i % stride;
            if (in < 3) bytes.putFloat((float) (Float.intBitsToFloat(ints[i]) + o[in]));
            else bytes.putInt(ints[i]);
        }
        bytes.flip();
        b.putBulkData(bytes);
    }

    // ------------------------------------------------------------------ the finished bytes: end(); clear(); vertexBuffer.upload(getBuffer())

    /** The bytes of a finished draw and how to draw them. */
    private record Finished(ByteBuffer bytes, MeshData.DrawState state) {}

    /** The last finished draw per builder: 1.14's {@code clear()} reset the counters and left the bytes for {@code getBuffer()}. */
    private static final Map<CompatBufferBuilder, Finished> FINISHED = new WeakHashMap<>();

    private static Finished finished(CompatBufferBuilder b) {
        MeshData mesh = org.kylebeep.legacyconnector.v1_18_2.migrate.Render1182.peekEnded(b);
        synchronized (FINISHED) {
            if (mesh == null) return FINISHED.get(b);
            ByteBuffer src = mesh.vertexBuffer(), copy = ByteBuffer.allocateDirect(src.remaining()).order(ByteOrder.nativeOrder());
            copy.put(src.duplicate()).flip();
            Finished f = new Finished(copy, mesh.drawState());
            FINISHED.put(b, f);
            return f;
        }
    }

    public static void clear(CompatBufferBuilder b) {
        finished(b);
        b.clear();
    }

    /** {@code getBuffer()}: the bytes of the last finished draw, empty before one. */
    public static ByteBuffer getBuffer(CompatBufferBuilder b) {
        Finished f = finished(b);
        return f != null ? f.bytes() : ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder());
    }

    /** {@code vertexBuffer.upload(bytes)}: bytes that came from {@link #getBuffer}; others are read as quads in the buffer's own format. */
    public static void upload(VertexBuffer vbo, ByteBuffer bytes) {
        MeshData.DrawState state = null;
        synchronized (FINISHED) {
            for (Finished f : FINISHED.values()) if (f.bytes() == bytes) state = f.state();
        }
        if (state == null) state = state(FORMATS.get(vbo), bytes.remaining());
        if (state == null || state.vertexCount() == 0) {
            if (state != null || !bytes.hasRemaining()) org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.emptyBuffer(vbo);
            return;
        }
        try (ByteBufferBuilder memory = new ByteBufferBuilder(bytes.remaining())) {
            MemoryUtil.memByteBuffer(memory.reserve(bytes.remaining()), bytes.remaining()).put(bytes.duplicate());
            vbo.bind();
            try {
                vbo.upload(new MeshData(memory.build(), state));
            } finally {
                VertexBuffer.unbind();
            }
        }
    }

    private static MeshData.DrawState state(VertexFormat format, int bytes) {
        if (format == null) return null;
        int vertices = bytes / format.getVertexSize();
        return new MeshData.DrawState(format, vertices, VertexFormat.Mode.QUADS.indexCount(vertices), VertexFormat.Mode.QUADS, VertexFormat.IndexType.least(vertices));
    }

    private static final Map<VertexBuffer, VertexFormat> FORMATS = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code new VertexBuffer(format)}. */
    public static VertexBuffer vertexBuffer(VertexFormat format) {
        VertexBuffer vbo = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.newVertexBuffer(format);
        FORMATS.put(vbo, Vf1144.known(format));
        return vbo;
    }

    /** {@code vertexBuffer.draw(mode)}: in the current model-view, with the shader of the buffer's format (1.14 drew it with the arrays the mod had pointed at it). */
    public static void draw(VertexBuffer vbo, int mode) {
        VertexFormat format = vbo.getFormat();
        if (format == null) return;
        var shader = org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165.shaderFor(format);
        if (shader != null) RenderSystem.setShader(shader);
        org.kylebeep.legacyconnector.v1_16_5.migrate.Vertex1165.draw(vbo, new Matrix4f(), mode);
    }

    // ------------------------------------------------------------------ finished vertices changed in place

    /** Builders whose colours are off ({@code noColor()}) until the next {@code begin}. */
    private static final java.util.Set<CompatBufferBuilder> COLORLESS = java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new WeakHashMap<>()));
    /** Set by the first {@code noColor()}: the vertex path does not ask the set before that. */
    private static volatile boolean anyColorless;

    /** {@code noColor()}: colours given until the next {@code begin} are not taken, the vertices are white. */
    public static void noColor(CompatBufferBuilder b) {
        COLORLESS.add(b);
        anyColorless = true;
    }

    public static boolean isColorDisabled(CompatBufferBuilder b) {
        return anyColorless && COLORLESS.contains(b);
    }

    public static double xo(CompatBufferBuilder b) {
        return offsetOf(b)[0];
    }

    public static double yo(CompatBufferBuilder b) {
        return offsetOf(b)[1];
    }

    public static double zo(CompatBufferBuilder b) {
        return offsetOf(b)[2];
    }

    /** The address of {@code element} in the {@code fromEnd}-th vertex from the end, 0 when there is none to change. */
    private static long address(CompatBufferBuilder b, int fromEnd, VertexFormatElement element) {
        if (b.format == null || !b.format.contains(element) || !(b.started() instanceof org.kylebeep.legacyconnector.core.client.BuilderElements open)) return 0L;
        long vertex = open.legacyconnector$vertexFromEnd(fromEnd);
        return vertex == 0L ? 0L : vertex + b.format.getOffset(element);
    }

    /**
     * {@code getStartingColorIndex(fromEnd)}: where the colour of that vertex stands, counted in ints from the first vertex. A format without colours has
     * none, -1 here.
     */
    public static int startingColorIndex(CompatBufferBuilder b, int fromEnd) {
        if (b.format == null || !b.format.contains(VertexFormatElement.COLOR)) return -1;
        return ((b.vertices - fromEnd) * b.format.getVertexSize() + b.format.getOffset(VertexFormatElement.COLOR)) / 4;
    }

    /** {@code putColorRGBA(index, r, g, b, a)}: {@code index} as {@link #startingColorIndex} gives it; anything else would overwrite other data. */
    public static void putColorRGBA(CompatBufferBuilder b, int index, int red, int green, int blue, int alpha) {
        if (b.format == null || !b.isBuilding() || !b.format.contains(VertexFormatElement.COLOR)) return;
        int fromVertex = index * 4 - b.format.getOffset(VertexFormatElement.COLOR);
        if (index < 0 || fromVertex < 0 || fromVertex % b.format.getVertexSize() != 0) return;
        putColor(b, b.vertices - fromVertex / b.format.getVertexSize(), red, green, blue, alpha);
    }

    private static void putColor(CompatBufferBuilder b, int fromEnd, int red, int green, int blue, int alpha) {
        long at = address(b, fromEnd, VertexFormatElement.COLOR);
        if (at == 0L) return;
        org.lwjgl.system.MemoryUtil.memPutByte(at, (byte) red);
        org.lwjgl.system.MemoryUtil.memPutByte(at + 1, (byte) green);
        org.lwjgl.system.MemoryUtil.memPutByte(at + 2, (byte) blue);
        org.lwjgl.system.MemoryUtil.memPutByte(at + 3, (byte) alpha);
    }

    /** {@code faceTint(r, g, b, fromEnd)} (MCP {@code putColorMultiplier}): that vertex's colour times this one; the alpha stays. */
    public static void faceTint(CompatBufferBuilder b, float red, float green, float blue, int fromEnd) {
        long at = address(b, fromEnd, VertexFormatElement.COLOR);
        if (at == 0L) return;
        boolean white = isColorDisabled(b);
        float[] factor = {red, green, blue};
        for (int i = 0; i < 3; i++) {
            int now = org.lwjgl.system.MemoryUtil.memGetByte(at + i) & 0xFF;
            org.lwjgl.system.MemoryUtil.memPutByte(at + i, (byte) (white ? 255 : (int) (now * factor[i])));
        }
        if (white) org.lwjgl.system.MemoryUtil.memPutByte(at + 3, (byte) 255);
    }

    /** {@code faceTex2(a, b, c, d)} (MCP {@code putBrightness4}): the light of the last four vertices. */
    public static void faceTex2(CompatBufferBuilder b, int first, int second, int third, int fourth) {
        int[] light = {fourth, third, second, first};
        for (int i = 0; i < 4; i++) {
            long at = address(b, i + 1, VertexFormatElement.UV2);
            if (at == 0L) return;
            org.lwjgl.system.MemoryUtil.memPutShort(at, (short) (light[i] & 0xFFFF));
            org.lwjgl.system.MemoryUtil.memPutShort(at + 2, (short) (light[i] >>> 16));
        }
    }

    /** {@code postProcessFacePosition(x, y, z)} (MCP {@code putPosition}): the last four vertices move by this and by the builder's translation. */
    public static void postProcessFacePosition(CompatBufferBuilder b, double x, double y, double z) {
        // the vertices came through putBulkData, which has added the translation already
        float[] by = {(float) x, (float) y, (float) z};
        for (int i = 1; i <= 4; i++) {
            long at = address(b, i, VertexFormatElement.POSITION);
            if (at == 0L) return;
            for (int k = 0; k < 3; k++) org.lwjgl.system.MemoryUtil.memPutFloat(at + k * 4L, org.lwjgl.system.MemoryUtil.memGetFloat(at + k * 4L) + by[k]);
        }
    }

    /** {@code fixupQuadColor(argb)} (MCP {@code putColor4}): the colour of the last four vertices. */
    public static void fixupQuadColor(CompatBufferBuilder b, int argb) {
        for (int i = 1; i <= 4; i++) putColor(b, i, argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24);
    }

    public static void fixupQuadColor(CompatBufferBuilder b, float red, float green, float blue) {
        for (int i = 1; i <= 4; i++) {
            putColor(b, i, Math.clamp((int) (red * 255.0F), 0, 255), Math.clamp((int) (green * 255.0F), 0, 255), Math.clamp((int) (blue * 255.0F), 0, 255), 255);
        }
    }

    /** {@code postNormal(x, y, z)} (MCP {@code putNormal}): the normal of the last four vertices. */
    public static void postNormal(CompatBufferBuilder b, float x, float y, float z) {
        byte[] normal = {(byte) ((int) (x * 127.0F) & 0xFF), (byte) ((int) (y * 127.0F) & 0xFF), (byte) ((int) (z * 127.0F) & 0xFF)};
        for (int i = 1; i <= 4; i++) {
            long at = address(b, i, VertexFormatElement.NORMAL);
            if (at == 0L) return;
            for (int k = 0; k < 3; k++) org.lwjgl.system.MemoryUtil.memPutByte(at + k, normal[k]);
        }
    }

    /** {@code getDrawMode()}: the GL mode the last {@code begin} was given (7: quads); a builder that never began had 0. */
    public static int drawMode(CompatBufferBuilder b) {
        return b.mode == null ? 0 : org.kylebeep.legacyconnector.v1_16_5.migrate.Blaze1165.drawMode(b.mode);
    }

    /** {@code getVertexCount()}: the vertices since the last {@code begin}, also after the draw was finished. */
    public static int vertexCount(CompatBufferBuilder b) {
        return b.vertices;
    }
}
