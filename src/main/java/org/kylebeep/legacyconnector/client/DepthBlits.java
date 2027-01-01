package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayDeque;
import java.util.Deque;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryStack;

/**
 * Copies of depth and stencil between framebuffers whose depth is stored differently. {@code glBlitFramebuffer} refuses those (GL_INVALID_OPERATION, nothing
 * is copied) unless both formats are the same. In 1.7.10 and 1.12.2 the game's framebuffer had GL_DEPTH_COMPONENT24, or GL_DEPTH24_STENCIL8 with stencil bits,
 * and mods gave theirs the same and copied the game's depth in or out; NeoForge's main target has an unsized depth texture, or GL_DEPTH32F_STENCIL8 with a stencil.
 * It keeps its own format, which modern mods count on; a copy the driver would refuse is drawn instead: the source goes to a texture of its own format
 * (which also takes the samples of a multisampled one together), and a screen-wide triangle writes that texture's depth, and its stencil one bit after the other.
 * Equal formats are left to the driver. All state changed here is put back; like a blit, the copy keeps to the scissor and to no other test or mask.
 */
public final class DepthBlits {
    private DepthBlits() {}

    /** How a depth buffer is stored: the bits and the kind of number (GL_FLOAT, GL_UNSIGNED_NORMALIZED) of its depth, and the bits of the stencil in the same storage. */
    record Storage(int depth, int number, int stencil) {
        static final Storage NONE = new Storage(0, 0, 0);

        /** The sized internal format, 0 for one no blit is known for. */
        int format() {
            boolean real = number == GL11C.GL_FLOAT;
            if (stencil != 0) return depth == 24 && !real ? GL30C.GL_DEPTH24_STENCIL8 : depth == 32 && real ? GL30C.GL_DEPTH32F_STENCIL8 : 0;
            return switch (depth) {
                case 16 -> GL14C.GL_DEPTH_COMPONENT16;
                case 24 -> GL14C.GL_DEPTH_COMPONENT24;
                case 32 -> real ? GL30C.GL_DEPTH_COMPONENT32F : GL14C.GL_DEPTH_COMPONENT32;
                default -> 0;
            };
        }
    }

    /**
     * The part of {@code mask} (depth, stencil) to draw instead of blitting it: what both sides have, when their storages differ. 0: the driver's blit does it all.
     * A bit only one side has is no part of any blit.
     */
    static int drawn(int mask, int filter, Storage from, boolean fromStencil, Storage to, boolean toStencil) {
        if (filter != GL11C.GL_NEAREST) return 0; // refused for depth whatever the formats, in the old versions too
        int what = 0;
        if ((mask & GL11C.GL_DEPTH_BUFFER_BIT) != 0 && from.depth() != 0 && to.depth() != 0) what |= GL11C.GL_DEPTH_BUFFER_BIT;
        if ((mask & GL11C.GL_STENCIL_BUFFER_BIT) != 0 && fromStencil && toStencil) what |= GL11C.GL_STENCIL_BUFFER_BIT;
        return what == 0 || from.equals(to) || from.format() == 0 ? 0 : what;
    }

    /** From a pixel of the destination to one of the copied piece of the source on one axis: {@code (pixel - offset) * scale + start}. */
    static float[] axis(int s0, int s1, int d0, int d1) {
        return new float[] {d0, (float) (s1 - s0) / (d1 - d0), s0 - Math.min(s0, s1)};
    }

    /** A legacy mod's {@code glBlitFramebuffer}, on the render thread. */
    public static void blit(int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        int left = mask & ~copied(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter);
        if (left != 0 || mask == 0) GL30C.glBlitFramebuffer(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, left, filter);
    }

    /**
     * The game's own and modern mods' blits ({@code RenderTarget.copyDepthFrom}): the main target can get its stencil after they made theirs (a legacy mod reserves a
     * stencil bit when it first needs one, or hangs a depth buffer with a stencil on the framebuffer itself), and every later copy between the two failed.
     */
    public static int copiedForGame(int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        return RenderSystem.isOnRenderThread() ? copied(sx0, sy0, sx1, sy1, dx0, dy0, dx1, dy1, mask, filter) : 0;
    }

    private static boolean failed;

    /** Copies what the driver would refuse; the bits of {@code mask} that are done with. */
    private static int copied(int sx0, int sy0, int sx1, int sy1, int dx0, int dy0, int dx1, int dy1, int mask, int filter) {
        int both = GL11C.GL_DEPTH_BUFFER_BIT | GL11C.GL_STENCIL_BUFFER_BIT;
        if ((mask & both) == 0 || failed || sx0 == sx1 || sy0 == sy1 || dx0 == dx1 || dy0 == dy1) return 0;
        int read = GL11C.glGetInteger(GL30C.GL_READ_FRAMEBUFFER_BINDING), draw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        if (read == 0 || draw == 0) return 0; // the window: neither the game nor an old mod reaches it (framebuffer 0 is the main target for those)
        asked++;
        Storage from = storage(GL30C.GL_READ_FRAMEBUFFER), to = storage(GL30C.GL_DRAW_FRAMEBUFFER);
        int what = drawn(mask, filter, from, has(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_STENCIL_ATTACHMENT), to, has(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_STENCIL_ATTACHMENT));
        if (what == 0) return 0;
        int w = Math.abs(sx1 - sx0), h = Math.abs(sy1 - sy0);
        State state = new State((what & GL11C.GL_STENCIL_BUFFER_BIT) != 0);
        try {
            Between between = between(from.format(), w, h);
            GL11C.glDisable(GL11C.GL_SCISSOR_TEST); // of the destination only
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, between.framebuffer);
            GL30C.glBlitFramebuffer(Math.min(sx0, sx1), Math.min(sy0, sy1), Math.max(sx0, sx1), Math.max(sy0, sy1), 0, 0, w, h, what, GL11C.GL_NEAREST);
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, draw);
            state.scissor();
            GL11C.glViewport(Math.min(dx0, dx1), Math.min(dy0, dy1), Math.abs(dx1 - dx0), Math.abs(dy1 - dy0));
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, between.texture);
            GL30C.glBindVertexArray(vertices());
            float[] x = axis(sx0, sx1, dx0, dx1), y = axis(sy0, sy1, dy0, dy1);
            if ((what & GL11C.GL_DEPTH_BUFFER_BIT) != 0) depth(x, y);
            if ((what & GL11C.GL_STENCIL_BUFFER_BIT) != 0) stencil(x, y);
        } catch (IllegalStateException e) {
            failed = true; // a driver that takes neither shader: its own answer to the blit, as before
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Framebuffer").warn("Depth cannot be copied between framebuffers of different formats", e);
            return 0;
        } finally {
            state.restore();
        }
        return mask & both;
    }

    /** Whether the driver copies depth (and stencil) between the framebuffers bound now. The questions make some drivers wait: for a pair that stays, asked once. */
    static boolean driverCopies(int mask) {
        asked++;
        return drawn(mask, GL11C.GL_NEAREST, storage(GL30C.GL_READ_FRAMEBUFFER), has(GL30C.GL_READ_FRAMEBUFFER, GL30C.GL_STENCIL_ATTACHMENT), storage(GL30C.GL_DRAW_FRAMEBUFFER),
                has(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_STENCIL_ATTACHMENT)) == 0;
    }

    /** How often a pair of framebuffers was asked for its formats, for client scenarios. */
    static int asked;

    private static boolean has(int target, int attachment) {
        return attached(target, attachment, GL30C.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE) != GL11C.GL_NONE;
    }

    private static int attached(int target, int attachment, int what) {
        return GL30C.glGetFramebufferAttachmentParameteri(target, attachment, what);
    }

    private static Storage storage(int target) {
        int at = GL30C.GL_DEPTH_ATTACHMENT;
        if (!has(target, at)) {
            at = GL30C.GL_STENCIL_ATTACHMENT;
            if (!has(target, at)) return Storage.NONE;
        }
        return new Storage(attached(target, at, GL30C.GL_FRAMEBUFFER_ATTACHMENT_DEPTH_SIZE), attached(target, at, GL30C.GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE),
                attached(target, at, GL30C.GL_FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE));
    }

    /** A texture the source is copied to first, with the framebuffer it hangs on. */
    private record Between(int format, int width, int height, int texture, int framebuffer) {}

    /** The ones in use, the last used first: a frame's few copies find theirs again, a window's old size goes. */
    private static final Deque<Between> BETWEEN = new ArrayDeque<>();
    private static final int KEPT = 4;

    private static Between between(int format, int width, int height) {
        for (Between b : BETWEEN) {
            if (b.format != format || b.width != width || b.height != height) continue;
            if (b != BETWEEN.peekFirst()) {
                BETWEEN.remove(b);
                BETWEEN.addFirst(b);
            }
            return b;
        }
        while (BETWEEN.size() >= KEPT) {
            Between old = BETWEEN.removeLast();
            GL30C.glDeleteFramebuffers(old.framebuffer);
            GL11C.glDeleteTextures(old.texture);
        }
        boolean stencil = format == GL30C.GL_DEPTH24_STENCIL8 || format == GL30C.GL_DEPTH32F_STENCIL8;
        int texture = GL11C.glGenTextures(), framebuffer = GL30C.glGenFramebuffers();
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
        GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, framebuffer);
        int type = format == GL30C.GL_DEPTH24_STENCIL8 ? GL30C.GL_UNSIGNED_INT_24_8 : stencil ? GL30C.GL_FLOAT_32_UNSIGNED_INT_24_8_REV : GL11C.GL_FLOAT;
        GL11C.nglTexImage2D(GL11C.GL_TEXTURE_2D, 0, format, width, height, 0, stencil ? GL30C.GL_DEPTH_STENCIL : GL11C.GL_DEPTH_COMPONENT, type, 0L);
        GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, stencil ? GL30C.GL_DEPTH_STENCIL_ATTACHMENT : GL30C.GL_DEPTH_ATTACHMENT, GL11C.GL_TEXTURE_2D, texture, 0);
        GL11C.glDrawBuffer(GL11C.GL_NONE); // of this framebuffer: it has no colour
        Between made = new Between(format, width, height, texture, framebuffer);
        BETWEEN.addFirst(made);
        return made;
    }

    private static int vertexArray, depthProgram, stencilProgram, depthMap, depthStart, stencilMap, stencilStart, stencilBit;
    private static boolean stencilMissing;

    private static int vertices() {
        return vertexArray != 0 ? vertexArray : (vertexArray = GL30C.glGenVertexArrays());
    }

    private static final String VERTEX = """
            #version 150
            void main() {
                gl_Position = vec4(float((gl_VertexID & 1) << 2) - 1.0, float((gl_VertexID & 2) << 1) - 1.0, 0.0, 1.0);
            }
            """;
    /** {@code map}: offset and scale of {@link #axis} for x and y. */
    private static final String PIXEL = """
            uniform vec4 map;
            uniform vec2 start;
            ivec2 pixel(ivec2 size) {
                return clamp(ivec2(floor((gl_FragCoord.xy - map.xy) * map.zw + start)), ivec2(0), size - 1);
            }
            """;
    private static final String DEPTH = "#version 150\nuniform sampler2D source;\n" + PIXEL + """
            void main() {
                gl_FragDepth = texelFetch(source, pixel(textureSize(source, 0)), 0).r;
            }
            """;
    private static final String STENCIL = "#version 150\nuniform usampler2D source;\nuniform int bit;\n" + PIXEL + """
            void main() {
                if (bit != 0 && (int(texelFetch(source, pixel(textureSize(source, 0)), 0).r) & bit) == 0) discard;
            }
            """;

    private static int program(String fragment) {
        int vertex = shader(GL20C.GL_VERTEX_SHADER, VERTEX), pixel = shader(GL20C.GL_FRAGMENT_SHADER, fragment), program = GL20C.glCreateProgram();
        GL20C.glAttachShader(program, vertex);
        GL20C.glAttachShader(program, pixel);
        GL20C.glLinkProgram(program);
        GL20C.glDeleteShader(vertex);
        GL20C.glDeleteShader(pixel);
        if (GL20C.glGetProgrami(program, GL20C.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20C.glGetProgramInfoLog(program));
        return program; // its sampler reads unit 0, the default
    }

    private static int shader(int type, String source) {
        int shader = GL20C.glCreateShader(type);
        GL20C.glShaderSource(shader, source);
        GL20C.glCompileShader(shader);
        if (GL20C.glGetShaderi(shader, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20C.glGetShaderInfoLog(shader));
        return shader;
    }

    private static void depth(float[] x, float[] y) {
        if (depthProgram == 0) {
            int program = program(DEPTH);
            depthMap = GL20C.glGetUniformLocation(program, "map");
            depthStart = GL20C.glGetUniformLocation(program, "start");
            depthProgram = program;
        }
        GL20C.glUseProgram(depthProgram);
        GL20C.glUniform4f(depthMap, x[0], y[0], x[1], y[1]);
        GL20C.glUniform2f(depthStart, x[2], y[2]);
        GL11C.glEnable(GL11C.GL_DEPTH_TEST);
        GL11C.glDepthFunc(GL11C.GL_ALWAYS);
        GL11C.glDepthMask(true);
        GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        GL11C.glDisable(GL11C.GL_DEPTH_TEST);
    }

    /** A shader cannot write a stencil value everywhere: all of it is cleared, then each bit is set where the source has it. */
    private static void stencil(float[] x, float[] y) {
        var can = GL.getCapabilities();
        if (!can.OpenGL43 && !can.GL_ARB_stencil_texturing) {
            if (!stencilMissing) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Framebuffer").warn("This graphics driver cannot read a stencil in a shader: a mod's copy of one is left out");
            stencilMissing = true;
            return;
        }
        if (stencilProgram == 0) {
            int program = program(STENCIL);
            stencilMap = GL20C.glGetUniformLocation(program, "map");
            stencilStart = GL20C.glGetUniformLocation(program, "start");
            stencilBit = GL20C.glGetUniformLocation(program, "bit");
            stencilProgram = program;
        }
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL43C.GL_DEPTH_STENCIL_TEXTURE_MODE, GL11C.GL_STENCIL_INDEX);
        GL20C.glUseProgram(stencilProgram);
        GL20C.glUniform4f(stencilMap, x[0], y[0], x[1], y[1]);
        GL20C.glUniform2f(stencilStart, x[2], y[2]);
        GL11C.glDisable(GL11C.GL_DEPTH_TEST);
        GL11C.glEnable(GL11C.GL_STENCIL_TEST);
        GL11C.glStencilFunc(GL11C.GL_ALWAYS, 255, 255);
        for (int bit = 0; bit <= 128; bit = bit == 0 ? 1 : bit << 1) {
            int op = bit == 0 ? GL11C.GL_ZERO : GL11C.GL_REPLACE;
            GL11C.glStencilOp(op, op, op);
            GL11C.glStencilMask(bit == 0 ? 255 : bit);
            GL20C.glUniform1i(stencilBit, bit);
            GL11C.glDrawArrays(GL11C.GL_TRIANGLES, 0, 3);
        }
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL43C.GL_DEPTH_STENCIL_TEXTURE_MODE, GL11C.GL_DEPTH_COMPONENT);
    }

    /** What a copy changes, read from the driver (the game's own record of the state is left alone) and put back after. */
    private static final class State {
        private static final int[] OFF = {GL11C.GL_CULL_FACE, GL11C.GL_POLYGON_OFFSET_FILL, GL30C.GL_RASTERIZER_DISCARD, GL13C.GL_SAMPLE_ALPHA_TO_COVERAGE,
                GL13C.GL_SAMPLE_COVERAGE, GL32C.GL_SAMPLE_MASK, GL11C.GL_STENCIL_TEST, GL11C.GL_DEPTH_TEST, GL11C.GL_SCISSOR_TEST,
                GL30C.GL_CLIP_DISTANCE0, GL30C.GL_CLIP_DISTANCE1, GL30C.GL_CLIP_DISTANCE2, GL30C.GL_CLIP_DISTANCE3,
                GL30C.GL_CLIP_DISTANCE4, GL30C.GL_CLIP_DISTANCE5, GL30C.GL_CLIP_DISTANCE6, GL30C.GL_CLIP_DISTANCE7};
        private static final int SCISSOR = 8;
        private static int colourBuffers;

        private final boolean[] on = new boolean[OFF.length];
        private final boolean depthMask = GL11C.glGetBoolean(GL11C.GL_DEPTH_WRITEMASK);
        private final int depthFunc = GL11C.glGetInteger(GL11C.GL_DEPTH_FUNC);
        private final int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), array = GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
        private final int draw = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING);
        private final int unit = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE), texture, sampler;
        private final boolean samplers = GL.getCapabilities().OpenGL33;
        private final int[] viewport = new int[4], polygon = new int[2], stencil;
        private final boolean[] colour;

        State(boolean withStencil) {
            for (int i = 0; i < OFF.length; i++) if (on[i] = GL11C.glIsEnabled(OFF[i])) GL11C.glDisable(OFF[i]);
            GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
            texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
            sampler = samplers ? GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING) : 0;
            if (sampler != 0) GL33C.glBindSampler(0, 0);
            GL11C.glGetIntegerv(GL11C.GL_VIEWPORT, viewport);
            GL11C.glGetIntegerv(GL11C.GL_POLYGON_MODE, polygon);
            if (polygon[0] != GL11C.GL_FILL) GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, GL11C.GL_FILL);
            if (colourBuffers == 0) colourBuffers = GL11C.glGetInteger(GL20C.GL_MAX_DRAW_BUFFERS);
            colour = new boolean[colourBuffers * 4];
            try (MemoryStack stack = MemoryStack.stackPush()) {
                var four = stack.malloc(4);
                for (int i = 0; i < colourBuffers; i++) {
                    GL30C.glGetBooleani_v(GL11C.GL_COLOR_WRITEMASK, i, four);
                    for (int c = 0; c < 4; c++) colour[i * 4 + c] = four.get(c) != 0;
                }
            }
            GL11C.glColorMask(false, false, false, false);
            stencil = withStencil ? new int[] {
                    GL11C.glGetInteger(GL11C.GL_STENCIL_FUNC), GL11C.glGetInteger(GL11C.GL_STENCIL_REF), GL11C.glGetInteger(GL11C.GL_STENCIL_VALUE_MASK),
                    GL11C.glGetInteger(GL11C.GL_STENCIL_FAIL), GL11C.glGetInteger(GL11C.GL_STENCIL_PASS_DEPTH_FAIL), GL11C.glGetInteger(GL11C.GL_STENCIL_PASS_DEPTH_PASS),
                    GL11C.glGetInteger(GL11C.GL_STENCIL_WRITEMASK),
                    GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_FUNC), GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_REF), GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_VALUE_MASK),
                    GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_FAIL), GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_PASS_DEPTH_FAIL), GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_PASS_DEPTH_PASS),
                    GL11C.glGetInteger(GL20C.GL_STENCIL_BACK_WRITEMASK)} : null;
        }

        /** The scissor as it was: a blit keeps to it. */
        void scissor() {
            if (on[SCISSOR]) GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
        }

        void restore() {
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, draw);
            for (int i = 0; i < OFF.length; i++) {
                if (on[i]) GL11C.glEnable(OFF[i]);
                else GL11C.glDisable(OFF[i]);
            }
            GL11C.glDepthMask(depthMask);
            GL11C.glDepthFunc(depthFunc);
            for (int i = 0; i < colourBuffers; i++) GL30C.glColorMaski(i, colour[i * 4], colour[i * 4 + 1], colour[i * 4 + 2], colour[i * 4 + 3]);
            if (stencil != null) for (int side = 0; side < 2; side++) {
                int face = side == 0 ? GL11C.GL_FRONT : GL11C.GL_BACK, i = side * 7;
                GL20C.glStencilFuncSeparate(face, stencil[i], stencil[i + 1], stencil[i + 2]);
                GL20C.glStencilOpSeparate(face, stencil[i + 3], stencil[i + 4], stencil[i + 5]);
                GL20C.glStencilMaskSeparate(face, stencil[i + 6]);
            }
            if (polygon[0] != GL11C.GL_FILL) GL11C.glPolygonMode(GL11C.GL_FRONT_AND_BACK, polygon[0]);
            GL11C.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (sampler != 0) GL33C.glBindSampler(0, sampler);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
            GL13C.glActiveTexture(unit);
            GL30C.glBindVertexArray(array);
            GL20C.glUseProgram(program);
        }
    }
}
