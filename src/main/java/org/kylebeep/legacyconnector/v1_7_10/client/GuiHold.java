package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * Untextured rectangles a legacy screen draws one after the other (a map painted cell by cell is thousands of Tessellator draws a frame) stay in one
 * batch until anything else draws or changes what the batch would be drawn with. GL 1.x drew each at once and cheaply; a modern render type sets up
 * its state, uploads a buffer and applies a shader for each, so such a screen got slower with every cell.
 *
 * <p>The picture is that of drawing at once: the rectangles keep their order in one render type at one depth, and whatever comes between goes through
 * {@link #settle} first: other legacy draws and state changes ({@code RenderContext}), the game's own screen drawing and shader, matrix, target and
 * raw state changes ({@code GuiHold*Mixin}, {@code GL11Guard}).
 */
public final class GuiHold {
    /** {@code perf.screenRectangles}; not final, so that a client scenario can compare the pictures. */
    public static boolean on = org.kylebeep.legacyconnector.core.perf.Perf.SCREEN_RECTANGLES;
    /** The screen whose last draw is held, null for none; render thread only. */
    private static GuiGraphicsExtractor gui;
    private static RenderType type;
    private static float z;
    /** The render types legacy model boxes wait in, in a screen's buffer. */
    private static final java.util.Set<RenderType> BOXES = new java.util.HashSet<>();

    private GuiHold() {}

    /**
     * Model boxes were begun in this type for a screen. They carry glColor in their vertices as other legacy geometry does, but wait in the buffer:
     * a colour set for a later part was multiplied into all of them (ReactorCraft's solar tower, all black in its handbook for the black of its pipes).
     */
    static void boxes(RenderType drawn) {
        if (RenderSystem.isOnRenderThread()) BOXES.add(drawn);
    }

    /** Whether a draw is held on this thread. */
    static boolean holding() {
        return gui != null && RenderSystem.isOnRenderThread();
    }

    /** Before a legacy draw at depth {@code nextZ} (NaN: not one depth): what is held may only stay for the same screen and depth. */
    static boolean goesOn(GuiGraphicsExtractor next, float nextZ) {
        if (!holding()) return false;
        if (next == gui && nextZ == z) return true;
        settle();
        return false;
    }

    /** Holds the draw just batched, or draws it and what was held when it cannot stay: false, and the caller draws it. */
    static boolean hold(GuiGraphicsExtractor now, RenderType drawn, float at) {
        boolean same = gui == null || type == drawn;
        // quads of one depth keep their order in the batch's sorting by depth
        if (!on || !same || drawn == null || Float.isNaN(at) || drawn.sortOnUpload() && RenderSystem.getVertexSorting() != VertexSorting.ORTHOGRAPHIC_Z) {
            gui = null;
            type = null;
            return false;
        }
        gui = now;
        type = drawn;
        z = at;
        // what drawing at once left behind (GuiGraphicsExtractor.flush and the end of the render type)
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        return true;
    }

    /** Draws what is held now; cheap when nothing is. The GL state and shader the caller set up before stay as they are. */
    public static void settle() {
        GuiGraphicsExtractor held = gui;
        if (held == null || !RenderSystem.isOnRenderThread()) return;
        gui = null;
        type = null;
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND), depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST), cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean write = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        int func = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        int src = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB), dst = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        int srcA = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA), dstA = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        ShaderInstance shader = RenderSystem.getShader();
        try {
            white(held::flush);
        } finally {
            RenderSystem.setShader(() -> shader);
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            if (blend) RenderSystem.enableBlend();
            else RenderSystem.disableBlend();
            if (cull) RenderSystem.enableCull();
            else RenderSystem.disableCull();
            if (depth) RenderSystem.enableDepthTest();
            else RenderSystem.disableDepthTest();
            RenderSystem.depthFunc(func);
            RenderSystem.depthMask(write);
        }
    }

    /**
     * Whether the buffer source is about to draw the held batch by itself (another type begins): it is held no longer, and drawn in {@link #white}.
     * So are model boxes, whoever draws them.
     */
    public static boolean ends(RenderType drawing) {
        if (!RenderSystem.isOnRenderThread()) return false;
        boolean boxes = BOXES.remove(drawing);
        if (gui == null || drawing != type) return boxes;
        gui = null;
        type = null;
        return true;
    }

    /**
     * Legacy vertices carry glColor (or their own colour, which in 1.7.10 replaced it): the shader colour the screen applies would multiply it in a
     * second time (Thaumcraft's aspects came out dark).
     */
    public static void white(Runnable draw) {
        float[] shader = RenderSystem.getShaderColor();
        float r = shader[0], g = shader[1], b = shader[2], a = shader[3];
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            draw.run();
        } finally {
            RenderSystem.setShaderColor(r, g, b, a);
        }
    }

    /** The depth all corners have after the pose's z row, or NaN when they differ. */
    static float depth(java.util.List<double[]> corners, float zx, float zy, float zz, float zw) {
        float at = Float.NaN;
        for (int i = 0; i < corners.size(); i++) {
            double[] v = corners.get(i);
            float d = zx * (float) v[0] + zy * (float) v[1] + zz * (float) v[2] + zw;
            if (i > 0 && d != at) return Float.NaN;
            at = d;
        }
        return at;
    }
}
