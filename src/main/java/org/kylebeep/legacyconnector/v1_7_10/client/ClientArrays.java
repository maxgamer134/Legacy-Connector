package org.kylebeep.legacyconnector.v1_7_10.client;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The fixed-function vertex arrays and buffer objects of LWJGL 2 ({@code glVertexPointer}, {@code glDrawArrays} on
 * a bound VBO), which 1.21's core profile no longer has. Buffer objects are kept in memory under ids of their own,
 * and draw calls feed the immediate-mode emulation (so mods' VBO model loaders keep rendering), or come from a copy
 * on the GPU when the same draw is repeated ({@link KeptArrays}). Only the legacy calls ever see these ids.
 */
public final class ClientArrays {
    public static final int GL_ARRAY_BUFFER = 0x8892, GL_ELEMENT_ARRAY_BUFFER = 0x8893;
    public static final int VERTEX_ARRAY = 0x8074, NORMAL_ARRAY = 0x8075, COLOR_ARRAY = 0x8076, TEXTURE_COORD_ARRAY = 0x8078, EDGE_FLAG_ARRAY = 0x8079,
            FOG_COORD_ARRAY = 0x8457, SECONDARY_COLOR_ARRAY = 0x845E;
    private static final int GL_FLOAT = 0x1406, GL_UNSIGNED_BYTE = 0x1401, GL_INT = 0x1404, GL_SHORT = 0x1402, GL_BYTE = 0x1400, GL_DOUBLE = 0x140A;
    public static final int GL_UNSIGNED_INT = 0x1405, GL_UNSIGNED_SHORT = 0x1403;

    private static final AtomicInteger NEXT = new AtomicInteger(0x40000000);
    private static final ConcurrentHashMap<Integer, ByteBuffer> BUFFERS = new ConcurrentHashMap<>();

    /** Per-thread state: GL state is per context, and legacy code uses one context. */
    private static int boundArray, boundElements;
    private static final Pointer VERTEX = new Pointer(), NORMAL = new Pointer(), TEXCOORD = new Pointer(), COLOR = new Pointer();
    private static final Pointer EDGE = new Pointer(), FOG = new Pointer(), SECONDARY = new Pointer();
    /** The coordinates of the lightmap's unit: each vertex's own light. */
    private static final Pointer LIGHT = new Pointer();
    /** What GL_CLIENT_VERTEX_ARRAY_BIT saves. */
    private static final Pointer[] ALL = {VERTEX, NORMAL, TEXCOORD, COLOR, LIGHT, EDGE, FOG, SECONDARY};
    /** glClientActiveTexture: the unit {@link #TEXTURE_COORD_ARRAY} calls mean (0 the texture, 1 the lightmap). */
    private static int clientUnit;

    private static final class Pointer {
        boolean enabled;
        int size, type, stride;
        long offset;
        ByteBuffer client; // pointer into client memory (a Buffer passed in directly) instead of a VBO
        Buffer owner; // what holds that memory
        int buffer; // the VBO it was set against

        void set(Pointer from) {
            enabled = from.enabled;
            size = from.size;
            type = from.type;
            stride = from.stride;
            offset = from.offset;
            client = from.client;
            owner = from.owner;
            buffer = from.buffer;
        }
    }

    private ClientArrays() {}

    /** What a vertex array object holds: every pointer with its switch, and the index buffer (not the bound GL_ARRAY_BUFFER). */
    private record VertexArray(Pointer[] pointers, int elements) {}

    /** The vertex array objects that are not bound now; 0 is the one the context starts with. */
    private static final java.util.Map<Integer, VertexArray> VERTEX_ARRAYS = new java.util.HashMap<>();
    private static int vertexArray;

    /** {@code glBindVertexArray}: the pointers set up so far stay with the object bound until now, and the other one's are in force. */
    public static synchronized void bindVertexArray(int id) {
        if (id == vertexArray) return;
        Pointer[] kept = new Pointer[ALL.length];
        for (int i = 0; i < ALL.length; i++) (kept[i] = new Pointer()).set(ALL[i]);
        VERTEX_ARRAYS.put(vertexArray, new VertexArray(kept, boundElements));
        vertexArray = id;
        VertexArray to = VERTEX_ARRAYS.remove(id);
        for (int i = 0; i < ALL.length; i++) ALL[i].set(to == null ? new Pointer() : to.pointers[i]);
        boundElements = to == null || to.elements != 0 && !BUFFERS.containsKey(to.elements) ? 0 : to.elements;
    }

    /** {@code glDeleteVertexArrays}: the bound one goes back to 0 first. */
    public static synchronized void deleteVertexArray(int id) {
        if (id == 0) return;
        if (id == vertexArray) bindVertexArray(0);
        VERTEX_ARRAYS.remove(id);
    }

    /** The id bound to {@code target} now (0 when none). */
    public static int boundId(int target) {
        return bound(target);
    }

    /** The in-memory contents of the emulated buffer {@code id}, or null. */
    public static ByteBuffer contents(int id) {
        return BUFFERS.get(id);
    }

    /** Whether the fixed-function array {@code array} (VERTEX_ARRAY, COLOR_ARRAY, ...) is enabled with data behind it. */
    public static boolean hasArray(int array) {
        Pointer p = pointer(array);
        return p != null && p.enabled && source(p) != null;
    }

    /** Components per vertex of the fixed-function array {@code array}. */
    public static int arraySize(int array) {
        Pointer p = pointer(array);
        return p == null ? 0 : p.size;
    }

    /** Component {@code component} of vertex {@code index} of the fixed-function array {@code array} (0 when out of range). */
    public static float arrayValue(int array, int index, int component) {
        Pointer p = pointer(array);
        if (p == null || !p.enabled) return 0;
        ByteBuffer src = source(p);
        return src == null || component >= Math.max(1, p.size) ? 0 : read(p, src, index, component);
    }

    /** Indices of an element draw, from client memory ({@code indices}, positions as given) or the bound element buffer. */
    public static int[] indicesOf(Buffer indices, int type) {
        if (indices == null) return new int[0];
        if (indices instanceof IntBuffer ib) {
            int[] out = new int[ib.remaining()];
            for (int i = 0; i < out.length; i++) out[i] = ib.get(ib.position() + i);
            return out;
        }
        if (indices instanceof java.nio.ShortBuffer sb) {
            int[] out = new int[sb.remaining()];
            for (int i = 0; i < out.length; i++) out[i] = sb.get(sb.position() + i) & 0xFFFF;
            return out;
        }
        if (indices instanceof ByteBuffer bb) {
            int width = type == GL_UNSIGNED_INT ? 4 : type == GL_UNSIGNED_SHORT ? 2 : 1;
            int n = bb.remaining() / width;
            int[] out = new int[n];
            for (int i = 0; i < n; i++) {
                int at = bb.position() + i * width;
                out[i] = width == 4 ? bb.getInt(at) : width == 2 ? bb.getShort(at) & 0xFFFF : bb.get(at) & 0xFF;
            }
            return out;
        }
        return new int[0];
    }

    /** Indices of an element draw read from the bound element buffer ({@code count} indices of {@code type} from {@code offset} bytes in). */
    public static int[] indicesOf(int count, int type, long offset) {
        ByteBuffer src = BUFFERS.get(boundElements);
        if (src == null) return new int[0];
        int width = type == GL_UNSIGNED_INT ? 4 : type == GL_UNSIGNED_SHORT ? 2 : 1;
        ByteBuffer view = src.duplicate().order(src.order());
        int start = (int) offset;
        if (start < 0 || start > view.limit()) return new int[0];
        view.position(start).limit(Math.min(view.limit(), start + count * width));
        return indicesOf(view, type);
    }

    public static boolean isEmulated(int id) {
        return id >= 0x40000000;
    }

    public static int genBuffer() {
        int id = NEXT.getAndIncrement();
        BUFFERS.put(id, ByteBuffer.allocate(0));
        return id;
    }

    /** Real GL buffers standing in for emulated ids that were bound to a target this class does not emulate (pixel pack/unpack, ...). */
    private static final ConcurrentHashMap<Integer, Integer> REAL = new ConcurrentHashMap<>();

    /**
     * Whether buffers bound to {@code target} are kept in memory here: only the vertex and index arrays, which the fixed-function draw emulation
     * reads. Other targets (pixel pack/unpack buffers for texture uploads, ...) are used by the GPU itself and need real buffers.
     */
    public static boolean emulatedTarget(int target) {
        return target == GL_ARRAY_BUFFER || target == GL_ELEMENT_ARRAY_BUFFER;
    }

    /** The real GL buffer standing in for the emulated id on a target that is not emulated, made on first use (render thread). */
    public static int realBuffer(int id) {
        return REAL.computeIfAbsent(id, k -> org.lwjgl.opengl.GL15.glGenBuffers());
    }

    public static void deleteBuffer(int id) {
        Integer real = REAL.remove(id);
        if (real != null && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) org.lwjgl.opengl.GL15.glDeleteBuffers(real);
        BUFFERS.remove(id);
        KeptArrays.changed(id);
        if (boundArray == id) boundArray = 0;
        if (boundElements == id) boundElements = 0;
    }

    public static void bind(int target, int id) {
        if (target == GL_ARRAY_BUFFER) boundArray = id;
        else if (target == GL_ELEMENT_ARRAY_BUFFER) boundElements = id;
    }

    private static int bound(int target) {
        return target == GL_ARRAY_BUFFER ? boundArray : target == GL_ELEMENT_ARRAY_BUFFER ? boundElements : 0;
    }

    public static boolean data(int target, int id, Buffer data) {
        if (!emulatedTarget(target)) return false; // a real buffer is bound there
        if (!isEmulated(id) && !isEmulated(bound(target))) return false;
        int buffer = isEmulated(bound(target)) ? bound(target) : id;
        if (!isEmulated(buffer)) return false;
        BUFFERS.put(buffer, copy(data));
        KeptArrays.changed(buffer);
        return true;
    }

    public static boolean data(int target, Buffer data) {
        return data(target, boundArray, data);
    }

    public static boolean dataSize(int target, long size) {
        if (!emulatedTarget(target)) return false;
        int buffer = bound(target);
        if (!isEmulated(buffer)) return false;
        BUFFERS.put(buffer, ByteBuffer.allocate((int) size).order(ByteOrder.nativeOrder()));
        KeptArrays.changed(buffer);
        return true;
    }

    /** The contents of the emulated buffer bound to {@code target}, or null when a real (or no) buffer is bound. The caller may write to them. */
    public static ByteBuffer boundData(int target) {
        int buffer = bound(target);
        if (!isEmulated(buffer)) return null;
        KeptArrays.changed(buffer); // mapped, changed in part, or unmapped after the mod wrote to it
        return BUFFERS.get(buffer);
    }

    /** {@link #boundData} for one who only reads: copies made of the buffer stay. */
    public static ByteBuffer dataToRead(int target) {
        int buffer = bound(target);
        return isEmulated(buffer) ? BUFFERS.get(buffer) : null;
    }

    /** {@code glBufferSubData}: changes part of the emulated buffer bound to {@code target}; false when there is none. What reaches past its end is left out. */
    public static boolean write(int target, long offset, Buffer data) {
        ByteBuffer dest = boundData(target);
        if (dest == null) return false;
        ByteBuffer src = data instanceof ByteBuffer b ? b.duplicate() : copy(data);
        long n = Math.min(src.remaining(), dest.capacity() - offset);
        if (offset < 0 || n <= 0) return true;
        src.limit(src.position() + (int) n);
        dest.duplicate().clear().position((int) offset).put(src);
        return true;
    }

    /** {@code glGetBufferSubData}: fills {@code out} from the emulated buffer bound to {@code target}, without moving it; false when there is none. */
    public static boolean read(int target, long offset, Buffer out) {
        ByteBuffer data = dataToRead(target);
        if (data == null) return false;
        if (offset < 0 || offset >= data.capacity()) return true;
        ByteBuffer from = data.duplicate().clear().position((int) offset).slice().order(ByteOrder.nativeOrder());
        switch (out) {
            case ByteBuffer b -> b.duplicate().put(from.limit(Math.min(from.capacity(), b.remaining())));
            case java.nio.ShortBuffer s -> s.duplicate().put(from.asShortBuffer().limit(Math.min(from.capacity() / 2, s.remaining())));
            case IntBuffer i -> i.duplicate().put(from.asIntBuffer().limit(Math.min(from.capacity() / 4, i.remaining())));
            case FloatBuffer f -> f.duplicate().put(from.asFloatBuffer().limit(Math.min(from.capacity() / 4, f.remaining())));
            case java.nio.DoubleBuffer d -> d.duplicate().put(from.asDoubleBuffer().limit(Math.min(from.capacity() / 8, d.remaining())));
            default -> { }
        }
        return true;
    }

    /** Whether {@code id} names a live emulated buffer. */
    public static boolean exists(int id) {
        return BUFFERS.containsKey(id);
    }

    /**
     * The memory of a client array, from the buffer's position on. GL keeps its address and reads at the draw: what a mod writes in between is drawn, and a
     * pointer into a buffer of many megabytes costs nothing. Only a buffer without memory of its own, or with the other byte order, is copied.
     */
    private static ByteBuffer memory(Buffer data) {
        int width = !data.isDirect() ? 0 : switch (data) {
            case ByteBuffer b -> 1;
            case java.nio.ShortBuffer s -> s.order() == ByteOrder.nativeOrder() ? 2 : 0;
            case IntBuffer i -> i.order() == ByteOrder.nativeOrder() ? 4 : 0;
            case FloatBuffer f -> f.order() == ByteOrder.nativeOrder() ? 4 : 0;
            case java.nio.DoubleBuffer d -> d.order() == ByteOrder.nativeOrder() ? 8 : 0;
            default -> 0;
        };
        if (width == 0 || !data.hasRemaining()) return copy(data);
        return org.lwjgl.system.MemoryUtil.memByteBuffer(org.lwjgl.system.MemoryUtil.memAddress(data), data.remaining() * width);
    }

    private static ByteBuffer copy(Buffer data) {
        ByteBuffer out;
        if (data instanceof FloatBuffer f) {
            out = ByteBuffer.allocate(f.remaining() * 4).order(ByteOrder.nativeOrder());
            out.asFloatBuffer().put(f.duplicate());
        } else if (data instanceof IntBuffer i) {
            out = ByteBuffer.allocate(i.remaining() * 4).order(ByteOrder.nativeOrder());
            out.asIntBuffer().put(i.duplicate());
        } else if (data instanceof java.nio.DoubleBuffer d) {
            out = ByteBuffer.allocate(d.remaining() * 8).order(ByteOrder.nativeOrder());
            out.asDoubleBuffer().put(d.duplicate());
        } else if (data instanceof java.nio.ShortBuffer sb) {
            out = ByteBuffer.allocate(sb.remaining() * 2).order(ByteOrder.nativeOrder());
            out.asShortBuffer().put(sb.duplicate());
        } else if (data instanceof ByteBuffer b) {
            out = ByteBuffer.allocate(b.remaining()).order(ByteOrder.nativeOrder());
            out.put(b.duplicate());
            out.flip();
            return out;
        } else {
            out = ByteBuffer.allocate(0);
        }
        return out;
    }

    /** {@code glClientActiveTexture} (GL_TEXTURE0 + n). Without it the lightmap's coordinates were taken for the texture's. */
    public static void clientUnit(int texture) {
        clientUnit = texture - 0x84C0;
    }

    /** Whether vertices carry their own lightmap coordinates; component {@code component} of vertex {@code index} (0 block light, 1 sky light, 0 to 240). */
    public static boolean hasLight() {
        return LIGHT.enabled && source(LIGHT) != null;
    }

    public static float lightValue(int index, int component) {
        return read(LIGHT, source(LIGHT), index, component);
    }

    /** glIsEnabled of a vertex array; the driver has none of them (the core profile answers with an error). */
    public static boolean isEnabled(int array) {
        Pointer p = selected(array);
        return p != null && p.enabled;
    }

    public static void enable(int array, boolean on) {
        Pointer p = selected(array);
        if (p != null) p.enabled = on;
    }

    /** The array a pointer or client state call means; reads ask for the texture's coordinates whatever unit is active. */
    private static Pointer selected(int array) {
        if (array != TEXTURE_COORD_ARRAY || clientUnit == 0) return pointer(array);
        return clientUnit == 1 ? LIGHT : null;
    }

    private static Pointer pointer(int array) {
        return switch (array) {
            case VERTEX_ARRAY -> VERTEX;
            case NORMAL_ARRAY -> NORMAL;
            case TEXTURE_COORD_ARRAY -> TEXCOORD;
            case COLOR_ARRAY -> COLOR;
            case EDGE_FLAG_ARRAY -> EDGE;
            case FOG_COORD_ARRAY -> FOG;
            case SECONDARY_COLOR_ARRAY -> SECONDARY;
            default -> null;
        };
    }

    public static void setPointer(int array, int size, int type, int stride, long offset) {
        Pointer p = selected(array);
        if (p == null) return;
        p.size = size;
        p.type = type;
        p.stride = stride;
        p.offset = offset;
        p.client = null;
        p.owner = null;
        p.buffer = boundArray;
    }

    public static void setPointer(int array, int size, int type, int stride, Buffer data) {
        Pointer p = selected(array);
        if (p == null) return;
        p.size = size;
        p.type = type;
        p.stride = stride;
        p.offset = 0;
        p.client = memory(data);
        p.owner = data;
        p.buffer = 0;
    }

    /**
     * {@code glInterleavedArrays}: all arrays of one vertex layout in one call. The layout's arrays go on, the others off; {@code stride} 0 means the vertices
     * lie one after another. The texture's coordinates belong to the unit {@link #clientUnit} selects.
     */
    public static void interleaved(int format, int stride, long offset) {
        interleaved(format, stride, offset, null, null);
    }

    public static void interleaved(int format, int stride, Buffer data) {
        interleaved(format, stride, 0, memory(data), data);
    }

    private static void interleaved(int format, int stride, long offset, ByteBuffer client, Buffer owner) {
        // floats of the texture coordinates, the colour (-4: four bytes), the normal and the position, in this order; the format's name says them
        int[] layout = switch (format) {
            case org.lwjgl.opengl.GL11.GL_V2F -> new int[] {0, 0, 0, 2};
            case org.lwjgl.opengl.GL11.GL_V3F -> new int[] {0, 0, 0, 3};
            case org.lwjgl.opengl.GL11.GL_C4UB_V2F -> new int[] {0, -4, 0, 2};
            case org.lwjgl.opengl.GL11.GL_C4UB_V3F -> new int[] {0, -4, 0, 3};
            case org.lwjgl.opengl.GL11.GL_C3F_V3F -> new int[] {0, 3, 0, 3};
            case org.lwjgl.opengl.GL11.GL_N3F_V3F -> new int[] {0, 0, 3, 3};
            case org.lwjgl.opengl.GL11.GL_C4F_N3F_V3F -> new int[] {0, 4, 3, 3};
            case org.lwjgl.opengl.GL11.GL_T2F_V3F -> new int[] {2, 0, 0, 3};
            case org.lwjgl.opengl.GL11.GL_T4F_V4F -> new int[] {4, 0, 0, 4};
            case org.lwjgl.opengl.GL11.GL_T2F_C4UB_V3F -> new int[] {2, -4, 0, 3};
            case org.lwjgl.opengl.GL11.GL_T2F_C3F_V3F -> new int[] {2, 3, 0, 3};
            case org.lwjgl.opengl.GL11.GL_T2F_N3F_V3F -> new int[] {2, 0, 3, 3};
            case org.lwjgl.opengl.GL11.GL_T2F_C4F_N3F_V3F -> new int[] {2, 4, 3, 3};
            case org.lwjgl.opengl.GL11.GL_T4F_C4F_N3F_V4F -> new int[] {4, 4, 3, 4};
            default -> null;
        };
        if (layout == null) return;
        int[] arrays = {TEXTURE_COORD_ARRAY, COLOR_ARRAY, NORMAL_ARRAY, VERTEX_ARRAY};
        int size = 0;
        for (int n : layout) size += n < 0 ? -n : n * 4;
        long at = offset;
        for (int i = 0; i < arrays.length; i++) {
            int n = layout[i];
            enable(arrays[i], n != 0);
            if (n == 0) continue;
            setPointer(arrays[i], Math.abs(n), n < 0 ? GL_UNSIGNED_BYTE : GL_FLOAT, stride != 0 ? stride : size, at);
            Pointer p = selected(arrays[i]);
            if (p != null && client != null) {
                p.client = client;
                p.owner = owner;
                p.buffer = 0;
            }
            at += n < 0 ? -n : n * 4;
        }
    }

    /** The arrays, the bound buffers and the selected unit, and how pixels lie in memory, as {@code glPushClientAttrib} saved them; null for a part it left out. */
    private record Saved(Pointer[] pointers, int array, int elements, int unit, int[] store) {}

    private static final java.util.ArrayDeque<Saved> SAVED = new java.util.ArrayDeque<>();
    private static final int CLIENT_PIXEL_STORE_BIT = 1, CLIENT_VERTEX_ARRAY_BIT = 2, MAX_SAVED = 16;

    /** {@code glPushClientAttrib}: the vertex arrays (GL_CLIENT_VERTEX_ARRAY_BIT) and the unpack half of the pixel store (GL_CLIENT_PIXEL_STORE_BIT). */
    public static void push(int mask) {
        if (SAVED.size() >= MAX_SAVED) return;
        int[] store = (mask & CLIENT_PIXEL_STORE_BIT) != 0 ? PixelTransfer.stored() : null;
        if ((mask & CLIENT_VERTEX_ARRAY_BIT) == 0) {
            SAVED.push(new Saved(null, 0, 0, 0, store));
            return;
        }
        Pointer[] kept = new Pointer[ALL.length];
        for (int i = 0; i < ALL.length; i++) (kept[i] = new Pointer()).set(ALL[i]);
        SAVED.push(new Saved(kept, boundArray, boundElements, clientUnit, store));
    }

    /** {@code glPopClientAttrib}. */
    public static void pop() {
        if (SAVED.isEmpty()) return;
        Saved s = SAVED.pop();
        if (s.store != null) PixelTransfer.restoreStore(s.store);
        if (s.pointers == null) return;
        for (int i = 0; i < ALL.length; i++) ALL[i].set(s.pointers[i]);
        boundArray = alive(s.array);
        boundElements = alive(s.elements);
        clientUnit = s.unit;
    }

    /** A buffer deleted since is bound nowhere. */
    private static int alive(int id) {
        return isEmulated(id) && !exists(id) ? 0 : id;
    }

    private static float read(Pointer p, ByteBuffer src, int index, int component) {
        int width = switch (p.type) {
            case GL_DOUBLE -> 8;
            case GL_FLOAT, GL_INT -> 4;
            case GL_SHORT -> 2;
            default -> 1;
        };
        int stride = p.stride != 0 ? p.stride : p.size * width;
        int at = (int) p.offset + index * stride + component * width;
        if (at < 0 || at + width > src.limit()) return 0;
        // GL maps whole numbers of the colour and normal arrays onto -1..1 (its (2c + 1) / (2^b - 1) for signed ones); positions and texture coordinates stay as they are
        boolean unit = p == NORMAL || p == COLOR || p == SECONDARY;
        return switch (p.type) {
            case GL_FLOAT -> src.getFloat(at);
            case GL_DOUBLE -> (float) src.getDouble(at);
            case GL_INT -> unit ? (float) ((2.0D * src.getInt(at) + 1.0D) / 4294967295.0D) : src.getInt(at);
            case GL_SHORT -> unit ? (2 * src.getShort(at) + 1) / 65535.0F : src.getShort(at);
            case GL_BYTE -> unit ? (2 * src.get(at) + 1) / 255.0F : src.get(at);
            case GL_UNSIGNED_BYTE -> (src.get(at) & 255) / 255.0F;
            default -> src.get(at);
        };
    }

    /** The box of the corners a call draws (min x, y, z, max x, y, z), read through the arrays as they are set now; null when there are none. */
    static float[] box(KeptArrays.Call call) {
        ByteBuffer src = source(VERTEX);
        if (src == null || call.count() <= 0) return null;
        int[] indices = call.elements() == 0 ? null : indicesOf(call.count(), call.type(), call.offset());
        int n = indices == null ? call.count() : indices.length;
        if (n == 0) return null;
        float[] box = RenderContext.emptyBox();
        for (int i = 0; i < n; i++) {
            int at = indices == null ? call.first() + i : indices[i];
            RenderContext.grow(box, read(VERTEX, src, at, 0), read(VERTEX, src, at, 1), VERTEX.size > 2 ? read(VERTEX, src, at, 2) : 0);
        }
        return box;
    }

    private static ByteBuffer source(Pointer p) {
        return p.client != null ? p.client : BUFFERS.get(p.buffer);
    }

    /** Draws arrays through the immediate-mode emulation; returns false when the arrays are not emulated ones. */
    public static boolean draw(int mode, int first, int count, Emitter out) {
        if (org.kylebeep.legacyconnector.core.glsl.UserAttributes.wanted()) {
            int[] idx = new int[Math.max(0, count)];
            for (int i = 0; i < idx.length; i++) idx[i] = first + i;
            if (org.kylebeep.legacyconnector.core.glsl.UserAttributes.draw(mode, idx, 1)) return true;
        }
        if (!VERTEX.enabled) return true;
        if (source(VERTEX) == null) return false;
        Runnable writeOut = () -> {
            out.begin(mode);
            for (int i = first; i < first + count; i++) emit(i, out);
            out.end();
        };
        if (!KeptArrays.draw(call(mode, first, count, 0, 0, 0), writeOut)) writeOut.run();
        return true;
    }

    /** What a draw reads now, or null when it is not kept: too small, no filled shape, or a part of it is no buffer object. */
    static KeptArrays.Call call(int mode, int first, int count, int elements, int type, long offset) {
        if (!KeptArrays.worth(mode, count)) return null;
        if (EDGE.enabled || FOG.enabled || SECONDARY.enabled) return null; // read too, but no part of a call
        for (Pointer p : ALL) if (p.enabled && p.client != null) return null;
        return new KeptArrays.Call(mode, first, count, elements, type, offset, array(VERTEX), array(NORMAL), array(TEXCOORD), array(COLOR), array(LIGHT));
    }

    private static KeptArrays.Array array(Pointer p) {
        return p.enabled && BUFFERS.containsKey(p.buffer) ? new KeptArrays.Array(p.buffer, p.size, p.type, p.stride, p.offset) : null;
    }

    /** {@code glDrawElements} with client-side indices: {@code type} is GL_UNSIGNED_INT, _SHORT or _BYTE. */
    public static void drawElements(int mode, Buffer indices, int type, Emitter out) {
        if (org.kylebeep.legacyconnector.core.glsl.UserAttributes.wanted()
                && org.kylebeep.legacyconnector.core.glsl.UserAttributes.draw(mode, indicesOf(indices, type), 1)) return;
        if (!VERTEX.enabled || source(VERTEX) == null || indices == null) return;
        out.begin(mode);
        if (indices instanceof IntBuffer ib) {
            for (int i = ib.position(); i < ib.limit(); i++) emit(ib.get(i), out);
        } else if (indices instanceof java.nio.ShortBuffer sb) {
            for (int i = sb.position(); i < sb.limit(); i++) emit(sb.get(i) & 0xFFFF, out);
        } else if (indices instanceof ByteBuffer bb) {
            int width = type == GL_UNSIGNED_INT ? 4 : type == GL_UNSIGNED_SHORT ? 2 : 1;
            for (int at = bb.position(); at + width <= bb.limit(); at += width) {
                emit(width == 4 ? bb.getInt(at) : width == 2 ? bb.getShort(at) & 0xFFFF : bb.get(at) & 0xFF, out);
            }
        }
        out.end();
    }

    /** {@code glDrawElements} with the indices in the bound element buffer, {@code offset} bytes in. */
    public static void drawElements(int mode, int count, int type, long offset, Emitter out) {
        if (org.kylebeep.legacyconnector.core.glsl.UserAttributes.wanted()
                && org.kylebeep.legacyconnector.core.glsl.UserAttributes.draw(mode, indicesOf(count, type, offset), 1)) return;
        ByteBuffer src = BUFFERS.get(boundElements);
        if (src == null) return;
        int width = type == GL_UNSIGNED_INT ? 4 : type == GL_UNSIGNED_SHORT ? 2 : 1;
        ByteBuffer view = src.duplicate().order(src.order());
        int start = (int) offset;
        if (start < 0 || start > view.limit()) return;
        view.position(start).limit(Math.min(view.limit(), start + count * width));
        Runnable writeOut = () -> drawElements(mode, view, type, out);
        if (!VERTEX.enabled || !KeptArrays.draw(call(mode, 0, count, boundElements, type, offset), writeOut)) writeOut.run();
    }

    /** {@code glArrayElement}: one vertex of the arrays, between glBegin and glEnd. */
    public static void element(int i, Emitter out) {
        if (VERTEX.enabled && source(VERTEX) != null) emit(i, out);
    }

    /** {@code glGetPointer} of the array {@code array}: the client memory set for it, null when it lies in a buffer object. */
    public static ByteBuffer memory(int array) {
        Pointer p = selected(array);
        return p == null || p.client == null ? null : p.client.duplicate().order(p.client.order());
    }

    private static void emit(int i, Emitter out) {
        if (COLOR.enabled) {
            ByteBuffer cs = source(COLOR);
            if (cs != null) {
                // GL clamps a colour when it is used: a signed component below 0 is 0
                out.color(Math.max(0, read(COLOR, cs, i, 0)), Math.max(0, read(COLOR, cs, i, 1)), Math.max(0, read(COLOR, cs, i, 2)), COLOR.size > 3 ? Math.max(0, read(COLOR, cs, i, 3)) : 1);
            }
        }
        if (TEXCOORD.enabled) {
            ByteBuffer ts = source(TEXCOORD);
            if (ts != null) out.texCoord(read(TEXCOORD, ts, i, 0), read(TEXCOORD, ts, i, 1));
        }
        if (EDGE.enabled) {
            ByteBuffer es = source(EDGE);
            if (es != null) out.edge(read(EDGE, es, i, 0) != 0);
        }
        if (SECONDARY.enabled) {
            ByteBuffer ss = source(SECONDARY);
            if (ss != null) out.secondary(read(SECONDARY, ss, i, 0), read(SECONDARY, ss, i, 1), read(SECONDARY, ss, i, 2));
        }
        if (FOG.enabled) {
            ByteBuffer fs = source(FOG);
            if (fs != null) out.fog(read(FOG, fs, i, 0));
        }
        if (hasLight()) out.light(lightValue(i, 0), lightValue(i, 1));
        if (NORMAL.enabled) {
            ByteBuffer ns = source(NORMAL);
            if (ns != null) out.normal(read(NORMAL, ns, i, 0), read(NORMAL, ns, i, 1), read(NORMAL, ns, i, 2));
        }
        ByteBuffer vs = source(VERTEX);
        out.vertex(read(VERTEX, vs, i, 0), read(VERTEX, vs, i, 1), VERTEX.size > 2 ? read(VERTEX, vs, i, 2) : 0);
    }

    /** Receives the vertices (the GL11 shim's immediate mode). */
    public interface Emitter {
        void begin(int mode);

        void texCoord(float u, float v);

        void color(float r, float g, float b, float a);

        void normal(float x, float y, float z);

        /** The next vertex's lightmap coordinates: block and sky light, 0 to 240. */
        default void light(float block, float sky) {}

        /** Whether the edge from the next vertex on is drawn when faces are drawn as lines. */
        default void edge(boolean drawn) {}

        /** The secondary colour and the fog coordinate from the next vertex on. */
        default void secondary(float r, float g, float b) {}

        default void fog(float at) {}

        void vertex(float x, float y, float z);

        void end();
    }
}
