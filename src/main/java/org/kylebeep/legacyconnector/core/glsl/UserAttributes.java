package org.kylebeep.legacyconnector.core.glsl;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.kylebeep.legacyconnector.v1_7_10.client.ClientArrays;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User vertex attributes of legacy shader programs: {@code glEnableVertexAttribArray}, {@code glVertexAttribPointer} (over the emulated
 * buffer objects of {@link ClientArrays} or client memory), {@code glVertexAttribDivisor}, {@code glVertexAttrib4f}, vertex array objects and
 * instanced draws. Core profile draws of the layer's own batches carry a fixed vertex format, so a draw while a program with user
 * attributes is bound and one of those attributes has an array behind it is built here instead: the vertices the draw names (strips,
 * fans, line strips and loops expanded to triangles and lines; instances repeated) are written into a mesh whose format is Position, Color,
 * optional UV0 and Normal (from the fixed-function arrays) plus one float element per attribute named like the attribute, and drawn through
 * the program's shader for that format with the render state the current legacy state would pick for textured geometry. The modelview is
 * the game's view times the legacy matrix stack (positions stay as the mod gave them, the GPU transforms them as it did in 1.7.10/1.12).
 * Integer attribute types are converted to float (normalised when the pointer said so); integer GLSL attributes and points are not carried.
 */
public final class UserAttributes {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Shaders");
    static final int MAX = 32;

    static final class Ptr {
        boolean enabled;
        int size = 4, type = 0x1406, stride, divisor;
        boolean normalized;
        long offset;
        int buffer;
        ByteBuffer client;
        float[] constant; // glVertexAttrib4f while no array is enabled
    }

    private static final class Vao {
        final Ptr[] ptrs = new Ptr[MAX];

        Ptr ptr(int i) {
            Ptr p = ptrs[i];
            if (p == null) ptrs[i] = p = new Ptr();
            return p;
        }
    }

    private static final Vao DEFAULT = new Vao();
    private static final Map<Integer, Vao> VAOS = new HashMap<>();
    private static final AtomicInteger NEXT_VAO = new AtomicInteger(0x50000000);
    private static Vao current = DEFAULT;
    private static final AtomicInteger FAILURES = new AtomicInteger();

    private UserAttributes() {}

    // ------------------------------------------------------------------ state

    public static synchronized int genVertexArray() {
        int id = NEXT_VAO.getAndIncrement();
        VAOS.put(id, new Vao());
        return id;
    }

    public static synchronized void bindVertexArray(int id) {
        ClientArrays.bindVertexArray(id);
        current = id == 0 ? DEFAULT : VAOS.computeIfAbsent(id, k -> new Vao());
    }

    public static synchronized void deleteVertexArray(int id) {
        ClientArrays.deleteVertexArray(id);
        Vao v = VAOS.remove(id);
        if (v != null && v == current) current = DEFAULT;
    }

    public static synchronized boolean isVertexArray(int id) {
        return VAOS.containsKey(id);
    }

    public static synchronized void enable(int index, boolean on) {
        if (index >= 0 && index < MAX) current.ptr(index).enabled = on;
    }

    public static synchronized void pointer(int index, int size, int type, boolean normalized, int stride, long offset) {
        if (index < 0 || index >= MAX) return;
        Ptr p = current.ptr(index);
        p.size = size;
        p.type = type;
        p.normalized = normalized;
        p.stride = stride;
        p.offset = offset;
        p.client = null;
        p.buffer = ClientArrays.boundId(ClientArrays.GL_ARRAY_BUFFER);
    }

    /** {@code glVertexAttribPointer(index, size, normalized, stride, FloatBuffer)}: client memory. */
    public static synchronized void pointerClient(int index, int size, boolean normalized, int stride, FloatBuffer data) {
        if (data == null) return;
        ByteBuffer raw = ByteBuffer.allocate(data.remaining() * 4).order(ByteOrder.nativeOrder());
        raw.asFloatBuffer().put(data.duplicate());
        pointerClient(index, size, 0x1406, normalized, stride, raw);
    }

    /** Client memory of GL component type {@code type}, from the buffer's position to its limit; the bytes are copied. */
    public static synchronized void pointerClient(int index, int size, int type, boolean normalized, int stride, ByteBuffer data) {
        if (index < 0 || index >= MAX || data == null) return;
        Ptr p = current.ptr(index);
        p.size = size;
        p.type = type;
        p.normalized = normalized;
        p.stride = stride;
        p.offset = 0;
        ByteBuffer copy = ByteBuffer.allocate(data.remaining()).order(ByteOrder.nativeOrder());
        copy.put(data.duplicate()).clear();
        p.client = copy;
        p.buffer = 0;
    }

    public static synchronized void divisor(int index, int divisor) {
        if (index >= 0 && index < MAX) current.ptr(index).divisor = divisor;
    }

    public static synchronized void constant(int index, float x, float y, float z, float w) {
        if (index >= 0 && index < MAX) current.ptr(index).constant = new float[] {x, y, z, w};
    }

    /** The bound vertex array's pointer {@code index} (tests). */
    static synchronized Ptr pointerOf(int index) {
        return current.ptr(index);
    }

    private static ByteBuffer source(Ptr p) {
        return p.client != null ? p.client : ClientArrays.contents(p.buffer);
    }

    // ------------------------------------------------------------------ reads

    private static int width(int type) {
        return switch (type) {
            case 0x1400, 0x1401 -> 1; // BYTE, UNSIGNED_BYTE
            case 0x1402, 0x1403 -> 2; // SHORT, UNSIGNED_SHORT
            case 0x140A -> 8; // DOUBLE
            default -> 4; // FLOAT, INT, UNSIGNED_INT
        };
    }

    /** Component {@code comp} of element {@code index} of an attribute array; GL's default (0, 0, 0, 1) past the pointer's size or the data. */
    static float fetch(Ptr p, ByteBuffer src, int index, int comp) {
        float dflt = comp == 3 ? 1f : 0f;
        if (comp >= p.size || index < 0) return dflt;
        int w = width(p.type);
        long stride = p.stride != 0 ? p.stride : (long) p.size * w;
        long at = p.offset + index * stride + (long) comp * w;
        if (at < 0 || at + w > src.limit()) return dflt;
        int a = (int) at;
        return switch (p.type) {
            case 0x1406 -> src.getFloat(a);
            case 0x140A -> (float) src.getDouble(a);
            case 0x1401 -> p.normalized ? (src.get(a) & 255) / 255f : (src.get(a) & 255);
            case 0x1400 -> p.normalized ? Math.max(-1f, src.get(a) / 127f) : src.get(a);
            case 0x1403 -> p.normalized ? (src.getShort(a) & 0xFFFF) / 65535f : (src.getShort(a) & 0xFFFF);
            case 0x1402 -> p.normalized ? Math.max(-1f, src.getShort(a) / 32767f) : src.getShort(a);
            case 0x1405 -> p.normalized ? (float) ((src.getInt(a) & 0xFFFFFFFFL) / 4294967295.0) : (float) (src.getInt(a) & 0xFFFFFFFFL);
            case 0x1404 -> p.normalized ? Math.max(-1f, src.getInt(a) / 2147483647f) : src.getInt(a);
            default -> dflt;
        };
    }

    // ------------------------------------------------------------------ the draw

    /** Whether a draw now may carry user attributes: a usable program with user attributes is bound and an attribute array is enabled. */
    public static synchronized boolean wanted() {
        LegacyPrograms.Program p = LegacyPrograms.currentUsable();
        if (p == null || p.userAttribLocations.isEmpty()) return false;
        for (int index : p.userAttribLocations.values()) {
            if (index >= 0 && index < MAX && current.ptrs[index] != null && current.ptrs[index].enabled) return true;
        }
        return false;
    }

    private record Attr(String name, Ptr ptr, int count, boolean array) {}

    /**
     * Draws {@code indices} (vertex numbers) {@code instances} times as GL primitive {@code mode} through the bound program.
     * Returns false when the draw is not one this handles (the caller then draws as before).
     */
    public static boolean draw(int mode, int[] indices, int instances) {
        if (!RenderSystem.isOnRenderThread() || indices == null) return false;
        LegacyPrograms.Program program = LegacyPrograms.currentUsable();
        if (program == null || program.translated == null) return false;
        if (org.kylebeep.legacyconnector.compat.IrisState.compatShadowPass()) return true; // not into Iris's shadow map
        VertexFormat.Mode drawMode = switch (mode) {
            case 1, 2, 3 -> VertexFormat.Mode.LINES;
            case 4, 5, 6, 9 -> VertexFormat.Mode.TRIANGLES;
            case 7, 8 -> VertexFormat.Mode.QUADS;
            default -> null; // GL_POINTS and anything unknown
        };
        if (drawMode == null) return false;
        List<Attr> attrs = new ArrayList<>();
        boolean anyArray = false;
        synchronized (UserAttributes.class) {
            for (String name : program.translated.userAttributes()) {
                Integer index = program.userAttribLocations.get(name);
                if (index == null || index < 0 || index >= MAX) continue;
                Ptr p = current.ptrs[index];
                if (p == null) continue;
                if (p.enabled && source(p) != null) {
                    attrs.add(new Attr(name, snapshot(p), Math.min(4, Math.max(1, p.size)), true));
                    anyArray = true;
                } else if (p.constant != null) {
                    attrs.add(new Attr(name, snapshot(p), 4, false));
                }
            }
        }
        if (!anyArray) return false;
        int[] seq = expand(mode, indices);
        if (seq.length == 0) return true;
        instances = Math.max(1, instances);
        long total = (long) seq.length * instances;
        if (total > 3_000_000L) return true; // not a draw to build a mesh for
        try {
            drawMesh(program, drawMode, attrs, seq, instances);
        } catch (RuntimeException | LinkageError e) {
            if (FAILURES.incrementAndGet() <= 5) LOG.warn("a draw with the user attributes of {} failed and is skipped: {}", program.label, e.toString());
        }
        return true;
    }

    private static Ptr snapshot(Ptr p) {
        Ptr c = new Ptr();
        c.enabled = p.enabled;
        c.size = p.size;
        c.type = p.type;
        c.stride = p.stride;
        c.divisor = p.divisor;
        c.normalized = p.normalized;
        c.offset = p.offset;
        c.buffer = p.buffer;
        c.client = p.client;
        c.constant = p.constant;
        return c;
    }

    /** The vertex order of a GL primitive as the modern modes (triangles, quads, lines) draw it. */
    static int[] expand(int mode, int[] v) {
        int n = v.length;
        switch (mode) {
            case 1, 4, 7: { // LINES, TRIANGLES, QUADS: whole primitives only
                int per = mode == 1 ? 2 : mode == 4 ? 3 : 4;
                return java.util.Arrays.copyOf(v, n - n % per);
            }
            case 3: { // LINE_STRIP
                if (n < 2) return new int[0];
                int[] out = new int[(n - 1) * 2];
                for (int i = 0; i < n - 1; i++) {
                    out[i * 2] = v[i];
                    out[i * 2 + 1] = v[i + 1];
                }
                return out;
            }
            case 2: { // LINE_LOOP
                if (n < 2) return new int[0];
                int[] out = new int[n * 2];
                for (int i = 0; i < n; i++) {
                    out[i * 2] = v[i];
                    out[i * 2 + 1] = v[(i + 1) % n];
                }
                return out;
            }
            case 5: { // TRIANGLE_STRIP
                if (n < 3) return new int[0];
                int[] out = new int[(n - 2) * 3];
                for (int i = 0; i < n - 2; i++) {
                    boolean even = (i & 1) == 0;
                    out[i * 3] = even ? v[i] : v[i + 1];
                    out[i * 3 + 1] = even ? v[i + 1] : v[i];
                    out[i * 3 + 2] = v[i + 2];
                }
                return out;
            }
            case 6, 9: { // TRIANGLE_FAN, POLYGON
                if (n < 3) return new int[0];
                int[] out = new int[(n - 2) * 3];
                for (int i = 0; i < n - 2; i++) {
                    out[i * 3] = v[0];
                    out[i * 3 + 1] = v[i + 1];
                    out[i * 3 + 2] = v[i + 2];
                }
                return out;
            }
            case 8: { // QUAD_STRIP: (0,1,3,2), (2,3,5,4), ...
                if (n < 4) return new int[0];
                int quads = (n - 2) / 2;
                int[] out = new int[quads * 4];
                for (int q = 0; q < quads; q++) {
                    out[q * 4] = v[q * 2];
                    out[q * 4 + 1] = v[q * 2 + 1];
                    out[q * 4 + 2] = v[q * 2 + 3];
                    out[q * 4 + 3] = v[q * 2 + 2];
                }
                return out;
            }
            default:
                return new int[0];
        }
    }

    // ------------------------------------------------------------------ elements and formats

    private static final Map<Integer, List<VertexFormatElement>> POOL = new HashMap<>();
    private static final Map<String, VertexFormat> FORMATS = new HashMap<>();

    /** The {@code occurrence}-th generic float element of {@code count} components (a format may hold each element once). */
    private static synchronized VertexFormatElement element(int count, int occurrence) {
        List<VertexFormatElement> list = POOL.computeIfAbsent(count, k -> new ArrayList<>());
        while (list.size() <= occurrence) {
            int id = 6;
            while (id < VertexFormatElement.MAX_COUNT && VertexFormatElement.byId(id) != null) id++;
            if (id >= VertexFormatElement.MAX_COUNT) throw new IllegalStateException("no free vertex element ids for user attributes");
            list.add(VertexFormatElement.register(id, 0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, count));
        }
        return list.get(occurrence);
    }

    private record Layout(VertexFormat format, VertexFormatElement[] elements, boolean uv, boolean normal) {}

    private static synchronized Layout layout(List<Attr> attrs, boolean uv, boolean normal) {
        VertexFormat.Builder b = VertexFormat.builder();
        b.add("Position", VertexFormatElement.POSITION);
        b.add("Color", VertexFormatElement.COLOR);
        if (uv) b.add("UV0", VertexFormatElement.UV0);
        if (normal) {
            b.add("Normal", VertexFormatElement.NORMAL);
            b.padding(1);
        }
        int[] seen = new int[5];
        VertexFormatElement[] els = new VertexFormatElement[attrs.size()];
        StringBuilder key = new StringBuilder(uv ? "u" : "-").append(normal ? "n" : "-");
        for (int i = 0; i < els.length; i++) {
            Attr a = attrs.get(i);
            els[i] = element(a.count(), seen[a.count()]++);
            b.add(a.name(), els[i]);
            key.append('|').append(a.name()).append(':').append(a.count());
        }
        VertexFormat f = FORMATS.get(key.toString());
        if (f == null) {
            f = b.build();
            FORMATS.put(key.toString(), f);
        }
        return new Layout(f, els, uv, normal);
    }

    private static void drawMesh(LegacyPrograms.Program program, VertexFormat.Mode drawMode, List<Attr> attrs, int[] seq, int instances) {
        boolean uv = ClientArrays.hasArray(ClientArrays.TEXTURE_COORD_ARRAY);
        boolean normal = ClientArrays.hasArray(ClientArrays.NORMAL_ARRAY);
        boolean position = ClientArrays.hasArray(ClientArrays.VERTEX_ARRAY);
        boolean color = ClientArrays.hasArray(ClientArrays.COLOR_ARRAY);
        Layout lay = layout(attrs, uv, normal);
        VertexFormat format = lay.format();
        int size = format.getVertexSize();
        int n = seq.length * instances;
        float[] now = new float[4];
        RenderContext.colorNow(now);
        int rgba = pack(now[0], now[1], now[2], now[3]);
        try (ByteBufferBuilder out = new ByteBufferBuilder(Math.max(256, size * n))) {
            long base = out.reserve(size * n);
            int offPos = format.getOffset(VertexFormatElement.POSITION), offCol = format.getOffset(VertexFormatElement.COLOR);
            int offUv = uv ? format.getOffset(VertexFormatElement.UV0) : 0, offNor = normal ? format.getOffset(VertexFormatElement.NORMAL) : 0;
            ByteBuffer[] sources = new ByteBuffer[attrs.size()];
            for (int a = 0; a < sources.length; a++) sources[a] = attrs.get(a).array() ? source(attrs.get(a).ptr()) : null;
            int w = 0;
            for (int inst = 0; inst < instances; inst++) {
                for (int vi : seq) {
                    long at = base + (long) w++ * size;
                    if (position) {
                        MemoryUtil.memPutFloat(at + offPos, ClientArrays.arrayValue(ClientArrays.VERTEX_ARRAY, vi, 0));
                        MemoryUtil.memPutFloat(at + offPos + 4, ClientArrays.arrayValue(ClientArrays.VERTEX_ARRAY, vi, 1));
                        MemoryUtil.memPutFloat(at + offPos + 8, ClientArrays.arrayValue(ClientArrays.VERTEX_ARRAY, vi, 2));
                    } else {
                        MemoryUtil.memPutFloat(at + offPos, 0f);
                        MemoryUtil.memPutFloat(at + offPos + 4, 0f);
                        MemoryUtil.memPutFloat(at + offPos + 8, 0f);
                    }
                    if (color) {
                        float r = ClientArrays.arrayValue(ClientArrays.COLOR_ARRAY, vi, 0), g = ClientArrays.arrayValue(ClientArrays.COLOR_ARRAY, vi, 1);
                        float b = ClientArrays.arrayValue(ClientArrays.COLOR_ARRAY, vi, 2);
                        float al = ClientArrays.arraySize(ClientArrays.COLOR_ARRAY) > 3 ? ClientArrays.arrayValue(ClientArrays.COLOR_ARRAY, vi, 3) : 1f;
                        MemoryUtil.memPutInt(at + offCol, pack(r, g, b, al));
                    } else {
                        MemoryUtil.memPutInt(at + offCol, rgba);
                    }
                    if (uv) {
                        MemoryUtil.memPutFloat(at + offUv, ClientArrays.arrayValue(ClientArrays.TEXTURE_COORD_ARRAY, vi, 0));
                        MemoryUtil.memPutFloat(at + offUv + 4, ClientArrays.arrayValue(ClientArrays.TEXTURE_COORD_ARRAY, vi, 1));
                    }
                    if (normal) {
                        for (int c = 0; c < 3; c++) {
                            MemoryUtil.memPutByte(at + offNor + c, (byte) Math.round(Math.max(-1f, Math.min(1f, ClientArrays.arrayValue(ClientArrays.NORMAL_ARRAY, vi, c))) * 127f));
                        }
                    }
                    for (int a = 0; a < sources.length; a++) {
                        Attr attr = attrs.get(a);
                        long ea = at + format.getOffset(lay.elements()[a]);
                        Ptr p = attr.ptr();
                        for (int c = 0; c < attr.count(); c++) {
                            float value;
                            if (!attr.array()) value = p.constant[c];
                            else value = fetch(p, sources[a], p.divisor > 0 ? inst / p.divisor : vi, c);
                            MemoryUtil.memPutFloat(ea + c * 4L, value);
                        }
                    }
                }
            }
            ByteBufferBuilder.Result result = out.build();
            if (result == null) return;
            MeshData mesh = new MeshData(result, new MeshData.DrawState(format, n, drawMode.indexCount(n), drawMode, VertexFormat.IndexType.least(n)));
            try {
                var type = RenderContext.userAttributeType(base0 -> LegacyProgramTypes.wrapWithFormat(base0, program, format, drawMode));
                var pose = RenderContext.pose();
                var stack = RenderSystem.getModelViewStack();
                stack.pushMatrix();
                try {
                    if (pose != null) stack.mul(pose.last().pose());
                    RenderSystem.applyModelViewMatrix();
                    type.draw(mesh);
                } finally {
                    stack.popMatrix();
                    RenderSystem.applyModelViewMatrix();
                }
            } finally {
                mesh.close();
            }
        }
    }

    private static int pack(float r, float g, float b, float a) {
        int ri = Math.round(Math.max(0f, Math.min(1f, r)) * 255f), gi = Math.round(Math.max(0f, Math.min(1f, g)) * 255f);
        int bi = Math.round(Math.max(0f, Math.min(1f, b)) * 255f), ai = Math.round(Math.max(0f, Math.min(1f, a)) * 255f);
        // the element's bytes are R, G, B, A in memory order (little-endian int: A in the high byte)
        return ri | gi << 8 | bi << 16 | ai << 24;
    }
}
