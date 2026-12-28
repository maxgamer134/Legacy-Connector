package org.kylebeep.legacyconnector.client.renderoracle;

import com.mojang.blaze3d.platform.NativeImage;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL14;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SharedBufferCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.VertexCompat;

/**
 * The render oracle's scenarios: short legacy drawing sequences, each written the way legacy mods wrote them, through the 1.7.10 path (the
 * shim's GL11, GL14, GL30, OpenGlHelper, Tessellator, TextureManager, Framebuffer) or the 1.12.2 path (GlStateManager, BufferBuilder,
 * its TextureManager and Framebuffer). Every scenario first sets all the state it depends on (the defaults of the emulation and of OpenGL
 * differ on purpose: legacy code runs inside the game's state) and clears the screen. The regressions the oracle was built for are
 * {@code texgen_screen} (texture generation through GlStateManager was dropped), {@code fb_alpha_carve*} (separate blend factors lost
 * their alpha half) and {@code fb_switch_batch} / {@code clear_after_batch} (batched geometry flushed after a framebuffer switch or clear). The {@code v20.*} scenarios
 * check the 1.20.1 vertex adapters (no GL emulation there): each draws through them and through the 1.21.1 API, and the images must match.
 */
final class OracleScenarios {
    /**
     * The legacy render context a scenario runs in: a world context, a screen, or a sky renderer's context. {@code MODERN} is a 1.20.1 scenario: no
     * legacy context and no trace; its body draws through the adapters translated 1.20.1 mod code calls, its reference draws the same with the
     * 1.21.1 API, and the two images are compared.
     */
    enum Frame { WORLD, GUI, SKY, MODERN }

    record Scenario(String name, List<Frame> frames, Consumer<Ctx> body, Consumer<Ctx> reference) {
        Scenario(String name, List<Frame> frames, Consumer<Ctx> body) {
            this(name, frames, body, null);
        }
    }

    // GL enums the scenarios use (the shim classes' constants would do as well; plain numbers keep this file version-neutral)
    static final int TEXTURE_2D = 0x0DE1, BLEND = 0x0BE2, ALPHA_TEST = 0x0BC0, DEPTH_TEST = 0x0B71, CULL_FACE = 0x0B44, FOG = 0x0B60,
            LIGHTING = 0x0B50, SCISSOR_TEST = 0x0C11, GEN_S = 0x0C60, GEN_T = 0x0C61, GEN_R = 0x0C62, GEN_Q = 0x0C63;
    static final int S = 0x2000, T = 0x2001, Q = 0x2003, GEN_MODE = 0x2500, OBJECT_PLANE = 0x2501, EYE_PLANE = 0x2502, EYE_LINEAR = 0x2400,
            OBJECT_LINEAR = 0x2401;
    static final int MODELVIEW = 0x1700, PROJECTION = 0x1701, TEXTURE = 0x1702;
    static final int COLOR_BIT = 0x4000, DEPTH_BIT = 0x100, ENABLE_BIT = 0x2000, COLOR_BUFFER_ATTRIB = 0x4000, CURRENT_BIT = 0x1;
    static final int ZERO = 0, ONE = 1, SRC_COLOR = 0x300, ONE_MINUS_SRC_COLOR = 0x301, SRC_ALPHA = 0x302, ONE_MINUS_SRC_ALPHA = 0x303,
            DST_ALPHA = 0x304, DST_COLOR = 0x306, ONE_MINUS_DST_COLOR = 0x307, CONSTANT_ALPHA = 0x8003, ONE_MINUS_CONSTANT_ALPHA = 0x8004;
    static final int NEVER = 0x200, LESS = 0x201, EQUAL = 0x202, LEQUAL = 0x203, GREATER = 0x204, NOTEQUAL = 0x205, GEQUAL = 0x206, ALWAYS = 0x207;
    static final int LINES = 1, LINE_LOOP = 2, LINE_STRIP = 3;
    static final int WRAP_S = 0x2802, WRAP_T = 0x2803, CLAMP = 0x2900, REPEAT = 0x2901, CLAMP_TO_EDGE = 0x812F, MIRRORED_REPEAT = 0x8370;
    static final int FUNC_ADD = 0x8006, FUNC_REVERSE_SUBTRACT = 0x800B, FUNC_SUBTRACT = 0x800A, MAX = 0x8008;
    static final int FOG_MODE = 0x0B65, FOG_START = 0x0B63, FOG_END = 0x0B64, FOG_DENSITY = 0x0B62, FOG_COLOR = 0x0B66, LINEAR = 0x2601, EXP = 0x0800;
    static final int QUADS = 7, TRIANGLES = 4, TRIANGLE_STRIP = 5, TRIANGLE_FAN = 6, QUAD_STRIP = 8, POLYGON = 9;
    static final int FLAT = 0x1D00, SMOOTH = 0x1D01, FRONT = 0x404, BACK = 0x405, CW = 0x900, CCW = 0x901;
    static final int FRAMEBUFFER = 0x8D40, COMPILE = 0x1300, COMPILE_AND_EXECUTE = 0x1301;
    static final int TEX_MIN = 0x2801, TEX_MAG = 0x2800, NEAREST = 0x2600;

    // ---------------------------------------------------------------- context

    /** The scenarios' synthetic textures: a checker (opaque red and half transparent blue cells) and an alpha ramp. */
    static final class Textures {
        int checker, ramp;
        Identifier checkerLocation, rampLocation;

        static Textures create() {
            Textures t = new Textures();
            NativeImage checker = new NativeImage(NativeImage.Format.RGBA, 16, 16, false);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean a = ((x >> 2) + (y >> 2) & 1) == 0;
                    // ABGR
                    checker.setPixelABGR(x, y, a ? 0xFF2828E6 : 0x80E62828 + (y << 8));
                }
            }
            NativeImage ramp = new NativeImage(NativeImage.Format.RGBA, 16, 16, false);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    int alpha = x * 16 + 8, r = y * 16, b = 255 - y * 16;
                    ramp.setPixelABGR(x, y, alpha << 24 | b << 16 | 200 << 8 | r);
                }
            }
            t.checkerLocation = RenderOracle.register("checker", checker);
            t.rampLocation = RenderOracle.register("ramp", ramp);
            t.checker = Minecraft.getInstance().getTextureManager().getTexture(t.checkerLocation).getId();
            t.ramp = Minecraft.getInstance().getTextureManager().getTexture(t.rampLocation).getId();
            return t;
        }

        void close() {
            Minecraft.getInstance().getTextureManager().release(checkerLocation);
            Minecraft.getInstance().getTextureManager().release(rampLocation);
        }
    }

    /** What a scenario gets: the screen size, the textures, and the framebuffers and display lists it made (read back, then deleted). */
    static final class Ctx {
        final int w, h;
        final Textures tex;
        final List<Object> framebuffers = new ArrayList<>();
        final List<Integer> lists = new ArrayList<>();

        Ctx(int w, int h, Textures tex) {
            this.w = w;
            this.h = h;
            this.tex = tex;
        }

        legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer fb7() {
            var fb = new legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer(w, h, true);
            framebuffers.add(fb);
            return fb;
        }

        legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer fb12() {
            var fb = new legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer(w, h, true);
            framebuffers.add(fb);
            return fb;
        }

        int list() {
            int id = GL11.glGenLists(1);
            lists.add(id);
            return id;
        }

        void dispose() {
            for (Object fb : framebuffers) {
                if (fb instanceof legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer f) f.deleteFramebuffer();
                if (fb instanceof legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer f) f.deleteFramebuffer();
            }
            for (int id : lists) GL11.glDeleteLists(id, 1);
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    private static FloatBuffer floats(float... v) {
        FloatBuffer b = ByteBuffer.allocateDirect(v.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(v).flip();
        return b;
    }

    // ---------------------------------------------------------------- 1.7.10 helpers

    private static legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator t7() {
        return legacyconnector.v1_7_10.net.minecraft.client.renderer.Tessellator.mcc$get$instance();
    }

    /** Every state the scenario depends on, set explicitly, a y-down orthographic screen and a cleared target. */
    static void prologue7(Ctx c, float r, float g, float b) {
        GL11.glViewport(0, 0, c.w, c.h);
        GL11.glDisable(LIGHTING);
        GL11.glDisable(ALPHA_TEST);
        GL11.glDisable(BLEND);
        GL11.glDisable(FOG);
        GL11.glDisable(CULL_FACE);
        GL11.glDisable(DEPTH_TEST);
        GL11.glDisable(TEXTURE_2D);
        GL11.glDepthMask(true);
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthFunc(LEQUAL);
        GL11.glAlphaFunc(GREATER, 0.1F);
        GL11.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
        GL11.glShadeModel(SMOOTH);
        GL11.glColor4f(1, 1, 1, 1);
        ortho7(c);
        GL11.glClearColor(r, g, b, 1);
        GL11.glClearDepth(1.0);
        GL11.glClear(COLOR_BIT | DEPTH_BIT);
    }

    static void ortho7(Ctx c) {
        GL11.glMatrixMode(PROJECTION);
        GL11.glLoadIdentity();
        GL11.glOrtho(0, c.w, c.h, 0, -1000, 1000);
        GL11.glMatrixMode(MODELVIEW);
        GL11.glLoadIdentity();
    }

    /** A screen quad (front facing on the y-down screen, as GUI code winds them) in the Tessellator's colour. */
    static void quad7(double x0, double y0, double x1, double y1, double z, float r, float g, float b, float a) {
        var t = t7();
        t.startDrawingQuads();
        t.setColorRGBA_F(r, g, b, a);
        t.addVertex(x0, y1, z);
        t.addVertex(x1, y1, z);
        t.addVertex(x1, y0, z);
        t.addVertex(x0, y0, z);
        t.draw();
    }

    /** A screen quad without a Tessellator colour (the current GL colour applies). */
    static void quad7(double x0, double y0, double x1, double y1, double z) {
        var t = t7();
        t.startDrawingQuads();
        t.addVertex(x0, y1, z);
        t.addVertex(x1, y1, z);
        t.addVertex(x1, y0, z);
        t.addVertex(x0, y0, z);
        t.draw();
    }

    /** A textured screen quad: (u0, v0) at the top left corner. */
    static void quadUv7(double x0, double y0, double x1, double y1, double z, double u0, double v0, double u1, double v1) {
        var t = t7();
        t.startDrawingQuads();
        t.addVertexWithUV(x0, y1, z, u0, v1);
        t.addVertexWithUV(x1, y1, z, u1, v1);
        t.addVertexWithUV(x1, y0, z, u1, v0);
        t.addVertexWithUV(x0, y0, z, u0, v0);
        t.draw();
    }

    // ---------------------------------------------------------------- 1.12.2 helpers

    private static legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator t12() {
        return legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.getInstance();
    }

    static void prologue12(Ctx c, float r, float g, float b) {
        GlStateManager.viewport(0, 0, c.w, c.h);
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableBlend();
        GlStateManager.disableFog();
        GlStateManager.disableCull();
        GlStateManager.disableDepth();
        GlStateManager.disableTexture2D();
        GlStateManager.depthMask(true);
        GlStateManager.colorMask(true, true, true, true);
        GlStateManager.depthFunc(LEQUAL);
        GlStateManager.alphaFunc(GREATER, 0.1F);
        GlStateManager.tryBlendFuncSeparate(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, ONE, ZERO);
        GlStateManager.shadeModel(SMOOTH);
        GlStateManager.color(1, 1, 1, 1);
        ortho12(c);
        GlStateManager.clearColor(r, g, b, 1);
        GlStateManager.clearDepth(1.0);
        GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
    }

    static void ortho12(Ctx c) {
        GlStateManager.matrixMode(PROJECTION);
        GlStateManager.loadIdentity();
        GlStateManager.ortho(0, c.w, c.h, 0, -1000, 1000);
        GlStateManager.matrixMode(MODELVIEW);
        GlStateManager.loadIdentity();
    }

    static void quad12(double x0, double y0, double x1, double y1, double z, float r, float g, float b, float a) {
        var t = t12();
        BufferBuilder bb = t.getBuffer();
        bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
        bb.pos(x0, y1, z).color(r, g, b, a).endVertex();
        bb.pos(x1, y1, z).color(r, g, b, a).endVertex();
        bb.pos(x1, y0, z).color(r, g, b, a).endVertex();
        bb.pos(x0, y0, z).color(r, g, b, a).endVertex();
        t.draw();
    }

    static void quadPos12(double x0, double y0, double x1, double y1, double z) {
        var t = t12();
        BufferBuilder bb = t.getBuffer();
        bb.begin(QUADS, DefaultVertexFormats.POSITION);
        bb.pos(x0, y1, z).endVertex();
        bb.pos(x1, y1, z).endVertex();
        bb.pos(x1, y0, z).endVertex();
        bb.pos(x0, y0, z).endVertex();
        t.draw();
    }

    static void quadUv12(double x0, double y0, double x1, double y1, double z, double u0, double v0, double u1, double v1) {
        var t = t12();
        BufferBuilder bb = t.getBuffer();
        bb.begin(QUADS, DefaultVertexFormats.POSITION_TEX);
        bb.pos(x0, y1, z).tex(u0, v1).endVertex();
        bb.pos(x1, y1, z).tex(u1, v1).endVertex();
        bb.pos(x1, y0, z).tex(u1, v0).endVertex();
        bb.pos(x0, y0, z).tex(u0, v0).endVertex();
        t.draw();
    }

    // ---------------------------------------------------------------- the scenarios

    private static final List<Frame> WORLD = List.of(Frame.WORLD), BOTH = List.of(Frame.WORLD, Frame.GUI),
            ALL = List.of(Frame.WORLD, Frame.GUI, Frame.SKY), WORLD_SKY = List.of(Frame.WORLD, Frame.SKY);

    static List<Scenario> all() {
        List<Scenario> s = new ArrayList<>();
        // ---- 1.7.10: GL11 / Tessellator
        s.add(new Scenario("v7.solid", BOTH, c -> {
            prologue7(c, 0.1F, 0.2F, 0.3F);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.7, 0, 0.9F, 0.6F, 0.1F, 1);
            GL11.glColor4f(0.2F, 0.9F, 0.4F, 1);
            quad7(c.w * 0.5, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0);
        }));
        s.add(new Scenario("v7.vertex_colors", BOTH, c -> {
            prologue7(c, 0, 0, 0);
            var t = t7();
            t.startDrawingQuads();
            t.setColorOpaque_I(0xFF0000);
            t.addVertex(c.w * 0.1, c.h * 0.9, 0);
            t.setColorOpaque_I(0x00FF00);
            t.addVertex(c.w * 0.9, c.h * 0.9, 0);
            t.setColorOpaque_I(0x0000FF);
            t.addVertex(c.w * 0.9, c.h * 0.1, 0);
            t.setColorOpaque_I(0xFFFFFF);
            t.addVertex(c.w * 0.1, c.h * 0.1, 0);
            t.draw();
        }));
        s.add(new Scenario("v7.immediate_primitives", WORLD, c -> {
            prologue7(c, 0.05F, 0.05F, 0.05F);
            double w = c.w, h = c.h;
            GL11.glBegin(TRIANGLES);
            GL11.glColor3f(1, 0, 0);
            GL11.glVertex2d(w * 0.05, h * 0.45);
            GL11.glColor3f(0, 1, 0);
            GL11.glVertex2d(w * 0.30, h * 0.45);
            GL11.glColor3f(0, 0, 1);
            GL11.glVertex2d(w * 0.15, h * 0.05);
            GL11.glEnd();
            GL11.glBegin(TRIANGLE_STRIP);
            GL11.glColor3f(1, 1, 0);
            GL11.glVertex2d(w * 0.35, h * 0.45);
            GL11.glVertex2d(w * 0.35, h * 0.05);
            GL11.glColor3f(0, 1, 1);
            GL11.glVertex2d(w * 0.50, h * 0.45);
            GL11.glVertex2d(w * 0.55, h * 0.05);
            GL11.glColor3f(1, 0, 1);
            GL11.glVertex2d(w * 0.65, h * 0.45);
            GL11.glEnd();
            GL11.glBegin(TRIANGLE_FAN);
            GL11.glColor3f(1, 1, 1);
            GL11.glVertex2d(w * 0.80, h * 0.25);
            for (int k = 0; k <= 8; k++) {
                double an = Math.PI * 2 * k / 8;
                GL11.glColor3f((float) (0.5 + 0.5 * Math.cos(an)), 0.3F, (float) (0.5 + 0.5 * Math.sin(an)));
                GL11.glVertex2d(w * 0.80 + Math.cos(an) * h * 0.18, h * 0.25 + Math.sin(an) * h * 0.18);
            }
            GL11.glEnd();
            GL11.glBegin(QUAD_STRIP);
            GL11.glColor3f(0.9F, 0.5F, 0.1F);
            GL11.glVertex2d(w * 0.05, h * 0.95);
            GL11.glVertex2d(w * 0.05, h * 0.55);
            GL11.glColor3f(0.1F, 0.5F, 0.9F);
            GL11.glVertex2d(w * 0.30, h * 0.95);
            GL11.glVertex2d(w * 0.25, h * 0.55);
            GL11.glColor3f(0.5F, 0.9F, 0.1F);
            GL11.glVertex2d(w * 0.50, h * 0.90);
            GL11.glVertex2d(w * 0.45, h * 0.60);
            GL11.glEnd();
            GL11.glBegin(POLYGON);
            GL11.glColor3f(0.8F, 0.8F, 0.2F);
            GL11.glVertex2d(w * 0.60, h * 0.60);
            GL11.glVertex2d(w * 0.75, h * 0.55);
            GL11.glVertex2d(w * 0.95, h * 0.70);
            GL11.glVertex2d(w * 0.85, h * 0.95);
            GL11.glVertex2d(w * 0.65, h * 0.90);
            GL11.glEnd();
        }));
        s.add(new Scenario("v7.flat_shading", WORLD, c -> {
            prologue7(c, 0, 0, 0);
            GL11.glShadeModel(FLAT);
            GL11.glBegin(QUADS);
            GL11.glColor3f(1, 0, 0);
            GL11.glVertex2d(c.w * 0.1, c.h * 0.9);
            GL11.glColor3f(0, 1, 0);
            GL11.glVertex2d(c.w * 0.9, c.h * 0.9);
            GL11.glColor3f(0, 0, 1);
            GL11.glVertex2d(c.w * 0.9, c.h * 0.1);
            GL11.glColor3f(1, 1, 0);
            GL11.glVertex2d(c.w * 0.1, c.h * 0.1);
            GL11.glEnd();
            GL11.glShadeModel(SMOOTH);
        }));
        s.add(new Scenario("v7.client_arrays", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            float x0 = c.w * 0.2F, x1 = c.w * 0.8F, y0 = c.h * 0.2F, y1 = c.h * 0.8F;
            FloatBuffer pos = floats(x0, y1, 0, x1, y1, 0, x1, y0, 0, x0, y0, 0);
            ByteBuffer col = ByteBuffer.allocateDirect(16);
            col.put(new byte[] {(byte) 255, 0, 0, (byte) 255, 0, (byte) 255, 0, (byte) 255, 0, 0, (byte) 255, (byte) 255, (byte) 255, (byte) 255, 0, (byte) 255}).flip();
            GL11.glEnableClientState(0x8074);
            GL11.glEnableClientState(0x8076);
            GL11.glVertexPointer(3, 0, pos);
            GL11.glColorPointer(4, true, 0, col);
            GL11.glDrawArrays(QUADS, 0, 4);
            GL11.glDisableClientState(0x8076);
            GL11.glDisableClientState(0x8074);
        }));
        s.add(new Scenario("v7.textured", BOTH, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            quadUv7(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0, 0, 0, 2, 2);
            GL11.glColor4f(1, 1, 0.5F, 1);
            quadUv7(c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0, -0.5, 0.25, 0.5, 1.25);
        }));
        s.add(new Scenario("v7.texture_by_location", WORLD, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glEnable(TEXTURE_2D);
            var rl = new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("legacyconnector", "textures/render_oracle/ramp.png");
            legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE.bindTexture(rl);
            quadUv7(c.w * 0.1, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0, 0, 1, 1);
        }));
        s.add(new Scenario("v7.texture_matrix", WORLD, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            GL11.glMatrixMode(TEXTURE);
            GL11.glLoadIdentity();
            GL11.glTranslatef(0.125F, 0.375F, 0);
            GL11.glRotatef(30, 0, 0, 1);
            GL11.glScalef(1.5F, 1.5F, 1);
            GL11.glMatrixMode(MODELVIEW);
            quadUv7(c.w * 0.1, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0, 0, 1, 1);
            GL11.glMatrixMode(TEXTURE);
            GL11.glLoadIdentity();
            GL11.glMatrixMode(MODELVIEW);
        }));
        s.add(new Scenario("v7.texgen_object", WORLD, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            GL11.glTexGeni(S, GEN_MODE, OBJECT_LINEAR);
            GL11.glTexGeni(T, GEN_MODE, OBJECT_LINEAR);
            GL11.glTexGen(S, OBJECT_PLANE, floats(1.0F / 64, 0, 0, 0));
            GL11.glTexGen(T, OBJECT_PLANE, floats(0, 1.0F / 48, 0, 0.25F));
            GL11.glEnable(GEN_S);
            GL11.glEnable(GEN_T);
            GL11.glPushMatrix();
            GL11.glTranslatef(c.w * 0.5F, c.h * 0.5F, 0);
            GL11.glRotatef(20, 0, 0, 1);
            quadUv7(-c.w * 0.3, -c.h * 0.3, c.w * 0.3, c.h * 0.3, 0, 0, 0, 1, 1);
            GL11.glPopMatrix();
            GL11.glDisable(GEN_S);
            GL11.glDisable(GEN_T);
        }));
        s.add(new Scenario("v7.texgen_eye", WORLD, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            GL11.glPushMatrix();
            GL11.glTranslatef(c.w * 0.1F, 0, 0); // the eye planes are taken under this model-view
            GL11.glTexGeni(S, GEN_MODE, EYE_LINEAR);
            GL11.glTexGeni(T, GEN_MODE, EYE_LINEAR);
            GL11.glTexGen(S, EYE_PLANE, floats(1.0F / 80, 0, 0, 0));
            GL11.glTexGen(T, EYE_PLANE, floats(0, 1.0F / 60, 0, 0));
            GL11.glEnable(GEN_S);
            GL11.glEnable(GEN_T);
            GL11.glTranslatef(c.w * 0.3F, c.h * 0.5F, 0);
            GL11.glRotatef(25, 0, 0, 1);
            quadUv7(-c.w * 0.3, -c.h * 0.3, c.w * 0.3, c.h * 0.3, 0, 0, 0, 1, 1);
            GL11.glPopMatrix();
            GL11.glDisable(GEN_S);
            GL11.glDisable(GEN_T);
        }));
        s.add(new Scenario("v7.texgen_screen", WORLD, c -> texgenScreen7(c, false)));
        s.add(new Scenario("v7.texgen_screen_glbind", WORLD, c -> texgenScreen7(c, true)));
        s.add(new Scenario("v7.texgen_projected_cube", WORLD_SKY, c -> projectedCube(c, false)));
        // a legacy GLSL program bound through OpenGlHelper (as post-processing passes do) reading three units: textures bound on units 1 and
        // 2 by id and by location, sampler and vec4 uniforms set while it is bound, plain geometry drawn before it under the pass
        s.add(new Scenario("v7.program_units", WORLD, c -> programUnits(c, false)));
        s.add(new Scenario("v7.alpha_test", BOTH, c -> {
            prologue7(c, 0.1F, 0.3F, 0.1F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.ramp);
            GL11.glEnable(ALPHA_TEST);
            GL11.glAlphaFunc(GREATER, 0.5F);
            quadUv7(c.w * 0.05, c.h * 0.05, c.w * 0.95, c.h * 0.3, 0, 0, 0, 1, 1);
            GL11.glAlphaFunc(LESS, 0.3F);
            quadUv7(c.w * 0.05, c.h * 0.35, c.w * 0.95, c.h * 0.6, 0, 0, 0, 1, 1);
            GL11.glAlphaFunc(GEQUAL, 0.75F);
            quadUv7(c.w * 0.05, c.h * 0.65, c.w * 0.95, c.h * 0.95, 0, 0, 0, 1, 1);
            GL11.glAlphaFunc(GREATER, 0.1F);
        }));
        s.add(new Scenario("v7.blend_factors", BOTH, c -> {
            prologue7(c, 0.3F, 0.3F, 0.6F);
            quad7(0, c.h * 0.5, c.w, c.h, 0, 0.8F, 0.4F, 0.2F, 1);
            GL11.glEnable(BLEND);
            int[][] pairs = {{SRC_ALPHA, ONE_MINUS_SRC_ALPHA}, {SRC_ALPHA, ONE}, {DST_COLOR, ZERO}, {ONE_MINUS_DST_COLOR, ONE_MINUS_SRC_COLOR},
                    {ONE, ONE}, {ZERO, SRC_COLOR}};
            for (int k = 0; k < pairs.length; k++) {
                GL11.glBlendFunc(pairs[k][0], pairs[k][1]);
                double x0 = c.w * (0.02 + k * 0.163);
                quad7(x0, c.h * 0.2, x0 + c.w * 0.14, c.h * 0.8, 0, 0.2F + 0.1F * k, 0.9F, 0.5F, 0.6F);
            }
            GL11.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(BLEND);
        }));
        s.add(new Scenario("v7.blend_off_translucent", BOTH, c -> {
            prologue7(c, 0.1F, 0.1F, 0.4F);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0.9F, 0.9F, 0.2F, 0.3F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            quadUv7(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0, 0, 0, 1, 1);
        }));
        s.add(new Scenario("v7.blend_equation", WORLD, c -> {
            prologue7(c, 0.6F, 0.6F, 0.6F);
            GL11.glEnable(BLEND);
            GL11.glBlendFunc(ONE, ONE);
            GL14.glBlendEquation(FUNC_REVERSE_SUBTRACT);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9, 0, 0.5F, 0.2F, 0.1F, 1);
            GL14.glBlendEquation(MAX);
            quad7(c.w * 0.5, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0.9F, 0.1F, 0.4F, 1);
            GL14.glBlendEquation(FUNC_ADD);
            GL11.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
            GL11.glDisable(BLEND);
        }));
        s.add(new Scenario("v7.blend_constant", WORLD, c -> {
            prologue7(c, 0.1F, 0.5F, 0.1F);
            GL11.glEnable(BLEND);
            GL14.glBlendColor(0, 0, 0, 0.25F);
            GL11.glBlendFunc(CONSTANT_ALPHA, ONE_MINUS_CONSTANT_ALPHA);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 1, 0.1F, 0.9F, 1);
            GL11.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
            GL14.glBlendColor(0, 0, 0, 0);
            GL11.glDisable(BLEND);
        }));
        s.add(new Scenario("v7.fb_alpha_carve_gl14", WORLD, c -> alphaCarve7(c, false, false)));
        s.add(new Scenario("v7.fb_alpha_carve_helper", WORLD, c -> alphaCarve7(c, true, false)));
        s.add(new Scenario("v7.fb_alpha_carve_glbind", WORLD, c -> alphaCarve7(c, false, true)));
        s.add(new Scenario("v7.fb_switch_batch", BOTH, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb7();
            quad7(c.w * 0.05, c.h * 0.05, c.w * 0.45, c.h * 0.45, 0, 1, 0, 0, 1); // main
            fb.setFramebufferColor(0, 0, 0, 1);
            fb.bindFramebuffer(true);
            GL11.glClearColor(0.2F, 0.2F, 0.7F, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            quad7(c.w * 0.25, c.h * 0.25, c.w * 0.75, c.h * 0.75, 0, 0, 1, 0, 1); // framebuffer
            legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer.mcc$main().bindFramebuffer(true);
            quad7(c.w * 0.55, c.h * 0.55, c.w * 0.95, c.h * 0.95, 0, 1, 1, 0, 1); // main again
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, fb.framebufferTexture); // (fb_texture_bind covers bindFramebufferTexture)
            quadUv7(c.w * 0.55, c.h * 0.05, c.w * 0.95, c.h * 0.45, 0, 0, 1, 1, 0); // the framebuffer shown in a corner
            GL11.glBindTexture(TEXTURE_2D, 0);
        }));
        s.add(new Scenario("v7.clear_after_batch", BOTH, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.6, 0, 1, 0, 0, 1);
            GL11.glClearColor(0.3F, 0.5F, 0.3F, 1);
            GL11.glClear(COLOR_BIT);
            quad7(c.w * 0.4, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0, 0, 0, 1, 1);
        }));
        // an alpha-only clear after batched geometry (the Betweenlands rift: its overworld sky, drawn in a sky context, then
        // colorMask(false, false, false, true) and a clear of the alpha): the batched colour must survive
        s.add(new Scenario("v7.mask_clear_after_batch", ALL, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.6, 0, 1, 0, 0, 1);
            GL11.glEnable(BLEND);
            quad7(c.w * 0.4, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0, 0.2F, 0.4F, 1, 0.7F);
            GL11.glDisable(BLEND);
            GL11.glColorMask(false, false, false, true);
            GL11.glClearColor(0, 0, 0, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            GL11.glColorMask(true, true, true, true);
        }));
        s.add(new Scenario("v7.fb_clear_then_draw", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb7();
            fb.setFramebufferColor(0.9F, 0.9F, 0.1F, 1);
            GL11.glViewport(0, 0, c.w, c.h);
            fb.framebufferClear(); // 1.7.10 returned to the screen afterwards
            GL11.glViewport(0, 0, c.w, c.h);
            quad7(c.w * 0.2, c.h * 0.2, c.w * 0.8, c.h * 0.8, 0, 0.2F, 0.8F, 0.9F, 1);
        }));
        s.add(new Scenario("v7.fb_texture_bind", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb7();
            fb.bindFramebuffer(true);
            GL11.glClearColor(0.9F, 0.4F, 0.1F, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            quad7(0, 0, c.w * 0.5, c.h * 0.5, 0, 0.1F, 0.9F, 0.9F, 1);
            fb.unbindFramebuffer();
            GL11.glViewport(0, 0, c.w, c.h);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            quadUv7(c.w * 0.05, c.h * 0.05, c.w * 0.45, c.h * 0.95, 0, 0, 0, 1, 1);
            fb.bindFramebufferTexture();
            quadUv7(c.w * 0.55, c.h * 0.05, c.w * 0.95, c.h * 0.95, 0, 0, 1, 1, 0);
            fb.unbindFramebufferTexture();
        }));
        s.add(new Scenario("v7.fb_raw_bind", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb7();
            quad7(c.w * 0.05, c.h * 0.05, c.w * 0.45, c.h * 0.45, 0, 1, 0, 0, 1);
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL30.glBindFramebuffer(FRAMEBUFFER, fb.framebufferObject);
            GL11.glClearColor(0.2F, 0.2F, 0.7F, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            quad7(c.w * 0.25, c.h * 0.25, c.w * 0.75, c.h * 0.75, 0, 0, 1, 0, 1);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.func_153171_g(FRAMEBUFFER, 0);
            quad7(c.w * 0.55, c.h * 0.55, c.w * 0.95, c.h * 0.95, 0, 1, 1, 0, 1);
        }));
        s.add(new Scenario("v7.framebuffer_render", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb7();
            fb.bindFramebuffer(true);
            GL11.glClearColor(0.1F, 0.6F, 0.3F, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            quad7(c.w * 0.1, c.h * 0.6, c.w * 0.4, c.h * 0.9, 0, 0.9F, 0.9F, 0.9F, 1);
            fb.unbindFramebuffer();
            fb.framebufferRender(c.w, c.h);
        }));
        s.add(new Scenario("v7.viewport_batch", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glViewport(0, 0, c.w / 2, c.h / 2);
            quad7(0, 0, c.w, c.h, 0, 1, 0.5F, 0, 1); // the whole screen squeezed into the bottom left quarter
            GL11.glViewport(0, 0, c.w, c.h);
            quad7(c.w * 0.6, c.h * 0.1, c.w * 0.9, c.h * 0.4, 0, 0, 0.5F, 1, 1);
        }));
        s.add(new Scenario("v7.scissor", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(SCISSOR_TEST);
            GL11.glScissor(c.w / 4, c.h / 4, c.w / 2, c.h / 3);
            quad7(0, 0, c.w, c.h, 0, 0.9F, 0.3F, 0.6F, 1);
            GL11.glDisable(SCISSOR_TEST);
            quad7(c.w * 0.8, c.h * 0.8, c.w * 0.95, c.h * 0.95, 0, 0.3F, 0.9F, 0.6F, 1);
        }));
        s.add(new Scenario("v7.depth", BOTH, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(DEPTH_TEST);
            GL11.glDepthFunc(LEQUAL);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.5, 10, 1, 0, 0, 1); // near
            quad7(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, -10, 0, 1, 0, 1); // far: hidden where they overlap
            GL11.glDepthFunc(GREATER);
            quad7(c.w * 0.2, c.h * 0.6, c.w * 0.9, c.h * 0.9, 0, 0, 0, 1, 1); // only over the cleared depth: never
            quad7(c.w * 0.45, c.h * 0.05, c.w * 0.9, c.h * 0.45, -20, 1, 1, 0, 1); // farther than the far quad: nowhere drawn
            GL11.glDepthFunc(LEQUAL);
            GL11.glDepthMask(false);
            quad7(c.w * 0.6, c.h * 0.5, c.w * 0.95, c.h * 0.95, 20, 1, 0, 1, 1); // nearest, writes no depth
            GL11.glDepthMask(true);
            quad7(c.w * 0.7, c.h * 0.7, c.w * 0.85, c.h * 0.85, 0, 0, 1, 1, 1); // over it
            GL11.glDisable(DEPTH_TEST);
        }));
        s.add(new Scenario("v7.color_mask", WORLD, c -> {
            prologue7(c, 0.5F, 0.5F, 0.5F);
            GL11.glColorMask(true, false, true, true);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9, 0, 1, 0, 0, 1);
            GL11.glColorMask(false, true, false, true);
            quad7(c.w * 0.5, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0, 1, 1, 1);
            GL11.glColorMask(true, true, true, true);
        }));
        s.add(new Scenario("v7.cull_face", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(CULL_FACE);
            GL11.glCullFace(BACK);
            quad7(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, 1, 0, 0, 1); // front facing: drawn
            var t = t7();
            t.startDrawingQuads(); // reversed winding: culled
            t.setColorRGBA_F(0, 1, 0, 1);
            t.addVertex(c.w * 0.35, c.h * 0.1, 0);
            t.addVertex(c.w * 0.6, c.h * 0.1, 0);
            t.addVertex(c.w * 0.6, c.h * 0.9, 0);
            t.addVertex(c.w * 0.35, c.h * 0.9, 0);
            t.draw();
            GL11.glCullFace(FRONT);
            quad7(c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.5, 0, 0, 0, 1, 1); // front facing, front culled
            GL11.glFrontFace(CW);
            quad7(c.w * 0.65, c.h * 0.55, c.w * 0.95, c.h * 0.9, 0, 1, 1, 0, 1); // now back facing: drawn
            GL11.glFrontFace(CCW);
            GL11.glCullFace(BACK);
            GL11.glDisable(CULL_FACE);
        }));
        s.add(new Scenario("v7.fog_linear", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(FOG);
            GL11.glFogi(FOG_MODE, LINEAR);
            GL11.glFogf(FOG_START, 10);
            GL11.glFogf(FOG_END, 110);
            GL11.glFog(FOG_COLOR, floats(0.2F, 0.9F, 0.3F, 1));
            for (int k = 0; k < 5; k++) quad7(c.w * (0.02 + k * 0.196), c.h * 0.1, c.w * (0.18 + k * 0.196), c.h * 0.9, -k * 25, 0.9F, 0.2F, 0.6F, 1);
            GL11.glDisable(FOG);
        }));
        s.add(new Scenario("v7.fog_exp", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(FOG);
            GL11.glFogi(FOG_MODE, EXP);
            GL11.glFogf(FOG_DENSITY, 0.02F);
            GL11.glFog(FOG_COLOR, floats(0.9F, 0.9F, 0.9F, 1));
            for (int k = 0; k < 5; k++) quad7(c.w * (0.02 + k * 0.196), c.h * 0.1, c.w * (0.18 + k * 0.196), c.h * 0.9, -k * 25, 0.1F, 0.2F, 0.8F, 1);
            GL11.glDisable(FOG);
        }));
        s.add(new Scenario("v7.display_lists", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            int colored = c.list(), plain = c.list();
            GL11.glNewList(colored, COMPILE);
            GL11.glColor4f(0.9F, 0.4F, 0.1F, 1);
            quad7(0, 0, c.w * 0.2, c.h * 0.3, 0);
            GL11.glEndList();
            GL11.glNewList(plain, COMPILE_AND_EXECUTE); // drawn now in the current colour (white)
            quad7(c.w * 0.7, c.h * 0.05, c.w * 0.95, c.h * 0.3, 0);
            GL11.glEndList();
            GL11.glPushMatrix();
            GL11.glTranslatef(c.w * 0.05F, c.h * 0.05F, 0);
            GL11.glCallList(colored);
            GL11.glTranslatef(c.w * 0.3F, c.h * 0.5F, 0);
            GL11.glCallList(colored);
            GL11.glPopMatrix();
            GL11.glColor4f(0.2F, 0.5F, 1, 1);
            GL11.glPushMatrix();
            GL11.glTranslatef(0, c.h * 0.6F, 0);
            GL11.glCallList(plain); // inherits the colour set before the call
            GL11.glPopMatrix();
        }));
        s.add(new Scenario("v7.push_pop_attrib", WORLD, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glColor4f(0.2F, 0.8F, 0.2F, 1);
            GL11.glPushAttrib(ENABLE_BIT | COLOR_BUFFER_ATTRIB | CURRENT_BIT);
            GL11.glEnable(BLEND);
            GL11.glBlendFunc(ONE, ONE);
            GL11.glColor4f(0.8F, 0.1F, 0.1F, 1);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9, 0);
            GL11.glPopAttrib();
            quad7(c.w * 0.4, c.h * 0.3, c.w * 0.9, c.h * 0.7, 0); // opaque green again
        }));
        s.add(new Scenario("v7.stale_uv", WORLD, c -> {
            prologue7(c, 0.2F, 0.2F, 0.2F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            quadUv7(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0, 0, 0, 1, 1);
            GL11.glTexCoord2f(0.1F, 0.1F); // a red cell: what a Tessellator draw without coordinates samples
            quad7(c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0);
        }));
        s.add(new Scenario("v7.perspective", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.2F);
            GL11.glMatrixMode(PROJECTION);
            GL11.glLoadIdentity();
            double aspect = (double) c.h / c.w;
            GL11.glFrustum(-0.5, 0.5, -0.5 * aspect, 0.5 * aspect, 1, 100);
            GL11.glMatrixMode(MODELVIEW);
            GL11.glLoadIdentity();
            GL11.glTranslatef(0, -0.3F, -3);
            GL11.glRotatef(-65, 1, 0, 0);
            GL11.glEnable(TEXTURE_2D);
            GL11.glEnable(DEPTH_TEST);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            var t = t7();
            t.startDrawingQuads();
            t.addVertexWithUV(-1, -1, 0, 0, 4);
            t.addVertexWithUV(1, -1, 0, 4, 4);
            t.addVertexWithUV(1, 1, 0, 4, 0);
            t.addVertexWithUV(-1, 1, 0, 0, 0);
            t.draw();
            GL11.glDisable(DEPTH_TEST);
        }));

        // ---- 1.12.2: GlStateManager / BufferBuilder
        s.add(new Scenario("v12.solid", BOTH, c -> {
            prologue12(c, 0.1F, 0.2F, 0.3F);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.7, 0, 0.9F, 0.6F, 0.1F, 1);
            GlStateManager.color(0.2F, 0.9F, 0.4F, 1);
            quadPos12(c.w * 0.5, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0);
        }));
        s.add(new Scenario("v12.textured", BOTH, c -> {
            prologue12(c, 0.2F, 0.2F, 0.2F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            quadUv12(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0, 0, 0, 2, 2);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager.mcc$instance()
                    .bindTexture(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("legacyconnector", "textures/render_oracle/ramp.png"));
            GlStateManager.color(1, 1, 0.5F, 1);
            quadUv12(c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0, 0, 0, 1, 1);
        }));
        s.add(new Scenario("v12.alpha_test", WORLD, c -> {
            prologue12(c, 0.1F, 0.3F, 0.1F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.ramp);
            GlStateManager.enableAlpha();
            GlStateManager.alphaFunc(GREATER, 0.5F);
            quadUv12(c.w * 0.05, c.h * 0.05, c.w * 0.95, c.h * 0.45, 0, 0, 0, 1, 1);
            GlStateManager.alphaFunc(LESS, 0.3F);
            quadUv12(c.w * 0.05, c.h * 0.55, c.w * 0.95, c.h * 0.95, 0, 0, 0, 1, 1);
            GlStateManager.alphaFunc(GREATER, 0.1F);
        }));
        s.add(new Scenario("v12.blend_equation", WORLD, c -> {
            prologue12(c, 0.6F, 0.6F, 0.6F);
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(ONE, ONE);
            GlStateManager.glBlendEquation(FUNC_REVERSE_SUBTRACT);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0.5F, 0.2F, 0.1F, 1);
            GlStateManager.glBlendEquation(FUNC_ADD);
            GlStateManager.blendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
            GlStateManager.disableBlend();
        }));
        s.add(new Scenario("v12.texgen_screen", WORLD, c -> texgenScreen12(c, false)));
        s.add(new Scenario("v12.texgen_screen_glbind", WORLD, c -> texgenScreen12(c, true)));
        s.add(new Scenario("v12.texgen_projected_cube", WORLD_SKY, c -> projectedCube(c, true)));
        s.add(new Scenario("v12.program_units", WORLD, c -> programUnits(c, true)));
        s.add(new Scenario("v12.fb_alpha_carve", WORLD, c -> {
            prologue12(c, 0.1F, 0.2F, 0.8F);
            var fb = c.fb12();
            fb.setFramebufferColor(0.8F, 0.2F, 0.2F, 1);
            fb.framebufferClear();
            fb.bindFramebuffer(true);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(ZERO, ONE, ZERO, ONE_MINUS_SRC_ALPHA); // carve the alpha only
            quad12(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0, 1, 1, 1, 1);
            fb.unbindFramebuffer();
            GlStateManager.viewport(0, 0, c.w, c.h);
            GlStateManager.tryBlendFuncSeparate(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, ONE, ZERO);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(fb.framebufferTexture); // (v12.fb_texture_bind covers bindFramebufferTexture)
            quadUv12(0, 0, c.w, c.h, 0, 0, 1, 1, 0);
            GlStateManager.bindTexture(0);
            GlStateManager.disableBlend();
        }));
        s.add(new Scenario("v12.fb_switch_batch", BOTH, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb12();
            quad12(c.w * 0.05, c.h * 0.05, c.w * 0.45, c.h * 0.45, 0, 1, 0, 0, 1);
            fb.bindFramebuffer(true);
            GlStateManager.clearColor(0.2F, 0.2F, 0.7F, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            quad12(c.w * 0.25, c.h * 0.25, c.w * 0.75, c.h * 0.75, 0, 0, 1, 0, 1);
            legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$main().bindFramebuffer(true);
            quad12(c.w * 0.55, c.h * 0.55, c.w * 0.95, c.h * 0.95, 0, 1, 1, 0, 1);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(fb.framebufferTexture); // (v12.fb_texture_bind covers bindFramebufferTexture)
            quadUv12(c.w * 0.55, c.h * 0.05, c.w * 0.95, c.h * 0.45, 0, 0, 1, 1, 0);
            GlStateManager.bindTexture(0);
        }));
        s.add(new Scenario("v12.fb_texture_bind", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb12();
            legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$main().bindFramebuffer(true);
            fb.bindFramebuffer(true);
            GlStateManager.clearColor(0.9F, 0.4F, 0.1F, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            quad12(0, 0, c.w * 0.5, c.h * 0.5, 0, 0.1F, 0.9F, 0.9F, 1);
            legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$main().bindFramebuffer(true);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            quadUv12(c.w * 0.05, c.h * 0.05, c.w * 0.45, c.h * 0.95, 0, 0, 0, 1, 1);
            fb.bindFramebufferTexture();
            quadUv12(c.w * 0.55, c.h * 0.05, c.w * 0.95, c.h * 0.95, 0, 0, 1, 1, 0);
            fb.unbindFramebufferTexture();
        }));
        s.add(new Scenario("v12.clear_after_batch", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.6, 0, 1, 0, 0, 1);
            GlStateManager.clearColor(0.3F, 0.5F, 0.3F, 1);
            GlStateManager.clear(COLOR_BIT);
            quad12(c.w * 0.4, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0, 0, 0, 1, 1);
        }));
        s.add(new Scenario("v12.mask_clear_after_batch", ALL, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.6, 0, 1, 0, 0, 1);
            GlStateManager.enableBlend();
            quad12(c.w * 0.4, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0, 0.2F, 0.4F, 1, 0.7F);
            GlStateManager.disableBlend();
            GlStateManager.colorMask(false, false, false, true);
            GlStateManager.clearColor(0, 0, 0, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            GlStateManager.colorMask(true, true, true, true);
        }));
        s.add(new Scenario("v12.depth", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableDepth();
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.5, 10, 1, 0, 0, 1);
            quad12(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, -10, 0, 1, 0, 1);
            GlStateManager.depthMask(false);
            quad12(c.w * 0.6, c.h * 0.5, c.w * 0.95, c.h * 0.95, 20, 1, 0, 1, 1);
            GlStateManager.depthMask(true);
            quad12(c.w * 0.7, c.h * 0.7, c.w * 0.85, c.h * 0.85, 0, 0, 1, 1, 1);
            GlStateManager.disableDepth();
        }));
        s.add(new Scenario("v12.fog_linear", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableFog();
            GlStateManager.setFog(GlStateManager.FogMode.LINEAR);
            GlStateManager.setFogStart(10);
            GlStateManager.setFogEnd(110);
            GlStateManager.glFog(FOG_COLOR, floats(0.2F, 0.9F, 0.3F, 1));
            for (int k = 0; k < 5; k++) quad12(c.w * (0.02 + k * 0.196), c.h * 0.1, c.w * (0.18 + k * 0.196), c.h * 0.9, -k * 25, 0.9F, 0.2F, 0.6F, 1);
            GlStateManager.disableFog();
        }));
        // textured geometry under fog the legacy code set itself, in the world and in a sky renderer (The Betweenlands' rift overlay)
        s.add(new Scenario("v12.fog_linear_textured", WORLD_SKY, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            GlStateManager.enableFog();
            GlStateManager.setFog(GlStateManager.FogMode.LINEAR);
            GlStateManager.setFogStart(10);
            GlStateManager.setFogEnd(110);
            GlStateManager.glFog(FOG_COLOR, floats(0.2F, 0.9F, 0.3F, 1));
            for (int k = 0; k < 5; k++) quadUv12(c.w * (0.02 + k * 0.196), c.h * 0.1, c.w * (0.18 + k * 0.196), c.h * 0.9, -k * 25, 0, 0, 1, 1);
            GlStateManager.disableFog();
        }));
        s.add(new Scenario("v12.display_list", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            int id = c.list();
            GlStateManager.glNewList(id, COMPILE);
            GlStateManager.color(0.9F, 0.4F, 0.1F, 1);
            quadPos12(0, 0, c.w * 0.3, c.h * 0.3, 0);
            GlStateManager.glEndList();
            GlStateManager.pushMatrix();
            GlStateManager.translate(c.w * 0.1F, c.h * 0.1F, 0);
            GlStateManager.callList(id);
            GlStateManager.translate(c.w * 0.4F, c.h * 0.4F, 0);
            GlStateManager.callList(id);
            GlStateManager.popMatrix();
        }));
        s.add(new Scenario("v12.framebuffer_render", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb12();
            fb.bindFramebuffer(true);
            GlStateManager.clearColor(0.1F, 0.6F, 0.3F, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            quad12(c.w * 0.1, c.h * 0.6, c.w * 0.4, c.h * 0.9, 0, 0.9F, 0.9F, 0.9F, 1);
            fb.unbindFramebuffer();
            fb.framebufferRenderExt(c.w, c.h, true);
        }));

        // ---- 1.7.10 edge cases
        s.add(new Scenario("v7.clear_scissor_mask", WORLD, c -> {
            prologue7(c, 0.8F, 0.1F, 0.1F);
            GL11.glEnable(SCISSOR_TEST);
            GL11.glScissor(c.w / 8, c.h / 8, c.w / 3, c.h / 3);
            GL11.glClearColor(0.1F, 0.9F, 0.9F, 1);
            GL11.glClear(COLOR_BIT); // only inside the scissor box
            GL11.glScissor(c.w / 2, c.h / 2, c.w / 3, c.h / 3);
            GL11.glColorMask(false, true, false, true);
            GL11.glClearColor(0.9F, 0.9F, 0.9F, 1);
            GL11.glClear(COLOR_BIT); // only green, only inside the second box
            GL11.glColorMask(true, true, true, true);
            GL11.glDisable(SCISSOR_TEST);
            quad7(c.w * 0.05, c.h * 0.6, c.w * 0.3, c.h * 0.95, 0, 0.2F, 0.2F, 0.9F, 1);
        }));
        s.add(new Scenario("v7.depth_mask_clear", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(DEPTH_TEST);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.9, 10, 0.9F, 0.2F, 0.2F, 1); // near
            GL11.glDepthMask(false);
            GL11.glClear(DEPTH_BIT); // a depth clear under a closed depth mask clears nothing
            GL11.glDepthMask(true);
            quad7(c.w * 0.4, c.h * 0.2, c.w * 0.9, c.h * 0.8, -10, 0.2F, 0.9F, 0.2F, 1); // far: hidden where the near quad is
            GL11.glClear(DEPTH_BIT);
            quad7(c.w * 0.3, c.h * 0.4, c.w * 0.7, c.h * 0.6, -20, 0.2F, 0.3F, 0.9F, 1); // after a real depth clear: over both
            GL11.glDisable(DEPTH_TEST);
        }));
        s.add(new Scenario("v7.depth_funcs", WORLD, c -> depthFuncs(c, false)));
        s.add(new Scenario("v7.alpha_funcs", BOTH, c -> alphaFuncs(c, false)));
        s.add(new Scenario("v7.alpha_faint", BOTH, c -> alphaFaint(c, false)));
        s.add(new Scenario("v7.tess_modes", WORLD, c -> {
            prologue7(c, 0.05F, 0.05F, 0.1F);
            var t = t7();
            double w = c.w, h = c.h;
            t.startDrawing(TRIANGLES);
            t.setColorOpaque_F(1, 0.3F, 0.3F);
            t.addVertex(w * 0.05, h * 0.45, 0);
            t.addVertex(w * 0.30, h * 0.45, 0);
            t.addVertex(w * 0.17, h * 0.05, 0);
            t.draw();
            t.startDrawing(TRIANGLE_STRIP);
            t.setColorOpaque_F(0.3F, 1, 0.3F);
            t.addVertex(w * 0.35, h * 0.45, 0);
            t.addVertex(w * 0.35, h * 0.05, 0);
            t.setColorOpaque_F(0.3F, 0.3F, 1);
            t.addVertex(w * 0.50, h * 0.45, 0);
            t.addVertex(w * 0.55, h * 0.05, 0);
            t.draw();
            t.startDrawing(TRIANGLE_FAN);
            t.setColorOpaque_F(1, 1, 1);
            t.addVertex(w * 0.80, h * 0.25, 0);
            for (int k = 0; k <= 6; k++) {
                double an = Math.PI * 2 * k / 6;
                t.setColorOpaque_F((float) (0.5 + 0.5 * Math.cos(an)), 0.4F, (float) (0.5 + 0.5 * Math.sin(an)));
                t.addVertex(w * 0.80 + Math.cos(an) * h * 0.18, h * 0.25 + Math.sin(an) * h * 0.18, 0);
            }
            t.draw();
            t.startDrawing(QUAD_STRIP);
            t.setColorOpaque_F(0.9F, 0.7F, 0.1F);
            for (int k = 0; k < 4; k++) {
                t.addVertex(w * (0.05 + k * 0.12), h * 0.95, 0);
                t.addVertex(w * (0.05 + k * 0.12), h * 0.60 + (k & 1) * h * 0.08, 0);
            }
            t.draw();
            t.startDrawing(POLYGON);
            t.setColorOpaque_F(0.1F, 0.8F, 0.8F);
            for (int k = 0; k < 5; k++) {
                double an = Math.PI * 2 * k / 5 - Math.PI / 2;
                t.addVertex(w * 0.78 + Math.cos(an) * h * 0.17, h * 0.75 + Math.sin(an) * h * 0.17, 0);
            }
            t.draw();
        }));
        s.add(new Scenario("v7.lines", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            double w = c.w, h = c.h;
            GL11.glLineWidth(1);
            GL11.glBegin(LINES);
            GL11.glColor3f(1, 0.2F, 0.2F);
            GL11.glVertex2d(w * 0.05, h * 0.1);
            GL11.glVertex2d(w * 0.45, h * 0.1);
            GL11.glColor3f(0.2F, 1, 0.2F);
            GL11.glVertex2d(w * 0.05, h * 0.15);
            GL11.glVertex2d(w * 0.05, h * 0.45);
            GL11.glEnd();
            GL11.glLineWidth(4);
            GL11.glBegin(LINE_STRIP);
            GL11.glColor3f(0.9F, 0.9F, 0.2F);
            GL11.glVertex2d(w * 0.55, h * 0.1);
            GL11.glVertex2d(w * 0.95, h * 0.1);
            GL11.glVertex2d(w * 0.95, h * 0.45);
            GL11.glEnd();
            GL11.glBegin(LINE_LOOP);
            GL11.glColor3f(0.2F, 0.6F, 1);
            GL11.glVertex2d(w * 0.1, h * 0.55);
            GL11.glVertex2d(w * 0.4, h * 0.55);
            GL11.glVertex2d(w * 0.4, h * 0.9);
            GL11.glVertex2d(w * 0.1, h * 0.9);
            GL11.glEnd();
            var t = t7();
            t.startDrawing(LINES);
            t.setColorOpaque_I(0xE040E0);
            t.addVertex(w * 0.55, h * 0.6, 0);
            t.addVertex(w * 0.9, h * 0.6, 0);
            t.addVertex(w * 0.55, h * 0.85, 0);
            t.addVertex(w * 0.9, h * 0.85, 0);
            t.draw();
            GL11.glLineWidth(1);
        }));
        s.add(new Scenario("v7.tess_translation_color", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.15F);
            var t = t7();
            t.setTranslation(c.w * 0.5, c.h * 0.1, 0);
            t.startDrawingQuads();
            t.setColorOpaque_I(0xE08020);
            t.addVertex(0, c.h * 0.3, 0);
            t.addVertex(c.w * 0.4, c.h * 0.3, 0);
            t.addVertex(c.w * 0.4, 0, 0);
            t.addVertex(0, 0, 0);
            t.draw();
            t.setTranslation(0, 0, 0);
            t.startDrawingQuads();
            t.addTranslation(c.w * 0.05F, c.h * 0.5F, 0);
            t.setColorRGBA_I(0x20C0E0, 255);
            t.addVertex(0, c.h * 0.4, 0);
            t.addVertex(c.w * 0.3, c.h * 0.4, 0);
            t.addVertex(c.w * 0.3, 0, 0);
            t.addVertex(0, 0, 0);
            t.addTranslation(-c.w * 0.05F, -c.h * 0.5F, 0);
            t.draw();
            GL11.glColor4f(0.3F, 0.9F, 0.3F, 1);
            t.startDrawingQuads();
            t.disableColor();
            t.setColorOpaque_F(1, 0, 0); // ignored: the GL colour (green) applies
            t.addVertex(c.w * 0.5, c.h * 0.95, 0);
            t.addVertex(c.w * 0.95, c.h * 0.95, 0);
            t.addVertex(c.w * 0.95, c.h * 0.55, 0);
            t.addVertex(c.w * 0.5, c.h * 0.55, 0);
            t.draw();
        }));
        s.add(new Scenario("v7.texture_wrap", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            quadUv7(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, -1, -1, 2, 2); // repeat
            GL11.glTexParameteri(TEXTURE_2D, WRAP_S, CLAMP); // the legacy GL_CLAMP
            GL11.glTexParameteri(TEXTURE_2D, WRAP_T, CLAMP);
            quadUv7(c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9, 0, -1, -1, 2, 2);
            GL11.glTexParameteri(TEXTURE_2D, WRAP_S, MIRRORED_REPEAT);
            GL11.glTexParameteri(TEXTURE_2D, WRAP_T, CLAMP_TO_EDGE);
            quadUv7(c.w * 0.65, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, -1, -1, 2, 2);
            GL11.glTexParameteri(TEXTURE_2D, WRAP_S, REPEAT);
            GL11.glTexParameteri(TEXTURE_2D, WRAP_T, REPEAT);
        }));
        s.add(new Scenario("v7.texture_linear", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.ramp);
            GL11.glTexParameteri(TEXTURE_2D, TEX_MAG, LINEAR);
            quadUv7(c.w * 0.05, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0, 0, 0, 1, 1);
            GL11.glTexParameteri(TEXTURE_2D, TEX_MAG, NEAREST);
        }));
        s.add(new Scenario("v7.mirror_cull", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(CULL_FACE);
            GL11.glCullFace(BACK);
            quad7(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, 0.9F, 0.9F, 0.9F, 1); // front facing: drawn
            GL11.glPushMatrix();
            GL11.glTranslatef(c.w, 0, 0);
            GL11.glScalef(-1, 1, 1); // a mirror turns front faces into back faces
            quad7(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.45, 0, 0.9F, 0.2F, 0.2F, 1); // culled
            var t = t7();
            t.startDrawingQuads(); // reversed winding, mirrored: front facing again
            t.setColorRGBA_F(0.2F, 0.9F, 0.2F, 1);
            t.addVertex(c.w * 0.05, c.h * 0.55, 0);
            t.addVertex(c.w * 0.3, c.h * 0.55, 0);
            t.addVertex(c.w * 0.3, c.h * 0.9, 0);
            t.addVertex(c.w * 0.05, c.h * 0.9, 0);
            t.draw();
            GL11.glPopMatrix();
            GL11.glDisable(CULL_FACE);
        }));
        s.add(new Scenario("v7.matrix_stack", WORLD, c -> {
            prologue7(c, 0.05F, 0.05F, 0.05F);
            float r = c.h * 0.3F;
            GL11.glPushMatrix();
            GL11.glTranslatef(c.w * 0.3F, c.h * 0.5F, 0);
            for (int k = 0; k < 4; k++) {
                GL11.glPushMatrix();
                GL11.glRotatef(k * 22.5F, 0, 0, 1);
                GL11.glScalef(1 - k * 0.2F, 1 - k * 0.2F, 1);
                quad7(-r, -r, r, r, 0, 0.25F * k, 0.9F - 0.2F * k, 0.5F, 1);
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
            GL11.glPushMatrix();
            GL11.glLoadMatrix(matrix(new org.joml.Matrix4f().setOrtho(0, c.w, c.h, 0, -1000, 1000).translate(c.w * 0.65F, c.h * 0.2F, 0)));
            GL11.glMatrixMode(PROJECTION);
            GL11.glLoadIdentity(); // the load above carried the projection into the model-view matrix
            GL11.glMatrixMode(MODELVIEW);
            GL11.glMultMatrix(matrix(new org.joml.Matrix4f().scaling(2, 1, 1)));
            quad7(0, 0, c.w * 0.1, c.h * 0.6, 0, 0.9F, 0.6F, 0.1F, 1);
            GL11.glPopMatrix();
            ortho7(c);
        }));
        s.add(new Scenario("v7.display_list_nested", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            int inner = c.list(), outer = c.list();
            GL11.glNewList(inner, COMPILE);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            quadUv7(0, 0, c.w * 0.2, c.h * 0.3, 0, 0, 0, 1, 1);
            GL11.glDisable(TEXTURE_2D);
            GL11.glEndList();
            GL11.glNewList(outer, COMPILE);
            GL11.glTranslatef(c.w * 0.05F, c.h * 0.05F, 0); // a matrix change inside a list stays after the call
            GL11.glCallList(inner);
            GL11.glColor4f(0.9F, 0.8F, 0.1F, 1);
            quad7(c.w * 0.25, 0, c.w * 0.45, c.h * 0.3, 0);
            GL11.glEndList();
            GL11.glCallList(outer);
            GL11.glTranslatef(0, c.h * 0.3F, 0);
            GL11.glCallList(outer); // the inner textured quad now in the list's colour
            quad7(c.w * 0.5, c.h * 0.0, c.w * 0.6, c.h * 0.1, 0); // the colour and the translations persist
            GL11.glLoadIdentity();
            GL11.glColor4f(1, 1, 1, 1);
        }));
        s.add(new Scenario("v7.big_batch", BOTH, c -> {
            prologue7(c, 0, 0, 0);
            var t = t7();
            int nx = 160, ny = 90;
            double cw = (double) c.w / nx, ch = (double) c.h / ny;
            t.startDrawingQuads();
            for (int y = 0; y < ny; y++) {
                for (int x = 0; x < nx; x++) {
                    t.setColorOpaque_I((x * 255 / nx) << 16 | (y * 255 / ny) << 8 | ((x + y) & 1) * 200);
                    t.addVertex(x * cw, (y + 1) * ch, 0);
                    t.addVertex((x + 1) * cw, (y + 1) * ch, 0);
                    t.addVertex((x + 1) * cw, y * ch, 0);
                    t.addVertex(x * cw, y * ch, 0);
                }
            }
            t.draw();
        }));
        s.add(new Scenario("v7.empty_draws", WORLD, c -> {
            prologue7(c, 0.1F, 0.2F, 0.1F);
            var t = t7();
            t.startDrawingQuads();
            t.draw(); // nothing
            GL11.glBegin(QUADS);
            GL11.glEnd(); // nothing
            t.startDrawingQuads();
            t.setColorOpaque_F(1, 0, 0);
            t.addVertex(c.w * 0.1, c.h * 0.9, 0);
            t.addVertex(c.w * 0.9, c.h * 0.9, 0);
            t.addVertex(c.w * 0.9, c.h * 0.1, 0);
            t.draw(); // an incomplete quad draws nothing
            quad7(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0, 0.2F, 0.4F, 0.9F, 1);
        }));
        s.add(new Scenario("v7.fb_nested", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            var a = c.fb7();
            var b = c.fb7();
            a.bindFramebuffer(true);
            GL11.glClearColor(0.8F, 0.2F, 0.2F, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            quad7(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.5, 0, 1, 1, 1, 1);
            b.bindFramebuffer(true); // straight from one framebuffer to the other
            GL11.glClearColor(0.2F, 0.2F, 0.8F, 1);
            GL11.glClear(COLOR_BIT | DEPTH_BIT);
            quad7(c.w * 0.5, c.h * 0.5, c.w * 0.9, c.h * 0.9, 0, 1, 1, 0, 1);
            b.unbindFramebuffer(); // back to the screen, not to the first framebuffer
            GL11.glViewport(0, 0, c.w, c.h);
            quad7(c.w * 0.4, c.h * 0.05, c.w * 0.6, c.h * 0.2, 0, 0.2F, 0.9F, 0.2F, 1);
            GL11.glEnable(TEXTURE_2D);
            a.bindFramebufferTexture();
            quadUv7(c.w * 0.05, c.h * 0.3, c.w * 0.45, c.h * 0.95, 0, 0, 1, 1, 0);
            b.bindFramebufferTexture();
            quadUv7(c.w * 0.55, c.h * 0.3, c.w * 0.95, c.h * 0.95, 0, 0, 1, 1, 0);
            b.unbindFramebufferTexture();
        }));
        s.add(new Scenario("v7.texture_tint_blend", BOTH, c -> {
            prologue7(c, 0.3F, 0.3F, 0.3F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            GL11.glEnable(BLEND);
            GL11.glColor4f(1, 0.5F, 0.2F, 0.6F);
            quadUv7(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0, 0, 0, 1, 1);
            var t = t7();
            t.startDrawingQuads(); // the vertex colour replaces the GL colour
            t.setColorRGBA_F(0.2F, 1, 0.4F, 0.5F);
            t.addVertexWithUV(c.w * 0.55, c.h * 0.9, 0, 0, 1);
            t.addVertexWithUV(c.w * 0.95, c.h * 0.9, 0, 1, 1);
            t.addVertexWithUV(c.w * 0.95, c.h * 0.1, 0, 1, 0);
            t.addVertexWithUV(c.w * 0.55, c.h * 0.1, 0, 0, 0);
            t.draw();
            GL11.glDisable(BLEND);
            GL11.glColor4f(1, 1, 1, 1);
        }));
        s.add(new Scenario("v7.fog_textured_blend", WORLD_SKY, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glEnable(FOG);
            GL11.glFogi(FOG_MODE, LINEAR);
            GL11.glFogf(FOG_START, 0);
            GL11.glFogf(FOG_END, 120);
            GL11.glFog(FOG_COLOR, floats(0.6F, 0.7F, 0.9F, 1));
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            GL11.glEnable(BLEND);
            for (int k = 0; k < 4; k++) quadUv7(c.w * (0.02 + k * 0.245), c.h * 0.1, c.w * (0.22 + k * 0.245), c.h * 0.9, -k * 30, 0, 0, 1, 1);
            GL11.glDisable(BLEND);
            GL11.glDisable(FOG);
        }));
        s.add(new Scenario("v7.color_bytes", WORLD, c -> {
            prologue7(c, 0.1F, 0.1F, 0.1F);
            GL11.glColor4ub((byte) 200, (byte) 40, (byte) 90, (byte) 255);
            quad7(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0);
            GL11.glColor3ub((byte) 30, (byte) 220, (byte) 160);
            quad7(c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0);
            GL11.glColor4f(1, 1, 1, 1);
        }));

        // ---- 1.12.2: the 1.7.10 cases through GlStateManager / BufferBuilder, and edge cases
        s.add(new Scenario("v12.vertex_colors", BOTH, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(c.w * 0.05, c.h * 0.9, 0).color(1F, 0F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.45, c.h * 0.9, 0).color(0F, 1F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.45, c.h * 0.1, 0).color(0F, 0F, 1F, 1F).endVertex();
            bb.pos(c.w * 0.05, c.h * 0.1, 0).color(1F, 1F, 1F, 1F).endVertex();
            t.draw();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR); // the int colour overload
            bb.pos(c.w * 0.55, c.h * 0.9, 0).color(255, 128, 0, 255).endVertex();
            bb.pos(c.w * 0.95, c.h * 0.9, 0).color(0, 128, 255, 255).endVertex();
            bb.pos(c.w * 0.95, c.h * 0.1, 0).color(128, 255, 0, 255).endVertex();
            bb.pos(c.w * 0.55, c.h * 0.1, 0).color(255, 0, 128, 255).endVertex();
            t.draw();
        }));
        s.add(new Scenario("v12.buffer_modes", WORLD, c -> {
            prologue12(c, 0.05F, 0.05F, 0.1F);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            double w = c.w, h = c.h;
            bb.begin(TRIANGLES, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(w * 0.05, h * 0.45, 0).color(1F, 0.3F, 0.3F, 1F).endVertex();
            bb.pos(w * 0.30, h * 0.45, 0).color(1F, 0.3F, 0.3F, 1F).endVertex();
            bb.pos(w * 0.17, h * 0.05, 0).color(1F, 0.3F, 0.3F, 1F).endVertex();
            t.draw();
            bb.begin(TRIANGLE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(w * 0.35, h * 0.45, 0).color(0.3F, 1F, 0.3F, 1F).endVertex();
            bb.pos(w * 0.35, h * 0.05, 0).color(0.3F, 1F, 0.3F, 1F).endVertex();
            bb.pos(w * 0.50, h * 0.45, 0).color(0.3F, 0.3F, 1F, 1F).endVertex();
            bb.pos(w * 0.55, h * 0.05, 0).color(0.3F, 0.3F, 1F, 1F).endVertex();
            t.draw();
            bb.begin(TRIANGLE_FAN, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(w * 0.80, h * 0.25, 0).color(1F, 1F, 1F, 1F).endVertex();
            for (int k = 0; k <= 6; k++) {
                double an = Math.PI * 2 * k / 6;
                bb.pos(w * 0.80 + Math.cos(an) * h * 0.18, h * 0.25 + Math.sin(an) * h * 0.18, 0)
                        .color((float) (0.5 + 0.5 * Math.cos(an)), 0.4F, (float) (0.5 + 0.5 * Math.sin(an)), 1F).endVertex();
            }
            t.draw();
            GlStateManager.glLineWidth(3);
            bb.begin(LINES, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(w * 0.05, h * 0.6, 0).color(0.9F, 0.9F, 0.2F, 1F).endVertex();
            bb.pos(w * 0.45, h * 0.6, 0).color(0.9F, 0.9F, 0.2F, 1F).endVertex();
            t.draw();
            bb.begin(LINE_STRIP, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(w * 0.55, h * 0.6, 0).color(0.2F, 0.7F, 1F, 1F).endVertex();
            bb.pos(w * 0.95, h * 0.6, 0).color(0.2F, 0.7F, 1F, 1F).endVertex();
            bb.pos(w * 0.95, h * 0.95, 0).color(0.2F, 0.7F, 1F, 1F).endVertex();
            t.draw();
            GlStateManager.glLineWidth(1);
        }));
        s.add(new Scenario("v12.flat_shading", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.shadeModel(FLAT);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(c.w * 0.1, c.h * 0.9, 0).color(1F, 0F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.9, c.h * 0.9, 0).color(0F, 1F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.9, c.h * 0.1, 0).color(0F, 0F, 1F, 1F).endVertex();
            bb.pos(c.w * 0.1, c.h * 0.1, 0).color(1F, 1F, 0F, 1F).endVertex();
            t.draw();
            GlStateManager.shadeModel(SMOOTH);
        }));
        s.add(new Scenario("v12.blend_factors", WORLD, c -> {
            prologue12(c, 0.4F, 0.5F, 0.6F);
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            quad12(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, 0.8F, 0.2F, 0.1F, 0.5F);
            GlStateManager.blendFunc(GlStateManager.SourceFactor.DST_COLOR, GlStateManager.DestFactor.ZERO);
            quad12(c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9, 0, 0.9F, 0.4F, 0.2F, 1);
            GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                    GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
            quad12(c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0, 0.7F, 0.7F, 0.2F, 1);
            GlStateManager.tryBlendFuncSeparate(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, ONE, ZERO);
            GlStateManager.disableBlend();
        }));
        s.add(new Scenario("v12.blend_profile", WORLD, c -> {
            prologue12(c, 0.2F, 0.3F, 0.2F);
            GlStateManager.enableBlendProfile(GlStateManager.Profile.TRANSPARENT_MODEL);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            quadUv12(c.w * 0.1, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0, 0, 1, 1);
            GlStateManager.disableBlendProfile(GlStateManager.Profile.TRANSPARENT_MODEL);
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.disableAlpha();
        }));
        s.add(new Scenario("v12.color_mask", WORLD, c -> {
            prologue12(c, 0.5F, 0.5F, 0.5F);
            GlStateManager.colorMask(true, false, true, true);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9, 0, 1, 0, 0, 1);
            GlStateManager.colorMask(false, true, false, true);
            quad12(c.w * 0.5, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, 0, 1, 1, 1);
            GlStateManager.colorMask(true, true, true, true);
        }));
        s.add(new Scenario("v12.cull_face", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableCull();
            GlStateManager.cullFace(GlStateManager.CullFace.BACK);
            quad12(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, 1, 0, 0, 1); // front facing: drawn
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR); // reversed winding: culled
            bb.pos(c.w * 0.35, c.h * 0.1, 0).color(0F, 1F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.6, c.h * 0.1, 0).color(0F, 1F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.6, c.h * 0.9, 0).color(0F, 1F, 0F, 1F).endVertex();
            bb.pos(c.w * 0.35, c.h * 0.9, 0).color(0F, 1F, 0F, 1F).endVertex();
            t.draw();
            GlStateManager.cullFace(GlStateManager.CullFace.FRONT);
            quad12(c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.5, 0, 0, 0, 1, 1); // front facing, front culled
            GlStateManager.cullFace(GlStateManager.CullFace.BACK);
            GlStateManager.disableCull();
        }));
        s.add(new Scenario("v12.fog_exp", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableFog();
            GlStateManager.setFog(GlStateManager.FogMode.EXP);
            GlStateManager.setFogDensity(0.02F);
            GlStateManager.glFog(FOG_COLOR, floats(0.9F, 0.9F, 0.9F, 1));
            for (int k = 0; k < 5; k++) quad12(c.w * (0.02 + k * 0.196), c.h * 0.1, c.w * (0.18 + k * 0.196), c.h * 0.9, -k * 25, 0.1F, 0.2F, 0.8F, 1);
            GlStateManager.disableFog();
        }));
        s.add(new Scenario("v12.perspective", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.2F);
            GlStateManager.matrixMode(PROJECTION);
            GlStateManager.loadIdentity();
            float aspect = (float) c.h / c.w;
            GlStateManager.multMatrix(matrix(new org.joml.Matrix4f().frustum(-0.5F, 0.5F, -0.5F * aspect, 0.5F * aspect, 1, 100)));
            GlStateManager.matrixMode(MODELVIEW);
            GlStateManager.loadIdentity();
            GlStateManager.translate(0, -0.3F, -3);
            GlStateManager.rotate(-65, 1, 0, 0);
            GlStateManager.enableTexture2D();
            GlStateManager.enableDepth();
            GlStateManager.bindTexture(c.tex.checker);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_TEX);
            bb.pos(-1, -1, 0).tex(0, 4).endVertex();
            bb.pos(1, -1, 0).tex(4, 4).endVertex();
            bb.pos(1, 1, 0).tex(4, 0).endVertex();
            bb.pos(-1, 1, 0).tex(0, 0).endVertex();
            t.draw();
            GlStateManager.disableDepth();
        }));
        s.add(new Scenario("v12.push_pop_attrib", WORLD, c -> {
            prologue12(c, 0.2F, 0.2F, 0.2F);
            GlStateManager.color(0.2F, 0.8F, 0.2F, 1);
            GlStateManager.pushAttrib();
            GlStateManager.enableBlend();
            GlStateManager.blendFunc(ONE, ONE);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9, 0, 0.8F, 0.1F, 0.1F, 1);
            GlStateManager.popAttrib();
            quadPos12(c.w * 0.4, c.h * 0.3, c.w * 0.9, c.h * 0.7, 0); // opaque, in the colour set before the push
        }));
        s.add(new Scenario("v12.scissor", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glEnable(SCISSOR_TEST);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glScissor(c.w / 4, c.h / 4, c.w / 2, c.h / 3);
            quad12(0, 0, c.w, c.h, 0, 0.9F, 0.3F, 0.6F, 1);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glDisable(SCISSOR_TEST);
            quad12(c.w * 0.8, c.h * 0.8, c.w * 0.95, c.h * 0.95, 0, 0.3F, 0.9F, 0.6F, 1);
        }));
        s.add(new Scenario("v12.clear_scissor_mask", WORLD, c -> {
            prologue12(c, 0.8F, 0.1F, 0.1F);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glEnable(SCISSOR_TEST);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glScissor(c.w / 8, c.h / 8, c.w / 3, c.h / 3);
            GlStateManager.clearColor(0.1F, 0.9F, 0.9F, 1);
            GlStateManager.clear(COLOR_BIT);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glScissor(c.w / 2, c.h / 2, c.w / 3, c.h / 3);
            GlStateManager.colorMask(false, true, false, true);
            GlStateManager.clearColor(0.9F, 0.9F, 0.9F, 1);
            GlStateManager.clear(COLOR_BIT);
            GlStateManager.colorMask(true, true, true, true);
            legacyconnector.v1_12_2.org.lwjgl.opengl.GL11.glDisable(SCISSOR_TEST);
            quad12(c.w * 0.05, c.h * 0.6, c.w * 0.3, c.h * 0.95, 0, 0.2F, 0.2F, 0.9F, 1);
        }));
        s.add(new Scenario("v12.depth_funcs", WORLD, c -> depthFuncs(c, true)));
        s.add(new Scenario("v12.alpha_funcs", BOTH, c -> alphaFuncs(c, true)));
        s.add(new Scenario("v12.alpha_faint", BOTH, c -> alphaFaint(c, true)));
        s.add(new Scenario("v12.texgen_object", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            GlStateManager.texGen(GlStateManager.TexGen.S, OBJECT_LINEAR);
            GlStateManager.texGen(GlStateManager.TexGen.T, OBJECT_LINEAR);
            GlStateManager.texGen(GlStateManager.TexGen.S, OBJECT_PLANE, floats(1F / 64, 0, 0, 0));
            GlStateManager.texGen(GlStateManager.TexGen.T, OBJECT_PLANE, floats(0, 1F / 64, 0, 0));
            GlStateManager.enableTexGenCoord(GlStateManager.TexGen.S);
            GlStateManager.enableTexGenCoord(GlStateManager.TexGen.T);
            quadPos12(c.w * 0.05, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.S);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.T);
        }));
        s.add(new Scenario("v12.texture_matrix", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            GlStateManager.matrixMode(TEXTURE);
            GlStateManager.loadIdentity();
            GlStateManager.translate(0.25F, 0.125F, 0);
            GlStateManager.scale(2, 3, 1);
            GlStateManager.matrixMode(MODELVIEW);
            quadUv12(c.w * 0.05, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0, 0, 0, 1, 1);
            GlStateManager.matrixMode(TEXTURE);
            GlStateManager.loadIdentity();
            GlStateManager.matrixMode(MODELVIEW);
        }));
        s.add(new Scenario("v12.texture_wrap", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            quadUv12(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, -1, -1, 2, 2);
            GlStateManager.glTexParameteri(TEXTURE_2D, WRAP_S, CLAMP);
            GlStateManager.glTexParameteri(TEXTURE_2D, WRAP_T, CLAMP_TO_EDGE);
            quadUv12(c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9, 0, -1, -1, 2, 2);
            GlStateManager.glTexParameteri(TEXTURE_2D, WRAP_S, MIRRORED_REPEAT);
            GlStateManager.glTexParameteri(TEXTURE_2D, WRAP_T, REPEAT);
            quadUv12(c.w * 0.65, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0, -1, -1, 2, 2);
            GlStateManager.glTexParameteri(TEXTURE_2D, WRAP_S, REPEAT);
        }));
        s.add(new Scenario("v12.viewport_batch", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.viewport(0, 0, c.w / 2, c.h / 2);
            quad12(0, 0, c.w, c.h, 0, 1, 0.5F, 0, 1);
            GlStateManager.viewport(0, 0, c.w, c.h);
            quad12(c.w * 0.6, c.h * 0.1, c.w * 0.9, c.h * 0.4, 0, 0, 0.5F, 1, 1);
        }));
        s.add(new Scenario("v12.mirror_cull", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.enableCull();
            quad12(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, 0.9F, 0.9F, 0.9F, 1);
            GlStateManager.pushMatrix();
            GlStateManager.translate(c.w, 0, 0);
            GlStateManager.scale(-1, 1, 1);
            quad12(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0, 0.9F, 0.2F, 0.2F, 1); // culled
            GlStateManager.popMatrix();
            GlStateManager.disableCull();
        }));
        s.add(new Scenario("v12.color_array_overrides", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            GlStateManager.color(1, 0.2F, 0.2F, 1);
            quad12(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0, 0.2F, 0.9F, 0.3F, 1); // the vertex colour wins
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            quadUv12(c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0, 0, 0, 1, 1); // no colour element: tinted by the current colour
            GlStateManager.color(1, 1, 1, 1);
        }));
        s.add(new Scenario("v12.buffer_translation_colors", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.15F);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
            bb.setTranslation(c.w * 0.5, c.h * 0.1, 0);
            bb.pos(0, c.h * 0.3, 0).color(0.9F, 0.5F, 0.1F, 1F).endVertex();
            bb.pos(c.w * 0.4, c.h * 0.3, 0).color(0.9F, 0.5F, 0.1F, 1F).endVertex();
            bb.pos(c.w * 0.4, 0, 0).color(0.9F, 0.5F, 0.1F, 1F).endVertex();
            bb.pos(0, 0, 0).color(0.9F, 0.5F, 0.1F, 1F).endVertex();
            bb.setTranslation(0, 0, 0);
            bb.pos(c.w * 0.05, c.h * 0.95, 0).color(1F, 1F, 1F, 1F).endVertex();
            bb.pos(c.w * 0.45, c.h * 0.95, 0).color(1F, 1F, 1F, 1F).endVertex();
            bb.pos(c.w * 0.45, c.h * 0.55, 0).color(1F, 1F, 1F, 1F).endVertex();
            bb.pos(c.w * 0.05, c.h * 0.55, 0).color(1F, 1F, 1F, 1F).endVertex();
            bb.putColorRGB_F4(0.2F, 0.8F, 0.9F); // all four vertices of the last quad
            bb.putColorMultiplier(0.5F, 0.5F, 0.5F, 4); // its first vertex darker
            t.draw();
        }));
        s.add(new Scenario("v12.big_batch", BOTH, c -> {
            prologue12(c, 0, 0, 0);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            int nx = 200, ny = 200; // 40000 quads: more than the Tessellator's initial buffer holds
            double cw = (double) c.w / nx, ch = (double) c.h / ny;
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
            for (int y = 0; y < ny; y++) {
                for (int x = 0; x < nx; x++) {
                    int r = x * 255 / nx, g = y * 255 / ny, b = ((x + y) & 1) * 200;
                    bb.pos(x * cw, (y + 1) * ch, 0).color(r, g, b, 255).endVertex();
                    bb.pos((x + 1) * cw, (y + 1) * ch, 0).color(r, g, b, 255).endVertex();
                    bb.pos((x + 1) * cw, y * ch, 0).color(r, g, b, 255).endVertex();
                    bb.pos(x * cw, y * ch, 0).color(r, g, b, 255).endVertex();
                }
            }
            t.draw();
        }));
        s.add(new Scenario("v12.empty_draws", WORLD, c -> {
            prologue12(c, 0.1F, 0.2F, 0.1F);
            var t = t12();
            t.getBuffer().begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
            t.draw(); // nothing
            quad12(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0, 0.2F, 0.4F, 0.9F, 1);
        }));
        s.add(new Scenario("v12.vertex_buffer", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var t = t12();
            BufferBuilder bb = t.getBuffer();
            bb.begin(QUADS, DefaultVertexFormats.POSITION_COLOR);
            bb.pos(c.w * 0.1, c.h * 0.9, 0).color(0.9F, 0.3F, 0.1F, 1F).endVertex();
            bb.pos(c.w * 0.6, c.h * 0.9, 0).color(0.9F, 0.9F, 0.1F, 1F).endVertex();
            bb.pos(c.w * 0.6, c.h * 0.1, 0).color(0.1F, 0.9F, 0.4F, 1F).endVertex();
            bb.pos(c.w * 0.1, c.h * 0.1, 0).color(0.1F, 0.3F, 0.9F, 1F).endVertex();
            bb.finishDrawing();
            bb.reset();
            var vb = new legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.VertexBuffer(DefaultVertexFormats.POSITION_COLOR);
            vb.bufferData(bb.getByteBuffer());
            vb.bindBuffer();
            GlStateManager.glEnableClientState(0x8074); // GL_VERTEX_ARRAY
            GlStateManager.glVertexPointer(3, 0x1406, 16, 0);
            GlStateManager.glEnableClientState(0x8076); // GL_COLOR_ARRAY
            GlStateManager.glColorPointer(4, 0x1401, 16, 12);
            vb.drawArrays(QUADS);
            GlStateManager.pushMatrix();
            GlStateManager.translate(c.w * 0.35F, c.h * 0.05F, 0); // the same buffer drawn again elsewhere
            vb.drawArrays(QUADS);
            GlStateManager.popMatrix();
            vb.unbindBuffer();
            GlStateManager.glDisableClientState(0x8074);
            GlStateManager.glDisableClientState(0x8076);
            vb.deleteGlBuffers();
        }));
        s.add(new Scenario("v12.display_list_nested", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            int inner = c.list(), outer = c.list();
            GlStateManager.glNewList(inner, COMPILE);
            quad12(0, 0, c.w * 0.2, c.h * 0.3, 0, 0.9F, 0.4F, 0.1F, 1);
            GlStateManager.glEndList();
            GlStateManager.glNewList(outer, COMPILE);
            GlStateManager.translate(c.w * 0.05F, c.h * 0.05F, 0);
            GlStateManager.callList(inner);
            GlStateManager.color(0.2F, 0.6F, 0.9F, 1);
            quadPos12(c.w * 0.25, 0, c.w * 0.45, c.h * 0.3, 0);
            GlStateManager.glEndList();
            GlStateManager.callList(outer);
            GlStateManager.translate(0, c.h * 0.35F, 0);
            GlStateManager.callList(outer);
            GlStateManager.loadIdentity();
            GlStateManager.color(1, 1, 1, 1);
        }));
        s.add(new Scenario("v12.fb_clear_then_draw", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb12();
            fb.setFramebufferColor(0.9F, 0.9F, 0.1F, 1);
            fb.framebufferClear(); // 1.12 returned to the screen afterwards
            GlStateManager.viewport(0, 0, c.w, c.h);
            quad12(c.w * 0.2, c.h * 0.2, c.w * 0.8, c.h * 0.8, 0, 0.2F, 0.8F, 0.9F, 1);
        }));
        s.add(new Scenario("v12.fb_raw_bind", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var fb = c.fb12();
            quad12(c.w * 0.05, c.h * 0.05, c.w * 0.45, c.h * 0.45, 0, 1, 0, 0, 1);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(FRAMEBUFFER, fb.framebufferObject);
            GlStateManager.clearColor(0.2F, 0.2F, 0.7F, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            quad12(c.w * 0.25, c.h * 0.25, c.w * 0.75, c.h * 0.75, 0, 0, 1, 0, 1);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glBindFramebuffer(FRAMEBUFFER, 0);
            quad12(c.w * 0.55, c.h * 0.55, c.w * 0.95, c.h * 0.95, 0, 1, 1, 0, 1);
        }));
        s.add(new Scenario("v12.fb_alpha_carve_helper", WORLD, c -> {
            prologue12(c, 0.1F, 0.2F, 0.8F);
            var fb = c.fb12();
            fb.setFramebufferColor(0.8F, 0.2F, 0.2F, 1);
            fb.framebufferClear();
            fb.bindFramebuffer(true);
            GlStateManager.enableBlend();
            legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glBlendFunc(ZERO, ONE, ZERO, ONE_MINUS_SRC_ALPHA);
            quad12(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0, 1, 1, 1, 1);
            fb.unbindFramebuffer();
            GlStateManager.viewport(0, 0, c.w, c.h);
            GlStateManager.tryBlendFuncSeparate(SRC_ALPHA, ONE_MINUS_SRC_ALPHA, ONE, ZERO);
            GlStateManager.enableTexture2D();
            fb.bindFramebufferTexture();
            quadUv12(0, 0, c.w, c.h, 0, 0, 1, 1, 0);
            fb.unbindFramebufferTexture();
            GlStateManager.disableBlend();
        }));
        s.add(new Scenario("v12.fb_nested", WORLD, c -> {
            prologue12(c, 0.1F, 0.1F, 0.1F);
            var a = c.fb12();
            var b = c.fb12();
            a.bindFramebuffer(true);
            GlStateManager.clearColor(0.8F, 0.2F, 0.2F, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            quad12(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.5, 0, 1, 1, 1, 1);
            b.bindFramebuffer(true);
            GlStateManager.clearColor(0.2F, 0.2F, 0.8F, 1);
            GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
            quad12(c.w * 0.5, c.h * 0.5, c.w * 0.9, c.h * 0.9, 0, 1, 1, 0, 1);
            b.unbindFramebuffer();
            GlStateManager.viewport(0, 0, c.w, c.h);
            quad12(c.w * 0.4, c.h * 0.05, c.w * 0.6, c.h * 0.2, 0, 0.2F, 0.9F, 0.2F, 1);
            GlStateManager.enableTexture2D();
            a.bindFramebufferTexture();
            quadUv12(c.w * 0.05, c.h * 0.3, c.w * 0.45, c.h * 0.95, 0, 0, 1, 1, 0);
            b.bindFramebufferTexture();
            quadUv12(c.w * 0.55, c.h * 0.3, c.w * 0.95, c.h * 0.95, 0, 0, 1, 1, 0);
            b.unbindFramebufferTexture();
        }));

        // ---- 1.20.1: the adapters translated mod code calls (CompatBufferBuilder for BufferBuilder, VertexCompat for VertexConsumer calls,
        // SharedBufferCompat for MultiBufferSource.getBuffer), each against the same picture drawn with the 1.21.1 API
        s.add(v20("v20.tesselator_chain", c -> {
            prologue20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad21(b, c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.7, 0xFFE69919);
            quad21(b, c.w * 0.5, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0x9933E666);
            draw21(b);
        }, c -> {
            prologue20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad20(t, c.w * 0.1, c.h * 0.1, c.w * 0.6, c.h * 0.7, 0.9F, 0.6F, 0.1F, 1);
            quad20(t, c.w * 0.5, c.h * 0.4, c.w * 0.9, c.h * 0.9, 0.2F, 0.9F, 0.4F, 0.6F);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.default_color", c -> {
            prologue20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad21(b, c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0xFFE6781E);
            quad21(b, c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9, 0xFFE6781E);
            quad21(b, c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0xFF33E64D);
            draw21(b);
        }, c -> {
            prologue20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            t.defaultColor(230, 120, 30, 255);
            for (double[] p : corners(c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9)) VertexCompat.endVertex(t.vertex(p[0], p[1], 0)); // chained
            for (double[] p : corners(c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9)) {
                t.vertex(p[0], p[1], 0);
                t.endVertex(); // on the builder
            }
            quad20(t, c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0.2F, 0.9F, 0.3F, 1); // an explicit colour wins
            t.unsetDefaultColor();
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.pose_vertex", c -> {
            prologue20(c);
            org.joml.Matrix4f m = pose20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            float r = c.h * 0.25F;
            b.addVertex(m, -r, r, 0).setColor(0xFFE64D1A);
            b.addVertex(m, r, r, 0).setColor(0xFFE6E61A);
            b.addVertex(m, r, -r, 0).setColor(0xFF1AE680);
            b.addVertex(m, -r, -r, 0).setColor(0xFF1A80E6);
            b.addVertex(m, r * 1.2F, r * 0.5F, 0).setColor(0xFFFFFFFF);
            b.addVertex(m, r * 2, r * 0.5F, 0).setColor(0xFFFFFFFF);
            b.addVertex(m, r * 2, -r * 0.5F, 0).setColor(0xFFFFFFFF);
            b.addVertex(m, r * 1.2F, -r * 0.5F, 0).setColor(0xFFFFFFFF);
            draw21(b);
        }, c -> {
            prologue20(c);
            org.joml.Matrix4f m = pose20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            float r = c.h * 0.25F;
            VertexCompat.endVertex(VertexCompat.color(t.vertex(m, -r, r, 0), 0xFFE64D1A));
            VertexCompat.endVertex(VertexCompat.color(t.vertex(m, r, r, 0), 0xFFE6E61A));
            VertexCompat.endVertex(VertexCompat.color(t.vertex(m, r, -r, 0), 0xFF1AE680));
            VertexCompat.endVertex(VertexCompat.color(t.vertex(m, -r, -r, 0), 0xFF1A80E6));
            com.mojang.blaze3d.vertex.VertexConsumer vc = t; // the same calls through a VertexConsumer typed variable
            VertexCompat.endVertex(VertexCompat.color(VertexCompat.vertex(vc, m, r * 1.2F, r * 0.5F, 0), 255, 255, 255, 255));
            VertexCompat.endVertex(VertexCompat.color(VertexCompat.vertex(vc, m, r * 2, r * 0.5F, 0), 255, 255, 255, 255));
            VertexCompat.endVertex(VertexCompat.color(VertexCompat.vertex(vc, m, r * 2, -r * 0.5F, 0), 255, 255, 255, 255));
            VertexCompat.endVertex(VertexCompat.color(VertexCompat.vertex(vc, m, r * 1.2F, -r * 0.5F, 0), 255, 255, 255, 255));
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.full_vertex", c -> {
            prologue20(c);
            texShader20(c);
            var b = com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                    com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
            uvQuad21(b, c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0.9F, 0.8F, 0.5F, 1);
            uvQuad21(b, c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0.5F, 0.9F, 0.9F, 0.7F);
            draw21(b);
        }, c -> {
            prologue20(c);
            texShader20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX_COLOR);
            double[][] q1 = corners(c.w * 0.05, c.h * 0.1, c.w * 0.45, c.h * 0.9), q2 = corners(c.w * 0.55, c.h * 0.1, c.w * 0.95, c.h * 0.9);
            float[][] uv = {{0, 2}, {2, 2}, {2, 0}, {0, 0}};
            for (int k = 0; k < 4; k++) t.vertex((float) q1[k][0], (float) q1[k][1], 0, 0.9F, 0.8F, 0.5F, 1, uv[k][0], uv[k][1], 0, 0xF000F0, 0, 0, 1);
            com.mojang.blaze3d.vertex.VertexConsumer vc = t;
            for (int k = 0; k < 4; k++) VertexCompat.vertex(vc, (float) q2[k][0], (float) q2[k][1], 0, 0.5F, 0.9F, 0.9F, 0.7F, uv[k][0], uv[k][1], 0, 0xF000F0, 0, 0, 1);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.raw_elements", c -> {
            prologue20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad21(b, c.w * 0.1, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0xFFC83C1E);
            quad21(b, c.w * 0.55, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0x801EC8A0);
            draw21(b);
        }, c -> {
            prologue20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            rawQuad20(t, c.w * 0.1, c.h * 0.1, c.w * 0.45, c.h * 0.9, 200, 60, 30, 255);
            rawQuad20(t, c.w * 0.55, c.h * 0.1, c.w * 0.9, c.h * 0.9, 30, 200, 160, 128);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.bulk_data", c -> {
            prologue20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad21(b, c.w * 0.2, c.h * 0.2, c.w * 0.8, c.h * 0.8, 0xFF5AB4F0);
            draw21(b);
        }, c -> {
            prologue20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            ByteBuffer buf = ByteBuffer.allocate(4 * 16).order(ByteOrder.nativeOrder());
            for (double[] p : corners(c.w * 0.2, c.h * 0.2, c.w * 0.8, c.h * 0.8)) {
                buf.putFloat((float) p[0]).putFloat((float) p[1]).putFloat(0);
                buf.put((byte) 90).put((byte) 180).put((byte) 240).put((byte) 255);
            }
            buf.flip();
            t.putBulkData(buf);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.batch_empty_check", c -> {
            prologue20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad21(b, c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0xFFE63333);
            quad21(b, c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9, 0xFF33E633);
            quad21(b, c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0xFF3333E6);
            draw21(b);
        }, c -> {
            prologue20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            boolean emptyAtStart = t.isCurrentBatchEmpty();
            quad20(t, c.w * 0.05, c.h * 0.1, c.w * 0.3, c.h * 0.9, 0.9F, 0.2F, 0.2F, 1);
            if (!t.isCurrentBatchEmpty()) quad20(t, c.w * 0.35, c.h * 0.1, c.w * 0.6, c.h * 0.9, 0.2F, 0.9F, 0.2F, 1);
            if (emptyAtStart) quad20(t, c.w * 0.65, c.h * 0.1, c.w * 0.95, c.h * 0.9, 0.2F, 0.2F, 0.9F, 1);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.empty_then_draw", c -> {
            prologue20(c);
            var b = begin21(com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad21(b, c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0xFF3366E6);
            draw21(b);
        }, c -> {
            prologue20(c);
            var t = tess20();
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            com.mojang.blaze3d.vertex.MeshData none = t.endOrDiscardIfEmpty();
            if (none != null) com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(none);
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance()); // an empty end through the tesselator
            t.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad20(t, c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0.2F, 0.4F, 0.9F, 1);
            CompatBufferBuilder.end(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        }));
        s.add(v20("v20.private_builder_rendertype", c -> {
            prologue20(c);
            try (var mem = new com.mojang.blaze3d.vertex.ByteBufferBuilder(256)) {
                var b = new com.mojang.blaze3d.vertex.BufferBuilder(mem, com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS,
                        com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
                quad21(b, c.w * 0.1, c.h * 0.1, c.w * 0.45, c.h * 0.9, 0xB3E64D1A);
                quad21(b, c.w * 0.55, c.h * 0.1, c.w * 0.9, c.h * 0.9, 0xB31A80E6);
                com.mojang.blaze3d.vertex.MeshData mesh = b.build();
                if (mesh != null) {
                    if (net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads().sortOnUpload()) mesh.sortQuads(mem, com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
                    net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads().draw(mesh);
                }
            }
        }, c -> {
            prologue20(c);
            var p = new CompatBufferBuilder(256);
            p.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
            quad20(p, c.w * 0.1, c.h * 0.1, c.w * 0.45, c.h * 0.9, 230 / 255F, 77 / 255F, 26 / 255F, 179 / 255F);
            quad20(p, c.w * 0.55, c.h * 0.1, c.w * 0.9, c.h * 0.9, 26 / 255F, 128 / 255F, 230 / 255F, 179 / 255F);
            CompatBufferBuilder.drawWithRenderType(net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads(), p, com.mojang.blaze3d.vertex.VertexSorting.ORTHOGRAPHIC_Z);
            p.memory().close();
        }));
        s.add(v20("v20.shared_buffer", c -> {
            prologue20(c);
            var src = Minecraft.getInstance().renderBuffers().bufferSource();
            var g = src.getBuffer(net.minecraft.client.renderer.rendertype.RenderType.gui()); // 1.20.1 drew everything in the type asked for last
            for (double[] p : corners(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9)) g.addVertex((float) p[0], (float) p[1], 0).setColor(0xFFE68033);
            for (double[] p : corners(c.w * 0.5, c.h * 0.1, c.w * 0.9, c.h * 0.9)) g.addVertex((float) p[0], (float) p[1], 0).setColor(0xFF3380E6);
            src.endBatch();
        }, c -> {
            prologue20(c);
            var src = Minecraft.getInstance().renderBuffers().bufferSource();
            var a = SharedBufferCompat.getBuffer(src, net.minecraft.client.renderer.rendertype.RenderTypes.debugQuads());
            var g = SharedBufferCompat.getBuffer(src, net.minecraft.client.renderer.rendertype.RenderType.gui()); // both fetched up front
            for (double[] p : corners(c.w * 0.1, c.h * 0.1, c.w * 0.5, c.h * 0.9)) VertexCompat.endVertex(VertexCompat.color(VertexCompat.vertex(a, p[0], p[1], 0), 0xFFE68033));
            for (double[] p : corners(c.w * 0.5, c.h * 0.1, c.w * 0.9, c.h * 0.9)) VertexCompat.endVertex(VertexCompat.color(VertexCompat.vertex(g, p[0], p[1], 0), 0xFF3380E6));
            src.endBatch();
        }));
        s.add(v20("v20.source_default_color", c -> {
            prologue20(c);
            var src = Minecraft.getInstance().renderBuffers().bufferSource();
            var g = src.getBuffer(net.minecraft.client.renderer.rendertype.RenderType.gui());
            for (double[] p : corners(c.w * 0.1, c.h * 0.1, c.w * 0.45, c.h * 0.9)) g.addVertex((float) p[0], (float) p[1], 0).setColor(40, 200, 220, 255);
            for (double[] p : corners(c.w * 0.55, c.h * 0.1, c.w * 0.9, c.h * 0.9)) g.addVertex((float) p[0], (float) p[1], 0).setColor(220, 160, 40, 255);
            src.endBatch();
        }, c -> {
            prologue20(c);
            var src = Minecraft.getInstance().renderBuffers().bufferSource();
            var raw = src.getBuffer(net.minecraft.client.renderer.rendertype.RenderType.gui()); // the 1.21.1 builder itself
            VertexCompat.defaultColor(raw, 40, 200, 220, 255);
            for (double[] p : corners(c.w * 0.1, c.h * 0.1, c.w * 0.45, c.h * 0.9)) VertexCompat.endVertex(VertexCompat.vertex(raw, p[0], p[1], 0));
            VertexCompat.unsetDefaultColor(raw);
            var shared = SharedBufferCompat.getBuffer(src, net.minecraft.client.renderer.rendertype.RenderType.gui()); // what translated mod code gets
            VertexCompat.defaultColor(shared, 220, 160, 40, 255);
            for (double[] p : corners(c.w * 0.55, c.h * 0.1, c.w * 0.9, c.h * 0.9)) VertexCompat.endVertex(VertexCompat.vertex(shared, p[0], p[1], 0));
            VertexCompat.unsetDefaultColor(shared);
            src.endBatch();
        }));
        s.addAll(OracleMatrix.all());
        return s;
    }

    /**
     * Regression 1 (1.7.10 path): a scene drawn into a framebuffer, then sampled in screen space through eye-linear texture coordinates
     * (s, t and the projective q) and the texture matrix, as the End portal and sky-rift effects do: the quad must show the framebuffer
     * exactly where it lies on screen, not squeezed into the quad.
     */
    private static void texgenScreen7(Ctx c, boolean glBind) {
        prologue7(c, 0.05F, 0.05F, 0.05F);
        var fb = c.fb7();
        fb.bindFramebuffer(true);
        GL11.glClearColor(0.1F, 0.1F, 0.5F, 1);
        GL11.glClear(COLOR_BIT | DEPTH_BIT);
        for (int k = 0; k < 6; k++) quad7(c.w * k / 6.0, c.h * (k % 2) * 0.5, c.w * (k + 0.7) / 6.0, c.h * ((k % 2) * 0.5 + 0.4), 0, k / 5.0F, 1 - k / 5.0F, 0.3F, 1);
        legacyconnector.v1_7_10.net.minecraft.client.shader.Framebuffer.mcc$main().bindFramebuffer(true);
        GL11.glEnable(TEXTURE_2D);
        if (glBind) GL11.glBindTexture(TEXTURE_2D, fb.framebufferTexture);
        else fb.bindFramebufferTexture();
        GL11.glTexGeni(S, GEN_MODE, EYE_LINEAR);
        GL11.glTexGeni(T, GEN_MODE, EYE_LINEAR);
        GL11.glTexGeni(Q, GEN_MODE, EYE_LINEAR);
        GL11.glTexGen(S, EYE_PLANE, floats(1, 0, 0, 0));
        GL11.glTexGen(T, EYE_PLANE, floats(0, 1, 0, 0));
        GL11.glTexGen(Q, EYE_PLANE, floats(0, 0, 0, 1));
        GL11.glEnable(GEN_S);
        GL11.glEnable(GEN_T);
        GL11.glEnable(GEN_Q);
        GL11.glMatrixMode(TEXTURE);
        GL11.glLoadIdentity();
        GL11.glTranslatef(0, 1, 0);
        GL11.glScalef(1.0F / c.w, -1.0F / c.h, 1);
        GL11.glMatrixMode(MODELVIEW);
        quadUv7(c.w * 0.2, c.h * 0.15, c.w * 0.8, c.h * 0.85, 0, 0, 0, 1, 1);
        GL11.glMatrixMode(TEXTURE);
        GL11.glLoadIdentity();
        GL11.glMatrixMode(MODELVIEW);
        GL11.glDisable(GEN_S);
        GL11.glDisable(GEN_T);
        GL11.glDisable(GEN_Q);
        fb.unbindFramebufferTexture();
    }

    /** Regression 1 through 1.12.2's GlStateManager (whose texGen calls were dropped). */
    private static void texgenScreen12(Ctx c, boolean glBind) {
        prologue12(c, 0.05F, 0.05F, 0.05F);
        var fb = c.fb12();
        fb.bindFramebuffer(true);
        GlStateManager.clearColor(0.1F, 0.1F, 0.5F, 1);
        GlStateManager.clear(COLOR_BIT | DEPTH_BIT);
        for (int k = 0; k < 6; k++) quad12(c.w * k / 6.0, c.h * (k % 2) * 0.5, c.w * (k + 0.7) / 6.0, c.h * ((k % 2) * 0.5 + 0.4), 0, k / 5.0F, 1 - k / 5.0F, 0.3F, 1);
        legacyconnector.v1_12_2.net.minecraft.client.shader.Framebuffer.mcc$main().bindFramebuffer(true);
        GlStateManager.enableTexture2D();
        if (glBind) GlStateManager.bindTexture(fb.framebufferTexture);
        else fb.bindFramebufferTexture();
        GlStateManager.texGen(GlStateManager.TexGen.S, EYE_LINEAR);
        GlStateManager.texGen(GlStateManager.TexGen.T, EYE_LINEAR);
        GlStateManager.texGen(GlStateManager.TexGen.Q, EYE_LINEAR);
        GlStateManager.texGen(GlStateManager.TexGen.S, EYE_PLANE, floats(1, 0, 0, 0));
        GlStateManager.texGen(GlStateManager.TexGen.T, EYE_PLANE, floats(0, 1, 0, 0));
        GlStateManager.texGen(GlStateManager.TexGen.Q, EYE_PLANE, floats(0, 0, 0, 1));
        GlStateManager.enableTexGenCoord(GlStateManager.TexGen.S);
        GlStateManager.enableTexGenCoord(GlStateManager.TexGen.T);
        GlStateManager.enableTexGenCoord(GlStateManager.TexGen.Q);
        GlStateManager.matrixMode(TEXTURE);
        GlStateManager.loadIdentity();
        GlStateManager.translate(0, 1, 0);
        GlStateManager.scale(1.0F / c.w, -1.0F / c.h, 1);
        GlStateManager.matrixMode(MODELVIEW);
        quadUv12(c.w * 0.2, c.h * 0.15, c.w * 0.8, c.h * 0.85, 0, 0, 0, 1, 1);
        GlStateManager.matrixMode(TEXTURE);
        GlStateManager.loadIdentity();
        GlStateManager.matrixMode(MODELVIEW);
        GlStateManager.disableTexGenCoord(GlStateManager.TexGen.S);
        GlStateManager.disableTexGenCoord(GlStateManager.TexGen.T);
        GlStateManager.disableTexGenCoord(GlStateManager.TexGen.Q);
        fb.unbindFramebufferTexture();
    }

    private static FloatBuffer matrix(org.joml.Matrix4f m) {
        float[] v = new float[16];
        m.get(v);
        return floats(v);
    }

    /**
     * A texture projected back onto the screen through the eye (The Betweenlands' sky rift: its offscreen sky drawn onto a sphere around
     * the camera): perspective projection, S, T and R generated from eye planes, a texture matrix of bias * projection * modelview, so q is
     * the clip w and every pixel shows the texture at its screen position. The cube around the eye has faces with corners behind it: the
     * coordinates must be divided per fragment, divided per vertex those faces sampled nonsense.
     */
    private static final String PROGRAM_VERTEX = """
            #version 120
            varying vec2 v_uv;
            void main() {
                gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
                v_uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).st;
            }
            """;
    private static final String PROGRAM_FRAGMENT = """
            #version 120
            uniform sampler2D u_a;
            uniform sampler2D u_b;
            uniform sampler2D u_c;
            uniform vec4 u_tint;
            varying vec2 v_uv;
            void main() {
                vec4 x = texture2D(u_a, v_uv);
                vec4 y = texture2D(u_b, v_uv * 2.0);
                vec4 z = texture2D(u_c, v_uv);
                gl_FragColor = vec4((x.rgb * 0.5 + y.rgb * 0.25 + vec3(z.a * 0.25)) * u_tint.rgb, 1.0);
            }
            """;

    /**
     * {@code v7/v12.program_units}: a background quad drawn plainly, then a program pass over part of it that reads unit 0 (the checker), unit 1
     * (the checker again, by id, at twice the frequency) and unit 2 (the ramp, by location). The reference models the program's fragment stage
     * ({@link RefGl.ProgramModel}).
     */
    private static void programUnits(Ctx c, boolean v12) {
        int program = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glCreateProgram();
        int vs = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glCreateShader(0x8B31);
        int fs = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glCreateShader(0x8B30);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glShaderSource(vs, source(PROGRAM_VERTEX));
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glShaderSource(fs, source(PROGRAM_FRAGMENT));
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glCompileShader(vs);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glCompileShader(fs);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glAttachShader(program, vs);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glAttachShader(program, fs);
        legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glLinkProgram(program);
        float[] tint = {1.0F, 0.8F, 0.6F, 1.0F};
        RefGl.PROGRAM_MODELS.put(program, (g, s, t, r, gg, b, a) -> {
            double[] x = g.sampleUnit(0, s, t), y = g.sampleUnit(1, s * 2, t * 2), z = g.sampleUnit(2, s, t);
            return new double[] {(x[0] * 0.5 + y[0] * 0.25 + z[3] * 0.25) * tint[0], (x[1] * 0.5 + y[1] * 0.25 + z[3] * 0.25) * tint[1],
                    (x[2] * 0.5 + y[2] * 0.25 + z[3] * 0.25) * tint[2], 1.0};
        });
        int ua = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glGetUniformLocation(program, "u_a");
        int ub = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glGetUniformLocation(program, "u_b");
        int uc = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glGetUniformLocation(program, "u_c");
        int ut = legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glGetUniformLocation(program, "u_tint");
        try {
            if (v12) {
                prologue12(c, 0.15F, 0.15F, 0.15F);
                GlStateManager.color(0.2F, 0.4F, 0.9F, 1);
                quadPos12(c.w * 0.05, c.h * 0.05, c.w * 0.95, c.h * 0.95, 0);
                GlStateManager.color(1, 1, 1, 1);
                GlStateManager.enableTexture2D();
                GlStateManager.bindTexture(c.tex.checker);
                GlStateManager.setActiveTexture(0x84C1);
                GlStateManager.bindTexture(c.tex.checker);
                GlStateManager.setActiveTexture(0x84C2);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureManager.mcc$instance()
                        .bindTexture(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("legacyconnector", "textures/render_oracle/ramp.png"));
                GlStateManager.setActiveTexture(0x84C0);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glUseProgram(program);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glUniform1i(ua, 0);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glUniform1i(ub, 1);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glUniform1i(uc, 2);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glUniform4(ut, floats(tint));
                quadUv12(c.w * 0.2, c.h * 0.2, c.w * 0.8, c.h * 0.8, 0, 0, 0, 1, 1);
                legacyconnector.v1_12_2.net.minecraft.client.renderer.OpenGlHelper.glUseProgram(0);
                GlStateManager.setActiveTexture(0x84C1);
                GlStateManager.bindTexture(0);
                GlStateManager.setActiveTexture(0x84C2);
                GlStateManager.bindTexture(0);
                GlStateManager.setActiveTexture(0x84C0);
            } else {
                prologue7(c, 0.15F, 0.15F, 0.15F);
                GL11.glColor4f(0.2F, 0.4F, 0.9F, 1);
                quad7(c.w * 0.05, c.h * 0.05, c.w * 0.95, c.h * 0.95, 0);
                GL11.glColor4f(1, 1, 1, 1);
                GL11.glEnable(TEXTURE_2D);
                GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL13.glActiveTexture(0x84C1);
                GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL13.glActiveTexture(0x84C2);
                legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager.INSTANCE
                        .bindTexture(new legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation("legacyconnector", "textures/render_oracle/ramp.png"));
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL13.glActiveTexture(0x84C0);
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glUseProgram(program);
                org.kylebeep.legacyconnector.compat.jdk.GlCompat.glUniform1i(ua, 0);
                org.kylebeep.legacyconnector.compat.jdk.GlCompat.glUniform1i(ub, 1);
                org.kylebeep.legacyconnector.compat.jdk.GlCompat.glUniform1i(uc, 2);
                org.kylebeep.legacyconnector.compat.jdk.GlCompat.glUniform4f(ut, tint[0], tint[1], tint[2], tint[3]);
                quadUv7(c.w * 0.2, c.h * 0.2, c.w * 0.8, c.h * 0.8, 0, 0, 0, 1, 1);
                legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glUseProgram(0);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL13.glActiveTexture(0x84C1);
                GL11.glBindTexture(TEXTURE_2D, 0);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL13.glActiveTexture(0x84C2);
                GL11.glBindTexture(TEXTURE_2D, 0);
                legacyconnector.v1_7_10.org.lwjgl.opengl.GL13.glActiveTexture(0x84C0);
            }
        } finally {
            legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glDeleteShader(vs);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glDeleteShader(fs);
            legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glDeleteProgram(program);
        }
    }

    private static ByteBuffer source(String glsl) {
        byte[] b = glsl.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        ByteBuffer buf = ByteBuffer.allocateDirect(b.length).order(ByteOrder.nativeOrder());
        buf.put(b).flip();
        return buf;
    }

    private static void projectedCube(Ctx c, boolean v12) {
        if (v12) prologue12(c, 0.05F, 0.05F, 0.05F);
        else prologue7(c, 0.05F, 0.05F, 0.05F);
        org.joml.Matrix4f projection = new org.joml.Matrix4f().perspective((float) Math.toRadians(70), c.w / (float) c.h, 0.05F, 100.0F);
        org.joml.Matrix4f modelView = new org.joml.Matrix4f().rotateX((float) Math.toRadians(25)).rotateY((float) Math.toRadians(40));
        if (v12) {
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
            GlStateManager.matrixMode(PROJECTION);
            GlStateManager.loadIdentity();
            GlStateManager.multMatrix(matrix(projection));
            GlStateManager.matrixMode(MODELVIEW);
            GlStateManager.loadIdentity();
            GlStateManager.multMatrix(matrix(modelView));
            GlStateManager.texGen(GlStateManager.TexGen.S, EYE_LINEAR);
            GlStateManager.texGen(GlStateManager.TexGen.T, EYE_LINEAR);
            GlStateManager.texGen(GlStateManager.TexGen.R, EYE_LINEAR);
            GlStateManager.texGen(GlStateManager.TexGen.S, EYE_PLANE, floats(1, 0, 0, 0));
            GlStateManager.texGen(GlStateManager.TexGen.T, EYE_PLANE, floats(0, 1, 0, 0));
            GlStateManager.texGen(GlStateManager.TexGen.R, EYE_PLANE, floats(0, 0, 1, 0));
            GlStateManager.enableTexGenCoord(GlStateManager.TexGen.S);
            GlStateManager.enableTexGenCoord(GlStateManager.TexGen.T);
            GlStateManager.enableTexGenCoord(GlStateManager.TexGen.R);
            GlStateManager.matrixMode(TEXTURE);
            GlStateManager.loadIdentity();
            GlStateManager.translate(0.5F, 0.5F, 0.0F);
            GlStateManager.scale(0.5F, 0.5F, 1.0F);
            GlStateManager.multMatrix(matrix(projection));
            GlStateManager.multMatrix(matrix(modelView));
            GlStateManager.matrixMode(MODELVIEW);
        } else {
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
            GL11.glMatrixMode(PROJECTION);
            GL11.glLoadIdentity();
            GL11.glMultMatrix(matrix(projection));
            GL11.glMatrixMode(MODELVIEW);
            GL11.glLoadIdentity();
            GL11.glRotatef(25, 1, 0, 0);
            GL11.glRotatef(40, 0, 1, 0);
            for (int k = 0; k < 3; k++) {
                GL11.glTexGeni(S + k, GEN_MODE, EYE_LINEAR);
                GL11.glTexGen(S + k, EYE_PLANE, floats(k == 0 ? 1 : 0, k == 1 ? 1 : 0, k == 2 ? 1 : 0, 0));
            }
            GL11.glEnable(GEN_S);
            GL11.glEnable(GEN_T);
            GL11.glEnable(GEN_R);
            GL11.glMatrixMode(TEXTURE);
            GL11.glLoadIdentity();
            GL11.glTranslatef(0.5F, 0.5F, 0.0F);
            GL11.glScalef(0.5F, 0.5F, 1.0F);
            GL11.glMultMatrix(matrix(projection));
            GL11.glMultMatrix(matrix(modelView));
            GL11.glMatrixMode(MODELVIEW);
        }
        double e = 10;
        double[][] faces = {
                {-e, -e, -e, e, -e, -e, e, e, -e, -e, e, -e}, {-e, -e, e, -e, e, e, e, e, e, e, -e, e},
                {-e, -e, -e, -e, e, -e, -e, e, e, -e, -e, e}, {e, -e, -e, e, -e, e, e, e, e, e, e, -e},
                {-e, -e, -e, -e, -e, e, e, -e, e, e, -e, -e}, {-e, e, -e, e, e, -e, e, e, e, -e, e, e}};
        for (double[] f : faces) {
            if (v12) {
                var t = t12();
                BufferBuilder bb = t.getBuffer();
                bb.begin(QUADS, DefaultVertexFormats.POSITION);
                for (int k = 0; k < 12; k += 3) bb.pos(f[k], f[k + 1], f[k + 2]).endVertex();
                t.draw();
            } else {
                var t = t7();
                t.startDrawingQuads();
                for (int k = 0; k < 12; k += 3) t.addVertex(f[k], f[k + 1], f[k + 2]);
                t.draw();
            }
        }
        if (v12) {
            GlStateManager.matrixMode(TEXTURE);
            GlStateManager.loadIdentity();
            GlStateManager.matrixMode(MODELVIEW);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.S);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.T);
            GlStateManager.disableTexGenCoord(GlStateManager.TexGen.R);
            ortho12(c);
        } else {
            GL11.glMatrixMode(TEXTURE);
            GL11.glLoadIdentity();
            GL11.glMatrixMode(MODELVIEW);
            GL11.glDisable(GEN_S);
            GL11.glDisable(GEN_T);
            GL11.glDisable(GEN_R);
            ortho7(c);
        }
    }

    /**
     * Regression 2: a framebuffer cleared opaque, then a quad blended with (ZERO, ONE) for colour and (ZERO, ONE_MINUS_SRC_ALPHA) for alpha
     * carves a transparent hole without touching the colour; composited over the screen the hole shows the background.
     */
    private static void alphaCarve7(Ctx c, boolean helper, boolean glBind) {
        prologue7(c, 0.1F, 0.2F, 0.8F);
        var fb = c.fb7();
        fb.setFramebufferColor(0.8F, 0.2F, 0.2F, 1);
        fb.framebufferClear();
        fb.bindFramebuffer(true);
        GL11.glEnable(BLEND);
        if (helper) legacyconnector.v1_7_10.net.minecraft.client.renderer.OpenGlHelper.glBlendFunc(ZERO, ONE, ZERO, ONE_MINUS_SRC_ALPHA);
        else GL14.glBlendFuncSeparate(ZERO, ONE, ZERO, ONE_MINUS_SRC_ALPHA);
        quad7(c.w * 0.3, c.h * 0.3, c.w * 0.7, c.h * 0.7, 0, 1, 1, 1, 1);
        fb.unbindFramebuffer();
        GL11.glViewport(0, 0, c.w, c.h);
        GL11.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
        GL11.glEnable(TEXTURE_2D);
        if (glBind) GL11.glBindTexture(TEXTURE_2D, fb.framebufferTexture);
        else fb.bindFramebufferTexture();
        quadUv7(0, 0, c.w, c.h, 0, 0, 1, 1, 0);
        fb.unbindFramebufferTexture();
        GL11.glDisable(BLEND);
    }


    // ---------------------------------------------------------------- shared 1.7.10 / 1.12.2 bodies

    /** Columns drawn under each depth function over a quad at z = 0: a near band (z = 5), an equal band (z = 0) and a far band (z = -5). */
    private static void depthFuncs(Ctx c, boolean v12) {
        if (v12) prologue12(c, 0.1F, 0.1F, 0.1F);
        else prologue7(c, 0.1F, 0.1F, 0.1F);
        int[] funcs = {NEVER, LESS, EQUAL, LEQUAL, GREATER, NOTEQUAL, GEQUAL, ALWAYS};
        if (v12) {
            GlStateManager.enableDepth();
            GlStateManager.depthFunc(ALWAYS);
            quad12(c.w * 0.02, c.h * 0.05, c.w * 0.98, c.h * 0.95, 0, 0.4F, 0.4F, 0.4F, 1);
        } else {
            GL11.glEnable(DEPTH_TEST);
            GL11.glDepthFunc(ALWAYS);
            quad7(c.w * 0.02, c.h * 0.05, c.w * 0.98, c.h * 0.95, 0, 0.4F, 0.4F, 0.4F, 1);
        }
        for (int k = 0; k < funcs.length; k++) {
            double x0 = c.w * (0.03 + k * 0.12), x1 = x0 + c.w * 0.1;
            if (v12) GlStateManager.depthFunc(funcs[k]);
            else GL11.glDepthFunc(funcs[k]);
            for (int band = 0; band < 3; band++) {
                double y0 = c.h * (0.1 + band * 0.28), y1 = y0 + c.h * 0.24, z = 5 - band * 5;
                float r = band == 0 ? 0.9F : 0.2F, g = band == 1 ? 0.9F : 0.2F, b = band == 2 ? 0.9F : 0.2F;
                if (v12) quad12(x0, y0, x1, y1, z, r, g, b, 1);
                else quad7(x0, y0, x1, y1, z, r, g, b, 1);
            }
        }
        if (v12) {
            GlStateManager.depthFunc(LEQUAL);
            GlStateManager.disableDepth();
        } else {
            GL11.glDepthFunc(LEQUAL);
            GL11.glDisable(DEPTH_TEST);
        }
    }

    /** Rows of the alpha ramp (alpha 8/255 to 248/255 left to right) under each alpha function against 0.5, blending off. */
    /**
     * Faint texels, blending off so that one that passes shows at full strength: colour alpha 5/255 left and 0.3 right, with the test off and at
     * GL_GREATER 0.0039, 0.1 and 0.5 from the top row down.
     */
    private static void alphaFaint(Ctx c, boolean v12) {
        if (v12) {
            prologue12(c, 0.2F, 0.1F, 0.3F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.checker);
        } else {
            prologue7(c, 0.2F, 0.1F, 0.3F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.checker);
        }
        float[] refs = {-1, 0.003921569F, 0.1F, 0.5F};
        for (int k = 0; k < refs.length; k++) {
            double y0 = c.h * (0.04 + k * 0.24), y1 = y0 + c.h * 0.2;
            for (int side = 0; side < 2; side++) {
                float alpha = side == 0 ? 5 / 255F : 0.3F;
                double x0 = c.w * (0.05 + side * 0.47), x1 = x0 + c.w * 0.42;
                if (v12) {
                    if (refs[k] < 0) GlStateManager.disableAlpha();
                    else GlStateManager.enableAlpha();
                    GlStateManager.alphaFunc(GREATER, Math.max(0, refs[k]));
                    GlStateManager.color(1, 1, 1, alpha);
                    quadUv12(x0, y0, x1, y1, 0, 0, 0, 1, 1);
                } else {
                    if (refs[k] < 0) GL11.glDisable(ALPHA_TEST);
                    else GL11.glEnable(ALPHA_TEST);
                    GL11.glAlphaFunc(GREATER, Math.max(0, refs[k]));
                    GL11.glColor4f(1, 1, 1, alpha);
                    quadUv7(x0, y0, x1, y1, 0, 0, 0, 1, 1);
                }
            }
        }
        if (v12) {
            GlStateManager.alphaFunc(GREATER, 0.1F);
            GlStateManager.disableAlpha();
            GlStateManager.color(1, 1, 1, 1);
        } else {
            GL11.glAlphaFunc(GREATER, 0.1F);
            GL11.glDisable(ALPHA_TEST);
            GL11.glColor4f(1, 1, 1, 1);
        }
    }

    private static void alphaFuncs(Ctx c, boolean v12) {
        int[] funcs = {NEVER, LESS, LEQUAL, GREATER, GEQUAL, NOTEQUAL, ALWAYS};
        if (v12) {
            prologue12(c, 0.2F, 0.1F, 0.3F);
            GlStateManager.enableTexture2D();
            GlStateManager.bindTexture(c.tex.ramp);
            GlStateManager.enableAlpha();
        } else {
            prologue7(c, 0.2F, 0.1F, 0.3F);
            GL11.glEnable(TEXTURE_2D);
            GL11.glBindTexture(TEXTURE_2D, c.tex.ramp);
            GL11.glEnable(ALPHA_TEST);
        }
        for (int k = 0; k < funcs.length; k++) {
            double y0 = c.h * (0.03 + k * 0.135), y1 = y0 + c.h * 0.12;
            if (v12) {
                GlStateManager.alphaFunc(funcs[k], 0.5F);
                quadUv12(c.w * 0.05, y0, c.w * 0.95, y1, 0, 0, 0, 1, 1);
            } else {
                GL11.glAlphaFunc(funcs[k], 0.5F);
                quadUv7(c.w * 0.05, y0, c.w * 0.95, y1, 0, 0, 0, 1, 1);
            }
        }
        if (v12) {
            GlStateManager.alphaFunc(GREATER, 0.1F);
            GlStateManager.disableAlpha();
        } else {
            GL11.glAlphaFunc(GREATER, 0.1F);
            GL11.glDisable(ALPHA_TEST);
        }
    }

    // ---------------------------------------------------------------- 1.20.1 helpers

    private static final List<Frame> MODERN = List.of(Frame.MODERN);

    /** A 1.20.1 scenario: {@code adapter} draws the way translated mod code does, {@code reference} the same with the 1.21.1 API. */
    private static Scenario v20(String name, Consumer<Ctx> reference, Consumer<Ctx> adapter) {
        return new Scenario(name, MODERN, adapter, reference);
    }

    /** A cleared target, blending on with the default function, no depth test or culling, the position-colour shader. */
    static void prologue20(Ctx c) {
        com.mojang.blaze3d.systems.RenderSystem.clearColor(0.1F, 0.15F, 0.2F, 1);
        com.mojang.blaze3d.systems.RenderSystem.clear(COLOR_BIT | DEPTH_BIT, Minecraft.ON_OSX);
        com.mojang.blaze3d.systems.RenderSystem.disableDepthTest();
        com.mojang.blaze3d.systems.RenderSystem.disableCull();
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    static void texShader20(Ctx c) {
        com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexColorShader);
        com.mojang.blaze3d.systems.RenderSystem.setShaderTexture(0, c.tex.checker);
    }

    /** A rotated, scaled pose around the screen centre. */
    static org.joml.Matrix4f pose20(Ctx c) {
        return new org.joml.Matrix4f().translation(c.w * 0.4F, c.h * 0.5F, 0).rotateZ((float) Math.toRadians(30)).scale(1.2F, 0.9F, 1);
    }

    /** The corners of a screen quad in the order the 1.7.10 helpers wind them (front facing on the y-down screen). */
    static double[][] corners(double x0, double y0, double x1, double y1) {
        return new double[][] {{x0, y1}, {x1, y1}, {x1, y0}, {x0, y0}};
    }

    static com.mojang.blaze3d.vertex.BufferBuilder begin21(com.mojang.blaze3d.vertex.VertexFormat format) {
        return com.mojang.blaze3d.vertex.Tesselator.getInstance().begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, format);
    }

    static void quad21(com.mojang.blaze3d.vertex.BufferBuilder b, double x0, double y0, double x1, double y1, int argb) {
        for (double[] p : corners(x0, y0, x1, y1)) b.addVertex((float) p[0], (float) p[1], 0).setColor(argb);
    }

    static void uvQuad21(com.mojang.blaze3d.vertex.BufferBuilder b, double x0, double y0, double x1, double y1, float r, float g, float bl, float a) {
        double[][] q = corners(x0, y0, x1, y1);
        float[][] uv = {{0, 2}, {2, 2}, {2, 0}, {0, 0}};
        for (int k = 0; k < 4; k++) b.addVertex((float) q[k][0], (float) q[k][1], 0).setUv(uv[k][0], uv[k][1]).setColor(r, g, bl, a);
    }

    static void draw21(com.mojang.blaze3d.vertex.BufferBuilder b) {
        com.mojang.blaze3d.vertex.MeshData mesh = b.build();
        if (mesh != null) com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(mesh);
    }

    /** {@code Tesselator.getInstance().getBuilder()} of a 1.20.1 mod. */
    static CompatBufferBuilder tess20() {
        return CompatBufferBuilder.of(com.mojang.blaze3d.vertex.Tesselator.getInstance());
    }

    /** A quad as 1.20.1 mods wrote it: {@code builder.vertex(..).color(..).endVertex()}, the calls after {@code vertex} on the consumer it returned. */
    static void quad20(CompatBufferBuilder b, double x0, double y0, double x1, double y1, float r, float g, float bl, float a) {
        for (double[] p : corners(x0, y0, x1, y1)) VertexCompat.endVertex(VertexCompat.color(b.vertex(p[0], p[1], 0), r, g, bl, a));
    }

    /** A quad through the raw element writers 1.20.1's own {@code vertex} and {@code color} used ({@code putFloat}, {@code putByte}, {@code nextElement}). */
    static void rawQuad20(CompatBufferBuilder b, double x0, double y0, double x1, double y1, int r, int g, int bl, int a) {
        for (double[] p : corners(x0, y0, x1, y1)) {
            b.putFloat(0, (float) p[0]);
            b.putFloat(4, (float) p[1]);
            b.putFloat(8, 0);
            b.nextElement();
            b.putByte(0, (byte) r);
            b.putByte(1, (byte) g);
            b.putByte(2, (byte) bl);
            b.putByte(3, (byte) a);
            b.nextElement();
            b.endVertex();
        }
    }

    /** Puts the legacy state back to what the game's own rendering expects (run untraced, after the read back). */
    static void epilogue(Ctx c) {
        GL11.glMatrixMode(TEXTURE);
        GL11.glLoadIdentity();
        GL11.glMatrixMode(PROJECTION);
        GL11.glLoadIdentity();
        GL11.glMatrixMode(MODELVIEW);
        GL11.glLoadIdentity();
        for (int cap : new int[] {GEN_S, GEN_T, GEN_R, GEN_Q, FOG, BLEND, CULL_FACE, SCISSOR_TEST, DEPTH_TEST}) GL11.glDisable(cap);
        GL14.glBlendEquation(FUNC_ADD);
        GL14.glBlendColor(0, 0, 0, 0);
        GL11.glBlendFunc(SRC_ALPHA, ONE_MINUS_SRC_ALPHA);
        GL11.glColorMask(true, true, true, true);
        GL11.glDepthMask(true);
        GL11.glDepthFunc(LEQUAL);
        GL11.glEnable(TEXTURE_2D);
        GL11.glEnable(ALPHA_TEST);
        GL11.glAlphaFunc(GREATER, 0.1F);
        GL11.glShadeModel(SMOOTH);
        GL11.glColor4f(1, 1, 1, 1);
        GL11.glCullFace(BACK);
        GL11.glFrontFace(CCW);
        GL11.glViewport(0, 0, c.w, c.h);
    }
}
