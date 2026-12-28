package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.opengl.GlStateManager;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/**
 * Tells where a nested level view gets lost ({@link NestedLevelRender#probe}, client scenarios): the picture before and after one view, how much of
 * the target its stencil test lets through, and how much of the view is still there at the end of the frame. Runs for the one view asked for.
 */
final class NestedLevelProbe {
    private final int x, y, w, h, target;
    private final int[] before;
    /** Pixels the caller's stencil test lets through; -1: no test on, -2: not readable. */
    private final int mask;
    private int[] after;
    int sections = -1, layers, replaced;
    boolean clipped;
    String error;

    NestedLevelProbe() {
        x = GlStateManager.Viewport.x();
        y = GlStateManager.Viewport.y();
        w = GlStateManager.Viewport.width();
        h = GlStateManager.Viewport.height();
        target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        before = pixels(target);
        mask = GL11.glIsEnabled(GL11.GL_STENCIL_TEST) ? masked() : -1;
    }

    void drawn() {
        after = pixels(target);
    }

    /** Asked after the frame, with the picture on the main target: the first stage that lost the view, then the numbers. */
    String report() {
        String numbers = " (sections " + sections + ", layers " + layers + " of them replaced " + replaced + ", clip plane " + clipped + ", mask " + mask;
        if (error != null) return "failed: " + error + numbers + ")";
        if (after == null) return "unfinished" + numbers + ")";
        int[] now = target == Minecraft.getInstance().getMainRenderTarget().frameBufferId ? pixels(target) : after;
        int changed = 0, kept = 0;
        for (int i = 0; i < after.length; i++) {
            if (same(before[i], after[i])) continue;
            changed++;
            if (same(after[i], now[i])) kept++;
        }
        numbers += ", pixels changed " + changed + ", still there " + kept + ")";
        String stage = sections == 0 ? "no sections" : layers == 0 ? "no terrain layers" : mask == 0 ? "no mask" : changed == 0 ? "discarded"
                : kept * 2 < changed ? "overwritten" : "shown";
        return stage + numbers;
    }

    private static boolean same(int a, int b) {
        return Math.abs((a & 255) - (b & 255)) <= 8 && Math.abs((a >> 8 & 255) - (b >> 8 & 255)) <= 8 && Math.abs((a >> 16 & 255) - (b >> 16 & 255)) <= 8;
    }

    private int[] pixels(int from) {
        int[] out = new int[w * h];
        ByteBuffer b = read(from, GL11.GL_RGBA, 4);
        try {
            b.asIntBuffer().get(out);
        } finally {
            MemoryUtil.memFree(b);
        }
        return out;
    }

    /**
     * What should keep a view inside its opening, for the log: a view that covers the whole screen on one graphics card only (#727) had a stencil test
     * that is off, a target without stencil bits, or a function that lets everything through, and a player's log cannot tell which.
     */
    static String stencil(Minecraft mc) {
        int target = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        var main = mc.getMainRenderTarget();
        int point = target == 0 ? GL11.GL_STENCIL : GL30.GL_STENCIL_ATTACHMENT;
        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, point, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        int bits = type == GL11.GL_NONE ? 0
                : GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, point, GL30.GL_FRAMEBUFFER_ATTACHMENT_STENCIL_SIZE);
        return "stencil test " + (GL11.glIsEnabled(GL11.GL_STENCIL_TEST) ? "on" : "off") + ", " + bits + " stencil bits, function 0x"
                + Integer.toHexString(GL11.glGetInteger(GL11.GL_STENCIL_FUNC)) + " " + GL11.glGetInteger(GL11.GL_STENCIL_REF) + " mask "
                + GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK) + ", target " + (target == main.frameBufferId ? "main" : "" + target)
                + " (main has a stencil: " + main.isStencilEnabled() + "), graphics " + mc.options.graphicsMode().get();
    }

    private int masked() {
        int type = GL30.glGetFramebufferAttachmentParameteri(GL30.GL_DRAW_FRAMEBUFFER, target == 0 ? GL11.GL_STENCIL : GL30.GL_STENCIL_ATTACHMENT,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        if (type == GL11.GL_NONE) return -2;
        int func = GL11.glGetInteger(GL11.GL_STENCIL_FUNC), valueMask = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK);
        int ref = GL11.glGetInteger(GL11.GL_STENCIL_REF) & valueMask, n = 0;
        ByteBuffer b = read(target, GL11.GL_STENCIL_INDEX, 1);
        try {
            for (int i = 0; i < w * h; i++) if (passes(func, ref, b.get(i) & 255 & valueMask)) n++;
        } finally {
            MemoryUtil.memFree(b);
        }
        return n;
    }

    /** GL's stencil test: {@code ref func stencil}, both already masked. */
    static boolean passes(int func, int ref, int stencil) {
        return switch (func) {
            case GL11.GL_NEVER -> false;
            case GL11.GL_LESS -> ref < stencil;
            case GL11.GL_LEQUAL -> ref <= stencil;
            case GL11.GL_GREATER -> ref > stencil;
            case GL11.GL_GEQUAL -> ref >= stencil;
            case GL11.GL_EQUAL -> ref == stencil;
            case GL11.GL_NOTEQUAL -> ref != stencil;
            default -> true;
        };
    }

    private ByteBuffer read(int from, int format, int size) {
        ByteBuffer b = MemoryUtil.memAlloc(Math.max(1, w * h * size));
        int bound = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), pack = GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING);
        int alignment = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT), row = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
        GL11.glReadPixels(x, y, w, h, format, GL11.GL_UNSIGNED_BYTE, b);
        GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, row);
        GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, alignment);
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, pack);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, bound);
        return b;
    }
}
