package org.kylebeep.legacyconnector.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Vector2i;

/**
 * Forge's {@code GuiUtils.drawHoveringText(lines, mouseX, mouseY, screenWidth, screenHeight, maxTextWidth, font)} of 1.12.2 to 1.16.5 for a call that names a
 * screen of its own size: Forge kept the box inside that size, and mods pass a part of the window to choose the place (Enchanting Plus gives the width of its
 * window, which puts its cost box to the left of it). The game's tooltip only knows the real window.
 */
public final class HoveringBox {
    private HoveringBox() {}

    /** Whether the size a mod names is another one than the window's. */
    public static boolean ownSize(GuiGraphicsExtractor gui, int screenWidth, int screenHeight) {
        return screenWidth != gui.guiWidth() || screenHeight != gui.guiHeight();
    }

    public static void draw(GuiGraphicsExtractor gui, Font font, List<? extends FormattedText> lines, int mouseX, int mouseY, int screenWidth, int screenHeight, int maxTextWidth) {
        int widest = 0;
        for (FormattedText line : lines) widest = Math.max(widest, font.width(line));
        int wrap = wrapAt(widest, mouseX, screenWidth, maxTextWidth);
        List<FormattedCharSequence> shown = new ArrayList<>();
        for (FormattedText line : lines) {
            List<FormattedCharSequence> parts = font.split(line, wrap > 0 ? wrap : Integer.MAX_VALUE);
            if (parts.isEmpty()) shown.add(FormattedCharSequence.EMPTY);
            else shown.addAll(parts);
        }
        gui.renderTooltip(font, shown, (guiWidth, guiHeight, x, y, width, height) -> new Vector2i(left(width, wrap > 0, x, screenWidth), top(height, y, screenHeight)),
                mouseX, mouseY);
    }

    /** The width the lines are wrapped at, 0 when they stay as they are. */
    static int wrapAt(int widest, int mouseX, int screenWidth, int maxTextWidth) {
        int width = widest;
        boolean wraps = false;
        if (mouseX + 12 + width + 4 > screenWidth && mouseX - 16 - width < 4) {
            width = mouseX > screenWidth / 2 ? mouseX - 12 - 8 : screenWidth - 16 - mouseX;
            wraps = true;
        }
        if (maxTextWidth > 0 && width > maxTextWidth) {
            width = maxTextWidth;
            wraps = true;
        }
        return wraps ? Math.max(width, 0) : 0;
    }

    static int left(int width, boolean wrapped, int mouseX, int screenWidth) {
        boolean before = wrapped ? mouseX > screenWidth / 2 : mouseX + 12 + width + 4 > screenWidth;
        return before ? mouseX - 16 - width : mouseX + 12;
    }

    static int top(int height, int mouseY, int screenHeight) {
        int y = mouseY - 12;
        if (y < 4) return 4;
        return y + height + 4 > screenHeight ? screenHeight - height - 4 : y;
    }
}
