package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.kylebeep.legacyconnector.core.glsl.OldGlTextures;
import org.kylebeep.legacyconnector.core.glsl.RenderModes;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;

/**
 * GL 1.x's drawing of pixels at the raster position: {@code glRasterPos}, {@code glWindowPos}, {@code glPixelZoom}, {@code glDrawPixels},
 * {@code glCopyPixels} and {@code glBitmap} (GL 2.1 sections 2.13, 3.6.4, 3.7 and 4.3). The core profile has none: the pixels become a texture and a
 * small program of the layer's own draws them with the depth, blend, alpha and mask state the legacy code set. The fog and the texture at the raster
 * position are left out. Render thread only.
 */
public final class PixelDraws {
    /** Window coordinates and the clip w, the colour it was set with, whether it lies in the view. */
    private static final float[] AT = {0, 0, 0, 1}, COLOUR = {1, 1, 1, 1};
    private static boolean valid = true;
    private static float zoomX = 1, zoomY = 1;

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render");

    private PixelDraws() {}

    public static float[] position() {
        return AT.clone();
    }

    public static float[] colour() {
        return COLOUR.clone();
    }

    /** Values for a query, or NaN for a name that is not one of these. */
    public static float get(int pname) {
        return pname == GL11.GL_ZOOM_X ? zoomX : pname == GL11.GL_ZOOM_Y ? zoomY : pname == GL11.GL_CURRENT_RASTER_POSITION_VALID ? valid ? 1 : 0 : Float.NaN;
    }

    static void restore(float[] position, float[] colour, boolean ok) {
        System.arraycopy(position, 0, AT, 0, 4);
        System.arraycopy(colour, 0, COLOUR, 0, 4);
        valid = ok;
    }

    public static void zoom(float x, float y) {
        zoomX = x;
        zoomY = y;
    }

    public static void rasterPos(double x, double y, double z, double w) {
        if (!RenderSystem.isOnRenderThread()) return;
        Matrix4f modelView = new Matrix4f(), projection = new Matrix4f();
        if (!RenderContext.legacyViewMatrices(modelView, projection)) {
            modelView.set(RenderSystem.getModelViewMatrix());
            projection.set(RenderSystem.getProjectionMatrix());
        }
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        float[] range = new float[2];
        GL11.glGetFloatv(GL11.GL_DEPTH_RANGE, range);
        RenderContext.currentColor(FloatBuffer.wrap(COLOUR));
        valid = place(projection.mul(modelView), viewport, range, x, y, z, w, AT);
    }

    /** Puts the window coordinates of an object position in {@code out}; false (and no change) when it lies outside the view. */
    static boolean place(Matrix4f toClip, int[] viewport, float[] range, double x, double y, double z, double w, float[] out) {
        Vector4f c = toClip.transform(new Vector4f((float) x, (float) y, (float) z, (float) w));
        if (!(c.w > 0) || Math.abs(c.x) > c.w || Math.abs(c.y) > c.w || Math.abs(c.z) > c.w) return false;
        out[0] = viewport[0] + (c.x / c.w + 1) * 0.5F * viewport[2];
        out[1] = viewport[1] + (c.y / c.w + 1) * 0.5F * viewport[3];
        out[2] = range[0] + (c.z / c.w + 1) * 0.5F * (range[1] - range[0]);
        out[3] = c.w;
        return true;
    }

    /** {@code glWindowPos}: the window coordinates themselves, past the matrices and never outside the view. */
    public static void windowPos(double x, double y, double z) {
        if (!RenderSystem.isOnRenderThread()) return;
        float[] range = new float[2];
        GL11.glGetFloatv(GL11.GL_DEPTH_RANGE, range);
        RenderContext.currentColor(FloatBuffer.wrap(COLOUR));
        AT[0] = (float) x;
        AT[1] = (float) y;
        AT[2] = range[0] + (float) Math.max(0, Math.min(1, z)) * (range[1] - range[0]);
        AT[3] = 1;
        valid = true;
    }

    // ------------------------------------------------------------------ the three draws

    private static final int IMAGE = 0, DEPTH = 1, BITS = 2, STENCIL = 3;

    public static void draw(int width, int height, int format, int type, ByteBuffer data) {
        if (!RenderSystem.isOnRenderThread() || !valid || width <= 0 || height <= 0) return;
        if (taken(GL11.GL_DRAW_PIXEL_TOKEN)) return;
        float[] pixels = PixelTransfer.read(data, width, height, format, type, PixelTransfer.Store.current());
        if (pixels != null) draw(pixels, width, height, format == GL11.GL_DEPTH_COMPONENT ? DEPTH : format == GL11.GL_STENCIL_INDEX ? STENCIL : IMAGE, AT[0], AT[1], zoomX, zoomY);
    }

    public static void bitmap(int width, int height, float originX, float originY, float moveX, float moveY, ByteBuffer data) {
        if (!RenderSystem.isOnRenderThread() || !valid) return;
        if (!taken(GL11.GL_BITMAP_TOKEN) && data != null && width > 0 && height > 0) {
            float[] bits = PixelTransfer.bits(data, width, height, PixelTransfer.Store.current());
            if (bits != null) draw(bits, width, height, BITS, AT[0] - originX, AT[1] - originY, 1, 1);
        }
        AT[0] += moveX;
        AT[1] += moveY;
    }

    public static void copy(int x, int y, int width, int height, int what) {
        if (!RenderSystem.isOnRenderThread() || !valid || width <= 0 || height <= 0) return;
        int kind = what == GL11.GL_COLOR ? IMAGE : what == GL11.GL_DEPTH ? DEPTH : what == GL11.GL_STENCIL ? STENCIL : -1;
        if (kind < 0 || taken(GL11.GL_COPY_PIXEL_TOKEN)) return;
        ByteBuffer read = read(x, y, width, height, kind);
        try {
            float[] pixels = PixelTransfer.read(read, width, height, kind == IMAGE ? GL11.GL_RGBA : kind == DEPTH ? GL11.GL_DEPTH_COMPONENT : GL11.GL_STENCIL_INDEX,
                    kind == STENCIL ? GL11.GL_UNSIGNED_BYTE : GL11.GL_FLOAT, new PixelTransfer.Store(1, 0, 0, 0, false, false));
            if (pixels != null) draw(pixels, width, height, kind, AT[0], AT[1], zoomX, zoomY);
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(read);
        }
    }

    /** The colours in the frame as four floats each, before any transfer. */
    public static float[] readColours(int x, int y, int width, int height) {
        ByteBuffer read = read(x, y, width, height, IMAGE);
        float[] out = new float[width * height * 4];
        read.asFloatBuffer().get(out);
        org.lwjgl.system.MemoryUtil.memFree(read);
        return out;
    }

    /** The same for the depths and the stencil values: one to a pixel, in the first of its four. */
    public static float[] readValues(int x, int y, int width, int height, boolean depth) {
        if (depth) org.kylebeep.legacyconnector.client.WorldLastDepth.using();
        ByteBuffer read = read(x, y, width, height, depth ? DEPTH : STENCIL);
        float[] out = new float[width * height * 4];
        for (int i = 0; i < width * height; i++) out[i * 4] = depth ? read.getFloat(i * 4) : read.get(i) & 0xFF;
        org.lwjgl.system.MemoryUtil.memFree(read);
        return out;
    }

    /** 1 for a texture format of depths, 0 for one of colours, -1 for depth and stencil in one, which the driver copies as it is. */
    static int depthFormat(int internalFormat) {
        return switch (internalFormat) {
            case GL11.GL_DEPTH_COMPONENT, GL14.GL_DEPTH_COMPONENT16, GL14.GL_DEPTH_COMPONENT24, GL14.GL_DEPTH_COMPONENT32, GL30.GL_DEPTH_COMPONENT32F -> 1;
            case GL30.GL_DEPTH_STENCIL, GL30.GL_DEPTH24_STENCIL8, GL30.GL_DEPTH32F_STENCIL8 -> -1;
            default -> 0;
        };
    }

    /**
     * {@code glCopyTexImage} (whole) and {@code glCopyTexSubImage}: their pixels take the way of {@code glCopyPixels} (GL 2.1 section 3.8.2), so through
     * {@code glPixelTransfer} and the maps. False while nothing of them is set: then the driver copies.
     */
    public static boolean copyTexture(int dimensions, boolean whole, int target, int level, int internalFormat, int toX, int toY, int toZ, int x, int y, int width, int height, int border) {
        boolean depths = PixelTransfer.changes(GL11.GL_DEPTH_COMPONENT);
        if (!depths && !PixelTransfer.active() || width <= 0 || height <= 0 || border != 0) return false;
        int kind = depthFormat(whole ? internalFormat : GL11.glGetTexLevelParameteri(target, level, GL11.GL_TEXTURE_INTERNAL_FORMAT));
        if (kind < 0 || !(kind == 1 ? depths : PixelTransfer.active())) return false;
        PixelTransfer.Upload u = PixelTransfer.copied(kind == 1 ? readValues(x, y, width, height, true) : readColours(x, y, width, height), kind == 1);
        int buffer = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        int[] names = {GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_SWAP_BYTES,
            GL12.GL_UNPACK_SKIP_IMAGES, GL12.GL_UNPACK_IMAGE_HEIGHT};
        int[] was = new int[names.length];
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
        for (int i = 0; i < names.length; i++) {
            was[i] = GL11.glGetInteger(names[i]);
            GL11.glPixelStorei(names[i], i == 0 ? 4 : 0);
        }
        if (dimensions == 1 && whole) OldGlTextures.glTexImage1D(target, level, internalFormat, width, 0, u.format(), u.type(), u.pixels());
        else if (dimensions == 1) OldGlTextures.glTexSubImage1D(target, level, toX, width, u.format(), u.type(), u.pixels());
        else if (dimensions == 3) OldGlTextures.glTexSubImage3D(target, level, toX, toY, toZ, width, height, 1, u.format(), u.type(), u.pixels());
        else if (whole) OldGlTextures.glTexImage2D(target, level, internalFormat, width, height, 0, u.format(), u.type(), u.pixels());
        else OldGlTextures.glTexSubImage2D(target, level, toX, toY, width, height, u.format(), u.type(), u.pixels());
        for (int i = 0; i < names.length; i++) GL11.glPixelStorei(names[i], was[i]);
        GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, buffer);
        return true;
    }

    /** What is drawn so far, its rows one after another: floats, or bytes for the stencil. The caller frees it. */
    private static ByteBuffer read(int x, int y, int width, int height, int kind) {
        RenderContext.mcc$beforeTargetChange();
        ByteBuffer read = org.lwjgl.system.MemoryUtil.memAlloc(width * height * (kind == STENCIL ? 1 : kind == DEPTH ? 4 : 16));
        int pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        int[] names = {GL11.GL_PACK_ALIGNMENT, GL11.GL_PACK_ROW_LENGTH, GL11.GL_PACK_SKIP_ROWS, GL11.GL_PACK_SKIP_PIXELS, GL11.GL_PACK_SWAP_BYTES};
        int[] was = new int[names.length];
        for (int i = 0; i < names.length; i++) {
            was[i] = GL11.glGetInteger(names[i]);
            GL11.glPixelStorei(names[i], i == 0 ? 1 : 0);
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        GL11.glReadPixels(x, y, width, height, kind == IMAGE ? GL11.GL_RGBA : kind == DEPTH ? GL11.GL_DEPTH_COMPONENT : GL11.GL_STENCIL_INDEX,
                kind == STENCIL ? GL11.GL_UNSIGNED_BYTE : GL11.GL_FLOAT, read);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pack);
        for (int i = 0; i < names.length; i++) GL11.glPixelStorei(names[i], was[i]);
        return read;
    }

    private static boolean taken(int token) {
        return RenderModes.raster(token, AT[0], AT[1], AT[2], AT[3], COLOUR);
    }

    /** The bytes from {@code offset} on of the pixel buffer object bound for uploads; null without one. */
    public static ByteBuffer unpackBuffer(long offset) {
        if (!RenderSystem.isOnRenderThread() || GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING) == 0) return null;
        int size = GL15.glGetBufferParameteri(GL21.GL_PIXEL_UNPACK_BUFFER, GL15.GL_BUFFER_SIZE);
        if (offset < 0 || offset >= size) return null;
        ByteBuffer out = ByteBuffer.allocateDirect((int) (size - offset)).order(java.nio.ByteOrder.nativeOrder());
        GL15.glGetBufferSubData(GL21.GL_PIXEL_UNPACK_BUFFER, offset, out);
        return out;
    }

    /** Writes to the pixel buffer object bound for reading back; false without one. */
    public static boolean packBuffer(long offset, ByteBuffer data) {
        if (!RenderSystem.isOnRenderThread() || GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) == 0) return false;
        ByteBuffer direct = data.isDirect() ? data : ByteBuffer.allocateDirect(data.remaining()).put(data.duplicate()).flip();
        GL15.glBufferSubData(GL21.GL_PIXEL_PACK_BUFFER, offset, direct);
        return true;
    }

    // ------------------------------------------------------------------ drawing

    private static final String VERTEX = """
            #version 150
            uniform vec4 Corners;
            uniform float Depth;
            void main() {
                vec2 corner = vec2(gl_VertexID & 1, gl_VertexID >> 1);
                gl_Position = vec4(mix(Corners.xy, Corners.zw, corner), Depth, 1.0);
            }
            """;
    private static final String FRAGMENT = """
            #version 150
            uniform sampler2D Image;
            uniform vec4 Place;
            uniform vec4 Colour;
            uniform vec2 Alpha;
            uniform int Kind;
            uniform int Bit;
            out vec4 fragColor;
            bool passes(float a) {
                int f = int(Alpha.x + 0.5) - 512;
                return f == 7 || f == 1 && a < Alpha.y || f == 2 && a == Alpha.y || f == 3 && a <= Alpha.y || f == 4 && a > Alpha.y
                        || f == 5 && a != Alpha.y || f == 6 && a >= Alpha.y;
            }
            void main() {
                ivec2 at = ivec2(floor((gl_FragCoord.xy - Place.xy) / Place.zw));
                vec4 texel = texelFetch(Image, clamp(at, ivec2(0), textureSize(Image, 0) - 1), 0);
                gl_FragDepth = Kind == 1 ? texel.r : gl_FragCoord.z;
                if (Kind == 2 && texel.r < 0.5) discard;
                if (Kind == 3 && (int(texel.r + 0.5) >> Bit & 1) == 0) discard;
                vec4 colour = Kind == 0 ? texel : Colour;
                if (Kind != 3 && !passes(colour.a)) discard;
                fragColor = colour;
            }
            """;
    private static int program = -1, vertexArray;

    private static int program() {
        if (program >= 0) return program;
        int made = GL20.glCreateProgram();
        int[] parts = {GL20.glCreateShader(GL20.GL_VERTEX_SHADER), GL20.glCreateShader(GL20.GL_FRAGMENT_SHADER)};
        GL20.glShaderSource(parts[0], VERTEX);
        GL20.glShaderSource(parts[1], FRAGMENT);
        for (int part : parts) {
            GL20.glCompileShader(part);
            GL20.glAttachShader(made, part);
        }
        GL20.glLinkProgram(made);
        if (GL20.glGetProgrami(made, GL20.GL_LINK_STATUS) == 0) {
            LOG.warn("The program that draws pixels at the raster position did not link: {} {}",
                    GL20.glGetProgramInfoLog(made), GL20.glGetShaderInfoLog(parts[1]));
            GL20.glDeleteProgram(made);
            made = 0;
        } else {
            vertexArray = GL30.glGenVertexArrays();
        }
        for (int part : parts) GL20.glDeleteShader(part);
        return program = made;
    }

    private static void draw(float[] pixels, int width, int height, int kind, float x, float y, float zx, float zy) {
        int use = program();
        if (use == 0 || zx == 0 || zy == 0) return;
        RenderContext.mcc$beforeTargetChange(); // what was drawn before lies under it
        RenderContext.State s = RenderContext.state();
        int[] store = {GL11.GL_UNPACK_ALIGNMENT, GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL11.GL_UNPACK_SWAP_BYTES};
        int[] stored = new int[store.length];
        int oldProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), oldArray = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int oldTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D), oldUnpack = GL11.glGetInteger(GL21.GL_PIXEL_UNPACK_BUFFER_BINDING);
        int unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0;
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean stencil = GL11.glIsEnabled(GL11.GL_STENCIL_TEST);
        int func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        int[] factors = {GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), GL11.glGetInteger(GL14.GL_BLEND_DST_RGB), GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
            GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA)};
        int[] colourMask = new int[4];
        GL11.glGetIntegerv(GL11.GL_COLOR_WRITEMASK, colourMask);
        boolean depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        float[] range = new float[2];
        GL11.glGetFloatv(GL11.GL_DEPTH_RANGE, range);
        int texture = GL11.glGenTextures();
        FloatBuffer data = org.lwjgl.system.MemoryUtil.memAllocFloat(pixels.length);
        try {
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            for (int i = 0; i < store.length; i++) {
                stored[i] = GL11.glGetInteger(store[i]);
                GL11.glPixelStorei(store[i], i == 0 ? 4 : 0);
            }
            data.put(0, pixels);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA32F, width, height, 0, GL11.GL_RGBA, GL11.GL_FLOAT, data);

            toggle(GL11.GL_BLEND, kind != STENCIL && s.blend);
            if (s.blend) GL11.glBlendFunc(s.blendSrc, s.blendDst);
            toggle(GL11.GL_DEPTH_TEST, kind != STENCIL && s.legacyDepthTest);
            GL11.glDepthFunc(s.depthFunc);
            GL11.glDepthMask(kind != STENCIL && s.depthWrite);
            int c = kind == STENCIL ? 0 : s.colorWrite;
            GL11.glColorMask((c & 1) != 0, (c & 2) != 0, (c & 4) != 0, (c & 8) != 0);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL20.glUseProgram(use);
            GL30.glBindVertexArray(vertexArray);
            GL20.glUniform1i(GL20.glGetUniformLocation(use, "Image"), unit);
            GL20.glUniform4f(GL20.glGetUniformLocation(use, "Corners"), clip(x, viewport[0], viewport[2]), clip(y, viewport[1], viewport[3]),
                    clip(x + zx * width, viewport[0], viewport[2]), clip(y + zy * height, viewport[1], viewport[3]));
            GL20.glUniform1f(GL20.glGetUniformLocation(use, "Depth"), range[0] == range[1] ? 0 : (AT[2] - range[0]) / (range[1] - range[0]) * 2 - 1);
            GL20.glUniform4f(GL20.glGetUniformLocation(use, "Place"), x, y, zx, zy);
            GL20.glUniform4f(GL20.glGetUniformLocation(use, "Colour"), COLOUR[0], COLOUR[1], COLOUR[2], COLOUR[3]);
            GL20.glUniform2f(GL20.glGetUniformLocation(use, "Alpha"), s.alphaTest ? s.alphaFunc : GL11.GL_ALWAYS, s.alphaRef);
            GL20.glUniform1i(GL20.glGetUniformLocation(use, "Kind"), kind);
            if (kind == STENCIL) stencil(use);
            else GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        } finally {
            org.lwjgl.system.MemoryUtil.memFree(data);
            GL20.glUseProgram(oldProgram);
            GL30.glBindVertexArray(oldArray);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, oldTexture);
            GL11.glDeleteTextures(texture);
            for (int i = 0; i < store.length; i++) GL11.glPixelStorei(store[i], stored[i]);
            GL15.glBindBuffer(GL21.GL_PIXEL_UNPACK_BUFFER, oldUnpack);
            toggle(GL11.GL_BLEND, blend);
            GL14.glBlendFuncSeparate(factors[0], factors[1], factors[2], factors[3]);
            toggle(GL11.GL_DEPTH_TEST, depth);
            toggle(GL11.GL_CULL_FACE, cull);
            toggle(GL11.GL_STENCIL_TEST, stencil);
            GL11.glDepthFunc(func);
            GL11.glDepthMask(depthMask);
            GL11.glColorMask(colourMask[0] != 0, colourMask[1] != 0, colourMask[2] != 0, colourMask[3] != 0);
        }
    }

    /** A program cannot write a stencil value: each bit is cleared under the whole rectangle, then set where the picture has it. The stencil mask stays in force. */
    private static void stencil(int use) {
        int mask = GL11.glGetInteger(GL11.GL_STENCIL_WRITEMASK), func = GL11.glGetInteger(GL11.GL_STENCIL_FUNC), ref = GL11.glGetInteger(GL11.GL_STENCIL_REF);
        int read = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK), fail = GL11.glGetInteger(GL11.GL_STENCIL_FAIL);
        int depthFail = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_FAIL), pass = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_PASS);
        GL11.glEnable(GL11.GL_STENCIL_TEST);
        GL11.glStencilOp(GL11.GL_REPLACE, GL11.GL_REPLACE, GL11.GL_REPLACE);
        GL20.glUniform1i(GL20.glGetUniformLocation(use, "Kind"), IMAGE);
        GL20.glUniform2f(GL20.glGetUniformLocation(use, "Alpha"), GL11.GL_ALWAYS, 0);
        GL11.glStencilMask(mask & 0xFF);
        GL11.glStencilFunc(GL11.GL_ALWAYS, 0, 0xFF);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        GL20.glUniform1i(GL20.glGetUniformLocation(use, "Kind"), STENCIL);
        GL11.glStencilFunc(GL11.GL_ALWAYS, 0xFF, 0xFF);
        for (int bit = 0; bit < 8; bit++) {
            if ((mask >> bit & 1) == 0) continue;
            GL11.glStencilMask(1 << bit);
            GL20.glUniform1i(GL20.glGetUniformLocation(use, "Bit"), bit);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        }
        GL11.glStencilMask(mask);
        GL11.glStencilFunc(func, ref, read);
        GL11.glStencilOp(fail, depthFail, pass);
    }

    private static float clip(float at, int start, int size) {
        return size == 0 ? 0 : (at - start) / size * 2 - 1;
    }

    private static void toggle(int cap, boolean on) {
        if (on) GL11.glEnable(cap);
        else GL11.glDisable(cap);
    }
}
