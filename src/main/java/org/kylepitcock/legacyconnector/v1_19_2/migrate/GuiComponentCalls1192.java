package org.kylepitcock.legacyconnector.v1_19_2.migrate;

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
}
