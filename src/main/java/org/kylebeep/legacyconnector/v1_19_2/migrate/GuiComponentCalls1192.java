package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.function.BiConsumer;

/**
 * Instance calls of 1.19.2's {@code GuiComponent} on a value the mod typed as one ({@code forward/1.19.2/mc-widened.tsv}: the type is widened to
 * {@code Object} in 1.19.2 code, since a 1.21.1 screen or widget, a GuiComponent in 1.19.2, is no {@link LegacyGuiComponent}). A real
 * {@link LegacyGuiComponent} (a mod's HUD class) gets the call virtually, so its own override runs; anything else draws through {@link Gui1192}.
 */
public final class GuiComponentCalls1192 {
    private GuiComponentCalls1192() {}

    public static void hLine(Object self, PoseStack ps, int minX, int maxX, int y, int color) {
        if (self instanceof LegacyGuiComponent c) c.hLine(ps, minX, maxX, y, color);
        else Gui1192.hLine(self, ps, minX, maxX, y, color);
    }

    public static void vLine(Object self, PoseStack ps, int x, int minY, int maxY, int color) {
        if (self instanceof LegacyGuiComponent c) c.vLine(ps, x, minY, maxY, color);
        else Gui1192.vLine(self, ps, x, minY, maxY, color);
    }

    public static void fillGradient(Object self, PoseStack ps, int x1, int y1, int x2, int y2, int colorFrom, int colorTo) {
        if (self instanceof LegacyGuiComponent c) c.fillGradient(ps, x1, y1, x2, y2, colorFrom, colorTo);
        else Gui1192.fillGradient(self, ps, x1, y1, x2, y2, colorFrom, colorTo);
    }

    public static void blit(Object self, PoseStack ps, int x, int y, int u, int v, int width, int height) {
        if (self instanceof LegacyGuiComponent c) c.blit(ps, x, y, u, v, width, height);
        else Gui1192.blit(self, ps, x, y, u, v, width, height);
    }

    public static void blitOutlineBlack(Object self, int width, int height, BiConsumer<Integer, Integer> boxXY) {
        if (self instanceof LegacyGuiComponent c) c.blitOutlineBlack(width, height, boxXY);
        else Gui1192.blitOutlineBlack(self, width, height, boxXY);
    }

    public static int getBlitOffset(Object self) {
        return self instanceof LegacyGuiComponent c ? c.getBlitOffset() : Gui1192.getBlitOffset(self);
    }

    public static void setBlitOffset(Object self, int offset) {
        if (self instanceof LegacyGuiComponent c) c.setBlitOffset(offset);
        else Gui1192.setBlitOffset(self, offset);
    }

    /** 1.15's form without a matrix stack: the current frame's. */
    public static void blit(Object self, int x, int y, int u, int v, int width, int height) {
        net.minecraft.client.gui.GuiGraphicsExtractor g = Gui1192.current();
        blit(self, g != null ? g.pose() : new PoseStack(), x, y, u, v, width, height);
    }

    // 1.15's other instance calls, drawn with the current frame's matrix as well

    private static PoseStack pose() {
        net.minecraft.client.gui.GuiGraphicsExtractor g = Gui1192.current();
        return g != null ? g.pose() : new PoseStack();
    }

    public static void drawString(Object self, net.minecraft.client.gui.Font font, String text, int x, int y, int color) {
        Gui1192.drawString(pose(), font, text, x, y, color);
    }

    public static void drawCenteredString(Object self, net.minecraft.client.gui.Font font, String text, int x, int y, int color) {
        org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152.drawCenteredString(self, font, text, x, y, color);
    }

    public static void drawRightAlignedString(Object self, net.minecraft.client.gui.Font font, String text, int x, int y, int color) {
        org.kylebeep.legacyconnector.v1_15_2.migrate.Gui1152.drawRightAlignedString(self, font, text, x, y, color);
    }

    public static void hLine(Object self, int minX, int maxX, int y, int color) {
        hLine(self, pose(), minX, maxX, y, color);
    }

    public static void vLine(Object self, int x, int minY, int maxY, int color) {
        vLine(self, pose(), x, minY, maxY, color);
    }

    public static void fillGradient(Object self, int x1, int y1, int x2, int y2, int colorFrom, int colorTo) {
        fillGradient(self, pose(), x1, y1, x2, y2, colorFrom, colorTo);
    }
}
