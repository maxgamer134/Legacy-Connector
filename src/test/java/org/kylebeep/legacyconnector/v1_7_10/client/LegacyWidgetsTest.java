package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.mojang.blaze3d.platform.NativeImage;
import org.junit.jupiter.api.Test;

/** The language button of the old widgets sheet: a 20x20 button made of the ends of the wide one, the icon in its middle. */
class LegacyWidgetsTest {
    private static final int LEFT = 0xFF0000AA, RIGHT = 0xFFAA0000, ICON = 0xFF00FF00;

    @Test
    void anIconButtonIsTheEndsOfTheWideOneWithTheIconOnTop() {
        try (NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 256, 256, true); NativeImage icon = new NativeImage(NativeImage.Format.RGBA, 15, 15, true)) {
            for (int y = 0; y < 20; y++) for (int x = 0; x < 200; x++) sheet.setPixelABGR(x, 66 + y, x < 100 ? LEFT : RIGHT);
            for (int y = 0; y < 15; y++) for (int x = 1; x < 15; x++) icon.setPixelABGR(x, y, ICON);
            LegacyWidgets.iconButton(sheet, 66, icon, 0, 106);
            assertEquals(LEFT, sheet.getPixelABGR(0, 106));
            assertEquals(RIGHT, sheet.getPixelABGR(19, 125));
            assertEquals(LEFT, sheet.getPixelABGR(3, 110), "a clear pixel of the icon shows the button");
            assertEquals(ICON, sheet.getPixelABGR(4, 109));
            assertEquals(ICON, sheet.getPixelABGR(17, 123));
            assertEquals(RIGHT, sheet.getPixelABGR(18, 123));
            assertEquals(0, sheet.getPixelABGR(20, 106), "nothing beside it");
            assertEquals(0, sheet.getPixelABGR(0, 126), "nothing below it");
        }
    }
}
