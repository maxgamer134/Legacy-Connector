package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.core.glsl.LegacyDrawHook;
import org.kylebeep.legacyconnector.v1_16_5.migrate.RenderTypes1165;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * GL 1.x client-side vertex arrays as 1.16 mods use them in 1.21.1's core profile, where {@code glVertexPointer} and its kin are gone: the arrays
 * ({@code glEnableClientState}, {@code glVertexPointer}, {@code glColorPointer}, {@code glTexCoordPointer} per {@code glClientActiveTexture} unit,
 * {@code glNormalPointer}, 1.16's {@code VertexFormatElement.setupBufferState(offset, stride)}) are kept, each against the buffer bound to
 * {@code GL_ARRAY_BUFFER} when it was set or in client memory, and a raw draw ({@code glDrawArrays}, {@code glDrawElements}) with the vertex array
 * on draws them as GL did:
 * <ul>
 *   <li>the arrays become the vertex attributes of a fixed-function program for the attributes enabled (position, colour, texture unit 0, the
 *       overlay unit 1, the lightmap unit 2, normal), on a vertex array object of the layer's; an attribute the program reads that has no array
 *       enabled takes GL's current value (white, (0, 0), the normal (0, 0, 1));</li>
 *   <li>the state is the legacy render type set up around the draw, if any ({@link LegacyDrawHook}), else GL's: the texture bound to unit 0
 *       textures the draw when there are texture coordinates, and the model-view, projection, shader colour and fog are the current ones;</li>
 *   <li>client memory is read at the draw (GL read it then), copied to a stream buffer for the vertices the draw uses; quads, quad strips and
 *       polygons become triangles, triangle strips and fans (the core profile has no quads).</li>
 * </ul>
 * A mod program in use draws with its own attributes ({@code gl_Vertex} reads {@code Position}, ...), found by name. Render thread only.
 */
public final class ClientArrays1165 {
    private ClientArrays1165() {}

    public static final int GL_VERTEX_ARRAY = 0x8074, GL_NORMAL_ARRAY = 0x8075, GL_COLOR_ARRAY = 0x8076, GL_TEXTURE_COORD_ARRAY = 0x8078;
    static final int GL_QUADS = 7, GL_QUAD_STRIP = 8, GL_POLYGON = 9;
    private static final int GL_TEXTURE0 = 0x84C0, UNITS = 8;
    private static final int GL_BYTE = 0x1400, GL_UNSIGNED_BYTE = 0x1401, GL_SHORT = 0x1402, GL_UNSIGNED_SHORT = 0x1403, GL_INT = 0x1404,
            GL_UNSIGNED_INT = 0x1405, GL_FLOAT = 0x1406, GL_DOUBLE = 0x140A;

    /** One array: on or off, its layout, and where it reads: a buffer object and an offset, or client memory. */
    static final class Pointer {
        boolean enabled;
        int size = 4, type = GL_FLOAT, stride;
        long offset;
        int buffer;
        /** Client memory: the address (and the buffer object holding it, kept reachable while it is set). */
        long address;
        Buffer client;

        void set(int size, int type, int stride, long pointer, int arrayBuffer) {
            this.size = size;
            this.type = type;
            this.stride = stride;
            this.client = null;
            if (arrayBuffer != 0) {
                this.buffer = arrayBuffer;
                this.offset = pointer;
                this.address = 0;
            } else {
                this.buffer = 0;
                this.offset = 0;
                this.address = pointer;
            }
        }

        void set(int size, int type, int stride, Buffer data) {
            this.size = size;
            this.type = type;
            this.stride = stride;
            this.buffer = 0;
            this.offset = 0;
            this.client = data;
            this.address = data == null ? 0 : MemoryUtil.memAddress(data);
        }

        /** Bytes from one vertex to the next. */
        int stride() {
            return stride != 0 ? stride : size * width(type);
        }

        boolean usable() {
            return enabled && (buffer != 0 || address != 0);
        }

        void copy(Pointer o) {
            enabled = o.enabled;
            size = o.size;
            type = o.type;
            stride = o.stride;
            offset = o.offset;
            buffer = o.buffer;
            address = o.address;
            client = o.client;
        }
    }

    static final Pointer VERTEX = new Pointer(), COLOR = new Pointer(), NORMAL = new Pointer();
    static final Pointer[] TEXCOORD = new Pointer[UNITS];
    static int clientActive;

    static {
        for (int i = 0; i < UNITS; i++) TEXCOORD[i] = new Pointer();
        VERTEX.size = 4;
        NORMAL.size = 3;
    }

    /** A copy of every array's state (vertex, colour, normal, texture units), for a draw of the layer's own between a mod's pointers. */
    static Pointer[] save() {
        Pointer[] live = arrays(), copy = new Pointer[live.length + 1];
        for (int i = 0; i < live.length; i++) {
            copy[i] = new Pointer();
            copy[i].copy(live[i]);
        }
        copy[live.length] = new Pointer();
        copy[live.length].size = clientActive;
        return copy;
    }

    static void restore(Pointer[] saved) {
        Pointer[] live = arrays();
        for (int i = 0; i < live.length; i++) live[i].copy(saved[i]);
        clientActive = saved[live.length].size;
    }

    /**
     * Interleaved float vertices in client memory at {@code address}: position 3, colour 4, texture coordinate 2, normal 3 ({@link Immediate1165}),
     * as the only arrays on (unit 0's texture coordinates when {@code textured}).
     */
    static void clientArrays(long address, int stride, boolean textured, boolean normals) {
        for (Pointer p : arrays()) p.enabled = false;
        VERTEX.set(3, GL_FLOAT, stride, address, 0);
        VERTEX.enabled = true;
        COLOR.set(4, GL_FLOAT, stride, address + 12, 0);
        COLOR.enabled = true;
        TEXCOORD[0].set(2, GL_FLOAT, stride, address + 28, 0);
        TEXCOORD[0].enabled = textured;
        NORMAL.set(3, GL_FLOAT, stride, address + 36, 0);
        NORMAL.enabled = normals;
    }

    // ------------------------------------------------------------------ vertex array objects

    /**
     * The arrays are state of the bound vertex array object, as in GL 3.0: a mod that sets its pointers once with its own object bound
     * ({@code glBindVertexArray}, {@code setupBufferState}), binds object 0 and clears the arrays there, then draws later with only its object
     * bound, draws with the pointers it set. The arrays of each object the mod bound, while another is bound (0: the default object).
     */
    private static final java.util.Map<Integer, Pointer[]> OBJECTS = new java.util.HashMap<>();
    private static int boundObject;

    private static Pointer[] arrays() {
        Pointer[] a = new Pointer[3 + UNITS];
        a[0] = VERTEX;
        a[1] = COLOR;
        a[2] = NORMAL;
        System.arraycopy(TEXCOORD, 0, a, 3, UNITS);
        return a;
    }

    /** {@code glBindVertexArray}: the arrays of {@code array} become current; the real object is bound too (its generic attributes, elements). */
    public static void glBindVertexArray(int array) {
        switchObject(array);
        // the game binds its own array again only for another buffer: without this its next draw went into the mod's
        com.mojang.blaze3d.vertex.BufferUploader.invalidate();
        GL30.glBindVertexArray(array);
        ModVertexArray1165.bound(array);
    }

    static void switchObject(int array) {
        if (array == boundObject) return;
        Pointer[] current = arrays();
        Pointer[] saved = new Pointer[current.length];
        for (int i = 0; i < current.length; i++) {
            saved[i] = new Pointer();
            saved[i].copy(current[i]);
        }
        OBJECTS.put(boundObject, saved);
        Pointer[] next = OBJECTS.remove(array);
        for (int i = 0; i < current.length; i++) {
            if (next != null) {
                current[i].copy(next[i]);
            } else {
                current[i].copy(new Pointer());
            }
        }
        if (next == null) {
            VERTEX.size = 4;
            NORMAL.size = 3;
        }
        boundObject = array;
    }

    public static void glDeleteVertexArrays(int array) {
        forget(array);
        GL30.glDeleteVertexArrays(array);
    }

    public static void glDeleteVertexArrays(java.nio.IntBuffer arrays) {
        for (int i = arrays.position(); i < arrays.limit(); i++) forget(arrays.get(i));
        GL30.glDeleteVertexArrays(arrays);
    }

    public static void glDeleteVertexArrays(int[] arrays) {
        for (int a : arrays) forget(a);
        GL30.glDeleteVertexArrays(arrays);
    }

    /** A deleted object: its arrays are gone, and deleting the bound one binds 0 (GL's rule). */
    private static void forget(int array) {
        if (array == 0) return;
        if (array == boundObject) switchObject(0);
        OBJECTS.remove(array);
    }

    static int width(int type) {
        return switch (type) {
            case GL_BYTE, GL_UNSIGNED_BYTE -> 1;
            case GL_SHORT, GL_UNSIGNED_SHORT -> 2;
            case GL_DOUBLE -> 8;
            default -> 4;
        };
    }

    // ------------------------------------------------------------------ state calls

    static Pointer pointer(int array) {
        return switch (array) {
            case GL_VERTEX_ARRAY -> VERTEX;
            case GL_COLOR_ARRAY -> COLOR;
            case GL_NORMAL_ARRAY -> NORMAL;
            case GL_TEXTURE_COORD_ARRAY -> TEXCOORD[clientActive];
            default -> null;
        };
    }

    public static void glEnableClientState(int array) {
        Pointer p = pointer(array);
        if (p != null) p.enabled = true;
    }

    public static void glDisableClientState(int array) {
        Pointer p = pointer(array);
        if (p != null) p.enabled = false;
    }

    public static void glClientActiveTexture(int unit) {
        int i = unit - GL_TEXTURE0;
        if (i >= 0 && i < UNITS) clientActive = i;
    }

    private static int arrayBuffer() {
        return GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
    }

    public static void glVertexPointer(int size, int type, int stride, long pointer) {
        VERTEX.set(size, type, stride, pointer, arrayBuffer());
    }

    public static void glVertexPointer(int size, int type, int stride, ByteBuffer pointer) {
        VERTEX.set(size, type, stride, pointer);
    }

    public static void glVertexPointer(int size, int type, int stride, java.nio.FloatBuffer pointer) {
        VERTEX.set(size, type, stride, pointer);
    }

    public static void glVertexPointer(int size, int type, int stride, java.nio.ShortBuffer pointer) {
        VERTEX.set(size, type, stride, pointer);
    }

    public static void glVertexPointer(int size, int type, int stride, java.nio.IntBuffer pointer) {
        VERTEX.set(size, type, stride, pointer);
    }

    public static void glColorPointer(int size, int type, int stride, long pointer) {
        COLOR.set(size, type, stride, pointer, arrayBuffer());
    }

    public static void glColorPointer(int size, int type, int stride, ByteBuffer pointer) {
        COLOR.set(size, type, stride, pointer);
    }

    public static void glColorPointer(int size, int type, int stride, java.nio.FloatBuffer pointer) {
        COLOR.set(size, type, stride, pointer);
    }

    public static void glColorPointer(int size, int type, int stride, java.nio.ShortBuffer pointer) {
        COLOR.set(size, type, stride, pointer);
    }

    public static void glColorPointer(int size, int type, int stride, java.nio.IntBuffer pointer) {
        COLOR.set(size, type, stride, pointer);
    }

    public static void glTexCoordPointer(int size, int type, int stride, long pointer) {
        TEXCOORD[clientActive].set(size, type, stride, pointer, arrayBuffer());
    }

    public static void glTexCoordPointer(int size, int type, int stride, ByteBuffer pointer) {
        TEXCOORD[clientActive].set(size, type, stride, pointer);
    }

    public static void glTexCoordPointer(int size, int type, int stride, java.nio.FloatBuffer pointer) {
        TEXCOORD[clientActive].set(size, type, stride, pointer);
    }

    public static void glTexCoordPointer(int size, int type, int stride, java.nio.ShortBuffer pointer) {
        TEXCOORD[clientActive].set(size, type, stride, pointer);
    }

    public static void glTexCoordPointer(int size, int type, int stride, java.nio.IntBuffer pointer) {
        TEXCOORD[clientActive].set(size, type, stride, pointer);
    }

    public static void glNormalPointer(int type, int stride, long pointer) {
        NORMAL.set(3, type, stride, pointer, arrayBuffer());
    }

    public static void glNormalPointer(int type, int stride, ByteBuffer pointer) {
        NORMAL.set(3, type, stride, pointer);
    }

    public static void glNormalPointer(int type, int stride, java.nio.FloatBuffer pointer) {
        NORMAL.set(3, type, stride, pointer);
    }

    public static void glNormalPointer(int type, int stride, java.nio.ShortBuffer pointer) {
        NORMAL.set(3, type, stride, pointer);
    }

    public static void glNormalPointer(int type, int stride, java.nio.IntBuffer pointer) {
        NORMAL.set(3, type, stride, pointer);
    }

    /**
     * 1.16's {@code VertexFormatElement.setupBufferState(offset, stride)}: by the element's usage the array GL 1.x had for it (position, colour,
     * normal, texture coordinates of the element's unit), switched on and set against the bound buffer; a generic element is a generic vertex
     * attribute of its index, as 1.16 set it.
     */
    public static void setupBufferState(VertexFormatElement e, long offset, int stride) {
        int glType = e.type().glType();
        switch (e.usage()) {
            case POSITION -> {
                VERTEX.set(e.count(), glType, stride, offset, arrayBuffer());
                VERTEX.enabled = true;
            }
            case COLOR -> {
                COLOR.set(e.count(), glType, stride, offset, arrayBuffer());
                COLOR.enabled = true;
            }
            case NORMAL -> {
                NORMAL.set(3, glType, stride, offset, arrayBuffer());
                NORMAL.enabled = true;
            }
            case UV -> {
                Pointer p = TEXCOORD[Math.max(0, Math.min(UNITS - 1, e.index()))];
                p.set(e.count(), glType, stride, offset, arrayBuffer());
                p.enabled = true;
            }
            case GENERIC -> {
                ModVertexArray1165.glEnableVertexAttribArray(e.index()); // never into the game's arrays
                ModVertexArray1165.glVertexAttribPointer(e.index(), e.count(), glType, false, stride, offset);
            }
            default -> {
                // padding: nothing
            }
        }
    }

    /** 1.17 to 1.18.2's {@code VertexFormatElement.clearBufferState(index)}: the element's vertex attribute off. */
    public static void clearBufferState(VertexFormatElement e, int index) {
        com.mojang.blaze3d.platform.GlStateManager._disableVertexAttribArray(index);
    }

    /** 1.16's {@code VertexFormatElement.clearBufferState()}: the element's array off again. */
    public static void clearBufferState(VertexFormatElement e) {
        switch (e.usage()) {
            case POSITION -> VERTEX.enabled = false;
            case COLOR -> COLOR.enabled = false;
            case NORMAL -> NORMAL.enabled = false;
            case UV -> TEXCOORD[Math.max(0, Math.min(UNITS - 1, e.index()))].enabled = false;
            case GENERIC -> ModVertexArray1165.glDisableVertexAttribArray(e.index());
            default -> {}
        }
    }

    // ------------------------------------------------------------------ the format a draw is made with

    /** The attributes of the arrays on now, in the order 1.21.1's entity format has them (position, colour, uv0, uv1, uv2, normal). */
    static List<String> enabledNames() {
        List<String> names = new ArrayList<>(6);
        names.add("Position");
        if (COLOR.usable()) names.add("Color");
        if (TEXCOORD[0].usable()) names.add("UV0");
        if (TEXCOORD[1].usable()) names.add("UV1");
        if (TEXCOORD[2].usable()) names.add("UV2");
        if (NORMAL.usable()) names.add("Normal");
        return names;
    }

    private static final List<VertexFormat> DEFAULTS = List.of(DefaultVertexFormat.POSITION, DefaultVertexFormat.POSITION_COLOR,
            DefaultVertexFormat.POSITION_TEX, DefaultVertexFormat.POSITION_TEX_COLOR, DefaultVertexFormat.POSITION_COLOR_LIGHTMAP,
            DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, DefaultVertexFormat.POSITION_COLOR_NORMAL, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
            DefaultVertexFormat.BLOCK, DefaultVertexFormat.NEW_ENTITY);
    private static final java.util.Map<List<String>, VertexFormat> FORMATS = new java.util.concurrent.ConcurrentHashMap<>();

    /** A format with exactly these attributes: the game's own when one has them (its order), else one in the entity format's order. */
    static VertexFormat formatOf(List<String> names) {
        return FORMATS.computeIfAbsent(List.copyOf(names), n -> {
            for (VertexFormat f : DEFAULTS) {
                if (f.getElementAttributeNames().size() == n.size() && f.getElementAttributeNames().containsAll(n)) return f;
            }
            VertexFormat.Builder b = VertexFormat.builder();
            for (String name : n) b.add(name, element(name));
            return b.build();
        });
    }

    static VertexFormatElement element(String name) {
        return switch (name) {
            case "Color" -> VertexFormatElement.COLOR;
            case "UV0" -> VertexFormatElement.UV0;
            case "UV1" -> VertexFormatElement.UV1;
            case "UV2" -> VertexFormatElement.UV2;
            case "Normal" -> VertexFormatElement.NORMAL;
            default -> VertexFormatElement.POSITION;
        };
    }

    static Pointer pointerOf(String name) {
        return switch (name) {
            case "Color" -> COLOR;
            case "UV0" -> TEXCOORD[0];
            case "UV1" -> TEXCOORD[1];
            case "UV2" -> TEXCOORD[2];
            case "Normal" -> NORMAL;
            default -> VERTEX;
        };
    }

    // ------------------------------------------------------------------ primitives the core profile does not have

    /** The core-profile mode a legacy mode draws as: quads as triangles (indexed), a quad strip as a triangle strip, a polygon as a fan. */
    static int coreMode(int mode) {
        return switch (mode) {
            case GL_QUADS -> GL11.GL_TRIANGLES;
            case GL_QUAD_STRIP -> GL11.GL_TRIANGLE_STRIP;
            case GL_POLYGON -> GL11.GL_TRIANGLE_FAN;
            default -> mode;
        };
    }

    /** Quads given by four indices each as two triangles each (0 1 2, 2 3 0, as 1.21.1's quad index buffer); a partial quad at the end is dropped. */
    static int[] quadsAsTriangles(int[] quads) {
        int n = quads.length / 4;
        int[] out = new int[n * 6];
        for (int q = 0; q < n; q++) {
            int a = quads[q * 4], b = quads[q * 4 + 1], c = quads[q * 4 + 2], d = quads[q * 4 + 3];
            int o = q * 6;
            out[o] = a;
            out[o + 1] = b;
            out[o + 2] = c;
            out[o + 3] = c;
            out[o + 4] = d;
            out[o + 5] = a;
        }
        return out;
    }

    // ------------------------------------------------------------------ draws

    private static int vao, streamArray, streamElements;
    private static boolean failed;

    /** Whether a raw draw now is a draw of client arrays (the vertex array is on). */
    public static boolean active() {
        return VERTEX.usable();
    }

    /** {@code glDrawArrays} of the arrays; false when the vertex array is off (the call is GL's own). */
    public static boolean drawArrays(int mode, int first, int count) {
        if (!active() || count <= 0) return active();
        int[] indices = null;
        if (mode == GL_QUADS) {
            int[] quads = new int[count - count % 4];
            for (int i = 0; i < quads.length; i++) quads[i] = first + i;
            indices = quadsAsTriangles(quads);
        }
        draw(mode, first, first + count, count, indices);
        return true;
    }

    /** {@code glDrawElements} with {@code indices} an offset into the bound element buffer, or client memory when none is bound. */
    public static boolean drawElements(int mode, int count, int type, long indices) {
        if (!active() || count <= 0) return active();
        int elements = GL11.glGetInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        int[] read;
        int bytes = count * width(type);
        ByteBuffer src = MemoryUtil.memAlloc(bytes);
        try {
            if (elements != 0) {
                GL15.glGetBufferSubData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, src);
            } else {
                if (indices == 0) return true;
                MemoryUtil.memCopy(indices, MemoryUtil.memAddress(src), bytes);
            }
            read = readIndices(src, count, type);
        } finally {
            MemoryUtil.memFree(src);
        }
        drawIndexed(mode, read);
        return true;
    }

    /** {@code glDrawElements} with the indices in client memory. */
    public static boolean drawElements(int mode, int type, ByteBuffer indices) {
        if (!active()) return false;
        if (indices == null) return true;
        drawIndexed(mode, readIndices(indices.slice().order(ByteOrder.nativeOrder()), indices.remaining() / width(type), type));
        return true;
    }

    public static boolean drawElements(int mode, ByteBuffer indices) {
        return drawElements(mode, GL_UNSIGNED_BYTE, indices);
    }

    public static boolean drawElements(int mode, java.nio.ShortBuffer indices) {
        if (!active()) return false;
        if (indices == null) return true;
        int[] read = new int[indices.remaining()];
        for (int i = 0; i < read.length; i++) read[i] = indices.get(indices.position() + i) & 0xFFFF;
        drawIndexed(mode, read);
        return true;
    }

    public static boolean drawElements(int mode, java.nio.IntBuffer indices) {
        if (!active()) return false;
        if (indices == null) return true;
        int[] read = new int[indices.remaining()];
        for (int i = 0; i < read.length; i++) read[i] = indices.get(indices.position() + i);
        drawIndexed(mode, read);
        return true;
    }

    static int[] readIndices(ByteBuffer src, int count, int type) {
        int w = width(type);
        int n = Math.min(count, src.remaining() / w);
        int[] out = new int[n];
        int base = src.position();
        for (int i = 0; i < n; i++) {
            int at = base + i * w;
            out[i] = w == 4 ? src.getInt(at) : w == 2 ? src.getShort(at) & 0xFFFF : src.get(at) & 0xFF;
        }
        return out;
    }

    private static void drawIndexed(int mode, int[] indices) {
        if (indices.length == 0) return;
        int min = Integer.MAX_VALUE, max = -1;
        for (int i : indices) {
            min = Math.min(min, i);
            max = Math.max(max, i);
        }
        draw(mode, min, max + 1, indices.length, mode == GL_QUADS ? quadsAsTriangles(indices) : indices);
    }

    /**
     * Draws vertices {@code [from, to)} as {@code mode}: {@code count} of them in order from {@code from}, or the {@code indices} given (absolute
     * vertex numbers).
     */
    private static void draw(int mode, int from, int to, int count, int[] indices) {
        if (failed) return;
        try {
            drawNow(mode, from, to, count, indices);
        } catch (RuntimeException | LinkageError e) {
            failed = true;
            org.slf4j.LoggerFactory.getLogger("legacyconnector").warn("Legacy Connector: client-side vertex arrays of a 1.16 mod could not be drawn; "
                    + "such draws are skipped from now on", e);
        }
    }

    private static void drawNow(int mode, int from, int to, int count, int[] indices) {
        List<String> names = enabledNames();
        int program = RawPrograms1165.currentProgram();
        ShaderInstance shader = null;
        VertexFormat format = formatOf(names);
        if (program == 0) {
            shader = shaderFor(format);
            if (shader == null) return; // nothing the arrays can be drawn with (no fixed-function program): skipped, as a failed draw would be
        }
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevArray = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        if (vao == 0) {
            vao = GL30.glGenVertexArrays();
            streamArray = GL15.glGenBuffers();
            streamElements = GL15.glGenBuffers();
        }
        GL30.glBindVertexArray(vao);
        try {
            List<String> attributes = program == 0 ? format.getElementAttributeNames() : List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal");
            for (int i = 0; i < Math.max(16, attributes.size()); i++) GL20.glDisableVertexAttribArray(i);
            for (int i = 0; i < attributes.size(); i++) {
                String name = attributes.get(i);
                int location = program == 0 ? i : GL20.glGetAttribLocation(program, name);
                if (location < 0) continue;
                attribute(location, name, pointerOf(name), from, to);
            }
            int coreMode = coreMode(mode);
            // the colour array off: GL coloured the vertices with its current colour (GlCurrentColour), restored in the finally below
            if (!pointerOf("Color").usable()) org.kylebeep.legacyconnector.core.glsl.GlCurrentColour.applyCurrent();
            if (shader != null) {
                shader.setDefaultUniforms(vertexMode(coreMode), new Matrix4f(RenderSystem.getModelViewMatrix()),
                        new Matrix4f(RenderSystem.getProjectionMatrix()), Minecraft.getInstance().getWindow());
                shader.apply();
            }
            org.kylebeep.legacyconnector.client.WorldLastDepth.using();
            if (indices == null) {
                GL11.glDrawArrays(coreMode, from, count);
            } else {
                ByteBuffer ib = MemoryUtil.memAlloc(indices.length * 4);
                try {
                    ib.asIntBuffer().put(indices);
                    GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, streamElements);
                    GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, ib, GL15.GL_STREAM_DRAW);
                } finally {
                    MemoryUtil.memFree(ib);
                }
                GL11.glDrawElements(coreMode, indices.length, GL_UNSIGNED_INT, 0L);
            }
            if (shader != null) shader.clear();
        } finally {
            org.kylebeep.legacyconnector.core.glsl.GlCurrentColour.afterDraw();
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevArray);
        }
    }

    /** The program for the arrays: the legacy render type's around the draw, else the fixed-function program configured from GL's state. */
    private static ShaderInstance shaderFor(VertexFormat format) {
        if (LegacyDrawHook.beforeDraw(format)) return RenderSystem.getShader();
        // GL sampled the texture bound to unit 0 then
        int active = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL_TEXTURE0);
        int texture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GlStateManager._activeTexture(active);
        RenderSystem.setShaderTexture(0, texture);
        return RenderTypes1165.plainProgram(format);
    }

    private static VertexFormat.Mode vertexMode(int coreMode) {
        return switch (coreMode) {
            case GL11.GL_LINES -> VertexFormat.Mode.DEBUG_LINES;
            case GL11.GL_LINE_STRIP -> VertexFormat.Mode.DEBUG_LINE_STRIP;
            case GL11.GL_TRIANGLE_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP;
            case GL11.GL_TRIANGLE_FAN -> VertexFormat.Mode.TRIANGLE_FAN;
            default -> VertexFormat.Mode.TRIANGLES;
        };
    }

    /** Attribute {@code location} from the array behind {@code name}, or GL's current value when that array is off. */
    private static void attribute(int location, String name, Pointer p, int from, int to) {
        boolean integer = name.equals("UV1") || name.equals("UV2");
        if (!p.usable()) {
            switch (name) {
                case "Color" -> GL20.glVertexAttrib4f(location, 1, 1, 1, 1);
                case "Normal" -> GL20.glVertexAttrib3f(location, 0, 0, 1);
                case "UV1" -> GL30.glVertexAttribI2i(location, 0, 10); // no overlay (OverlayTexture.NO_OVERLAY)
                case "UV2" -> GL30.glVertexAttribI2i(location, 240, 240); // full light
                default -> GL20.glVertexAttrib4f(location, 0, 0, 0, 1);
            }
            return;
        }
        long offset;
        if (p.buffer != 0) {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, p.buffer);
            offset = p.offset;
        } else {
            // client memory: the vertices [from, to) copied at the same offsets (the draw's vertex numbers stay)
            int stride = p.stride();
            long first = (long) from * stride;
            long bytes = (long) (to - 1) * stride + (long) p.size * width(p.type) - first;
            if (bytes <= 0) return;
            ByteBuffer copy = MemoryUtil.memByteBuffer(p.address + first, (int) bytes);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, streamArray(p));
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, first + bytes, GL15.GL_STREAM_DRAW);
            GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, first, copy);
            offset = 0;
        }
        GL20.glEnableVertexAttribArray(location);
        int stride = p.stride == 0 ? p.size * width(p.type) : p.stride;
        if (integer && p.type != GL_FLOAT && p.type != GL_DOUBLE) {
            GL30.glVertexAttribIPointer(location, Math.min(2, p.size), p.type, stride, offset);
        } else {
            boolean normalized = (name.equals("Color") || name.equals("Normal")) && p.type != GL_FLOAT && p.type != GL_DOUBLE;
            GL20.glVertexAttribPointer(location, name.equals("Normal") ? 3 : p.size, p.type, normalized, stride, offset);
        }
    }

    /** A stream buffer per array that reads client memory (several may in one draw). */
    private static final java.util.Map<Pointer, Integer> STREAMS = new java.util.IdentityHashMap<>();

    private static int streamArray(Pointer p) {
        if (p == VERTEX) return streamArray;
        return STREAMS.computeIfAbsent(p, k -> GL15.glGenBuffers());
    }
}
