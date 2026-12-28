package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.MultiLineLabel;

/**
 * 1.20.1's {@code TitleScreen.WarningLabel}: a centred multi-line notice under the title-screen buttons. 1.20.1 made one only for the 32-bit Java
 * deprecation notice; 1.21.1 dropped the notice with the class, so its title screen never has one ({@code ClientCompat.titleWarningLabel} answers
 * null, the value 1.20.1 had on every 64-bit system). Mods' own title screens read it to draw it as vanilla did.
 */
public record LegacyWarningLabel1201(Font font, MultiLineLabel label, int x, int y) {
    /** Draws the notice centred at {@code x} on a dark background, text at {@code y}; {@code alpha} is the fade (alpha in the top byte). */
    public void render(GuiGraphicsExtractor graphics, int alpha) {
        int w = label.getWidth();
        int h = label.getLineCount() * 9;
        graphics.fill(x - w / 2 - 2, y - 2, x + w / 2 + 2, y + h + 2, 0x200000 | Math.min(alpha, 0x55000000));
        label.renderCentered(graphics, x, y, 9, 0xFFFFFF | alpha);
    }
}
