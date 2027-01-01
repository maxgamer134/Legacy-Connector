package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * {@code Minecraft.displayWidth/displayHeight} as mods write them. The old {@code EntityRenderer.renderWorld} set its viewport from these fields, so a
 * mod that wanted a small picture of the world (a mirror) wrote the picture's size, drew the world into the lower left corner of the game's own
 * framebuffer, copied it out and wrote the window's size back. A written size holds until the window's own size is written or the window changes.
 */
public final class LegacyDisplaySize {
    private static final LegacyDisplaySize CURRENT = new LegacyDisplaySize();

    private int width, height;
    private int windowWidth, windowHeight;

    LegacyDisplaySize() {}

    private static LegacyDisplaySize current() {
        var window = Minecraft.getInstance().getWindow();
        CURRENT.window(window.getWidth(), window.getHeight());
        return CURRENT;
    }

    public static int width() {
        return current().get(true);
    }

    public static int height() {
        return current().get(false);
    }

    public static void setWidth(int width) {
        current().set(true, width);
    }

    public static void setHeight(int height) {
        current().set(false, height);
    }

    /** Whether a mod's own size is in place. */
    public static boolean written() {
        return current().own();
    }

    void window(int w, int h) {
        if (w == windowWidth && h == windowHeight) return;
        windowWidth = w;
        windowHeight = h;
        width = height = 0;
    }

    int get(boolean horizontal) {
        return horizontal ? width > 0 ? width : windowWidth : height > 0 ? height : windowHeight;
    }

    void set(boolean horizontal, int size) {
        int own = size <= 0 || size == (horizontal ? windowWidth : windowHeight) ? 0 : size;
        if (horizontal) width = own;
        else height = own;
    }

    boolean own() {
        return width > 0 || height > 0;
    }

    // ------------------------------------------------------------------ the world drawn at that size

    private static TextureTarget scratch;

    /** {@link SecondWorldView#renderWorld} into the lower left corner of {@code target}, as large as the written size, or into all of it without one. */
    public static boolean renderWorld(Entity camera, float partialTick, RenderTarget target, SecondWorldView.ModView modView) {
        return renderWorld(camera, partialTick, target, modView, SecondWorldView.settingFov());
    }

    /** The same with the view's own field of view in degrees. */
    public static boolean renderWorld(Entity camera, float partialTick, RenderTarget target, SecondWorldView.ModView modView, double fov) {
        if (target == null || !written()) return SecondWorldView.renderWorld(camera, partialTick, target, modView, fov);
        int w = width(), h = height();
        if (scratch == null) scratch = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        else if (scratch.width != w || scratch.height != h) scratch.resize(w, h, Minecraft.ON_OSX);
        try {
            if (!SecondWorldView.renderWorld(camera, partialTick, scratch, modView, fov)) return false;
            int cw = Math.min(w, target.width), ch = Math.min(h, target.height);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, scratch.frameBufferId);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, target.frameBufferId);
            GL30.glBlitFramebuffer(0, 0, cw, ch, 0, 0, cw, ch, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
            return true;
        } finally {
            target.bindWrite(true);
        }
    }
}
