package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** The game's logo in the two layouts it had: two pieces on a square sheet up to 1.19.4, one wide picture since 1.20. */
class LegacyTitleSheetTest {
    /** A picture that says at each pixel where it is. */
    private static NativeImage marked(int width, int height) {
        NativeImage out = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) out.setPixelRGBA(x, y, 0xFF000000 | y << 12 | x);
        return out;
    }

    /** The column of the wide logo, of 1024, at a column of the 274 the old screens draw. */
    private static int column(int pixel) {
        return pixel & 0xFFF;
    }

    @Test
    void theTwoPiecesOfAnOldTitleScreenAreTheWholeLogo() {
        try (NativeImage logo = marked(1024, 256); NativeImage sheet = LegacyTitleSheet.sheet(logo)) {
            assertEquals(1024, sheet.getWidth());
            assertEquals(1024, sheet.getHeight());
            // blit(x, 10, 0, 0, 155, 44) and blit(x + 155, 10, 0, 45, 155, 44) of 256 x 256, here four times as fine
            assertEquals(0xFF000000, sheet.getPixelRGBA(0, 0));
            int last = column(sheet.getPixelRGBA(155 * 4 - 1, 0)), first = column(sheet.getPixelRGBA(0, 45 * 4));
            assertEquals(579, first, "155 of 274 parts of the logo");
            assertEquals(1, first - last, "the second piece goes on where the first ends");
            assertEquals(1023, column(sheet.getPixelRGBA(119 * 4 - 1, 45 * 4)), "the right edge of the logo");
            assertEquals(0xFF000000 | 175 << 12, sheet.getPixelRGBA(0, 44 * 4 - 1), "its lower edge");
            assertEquals(0, sheet.getPixelRGBA(0, 44 * 4), "the row between the pieces");
            assertEquals(0, sheet.getPixelRGBA(119 * 4, 45 * 4), "right of the second piece");
            assertEquals(0, sheet.getPixelRGBA(0, 89 * 4), "below it");
        }
    }

    @Test
    void anOldSheetUnderTheGamesNameIsLaidOutForTheGamesTitleScreen() {
        for (int size : new int[] {256, 512, 1024}) {
            int s = size / 256;
            try (NativeImage now = LegacyTitleSheet.loaded(LegacyTitleSheet.LOGO, marked(size, size))) {
                assertEquals(1024, now.getWidth());
                assertEquals(256, now.getHeight());
                assertEquals(0xFF000000, now.getPixelRGBA(0, 0));
                // LogoRenderer draws 256 x 44 of 256 x 64
                assertEquals(0xFF000000 | 44 * s - 1 << 12, now.getPixelRGBA(0, 175));
                assertEquals(45 * s, now.getPixelRGBA(1023, 0) >> 12 & 0xFFF, "the second piece");
                // 274 columns become 256, so the last column shown is the last or the one before it
                assertEquals(119 * s - 1, column(now.getPixelRGBA(1023, 0)), 1, "the end of the second piece");
                assertEquals(155 * s - 1, column(now.getPixelRGBA(579, 0)), 1, "the end of the first");
                assertEquals(0, now.getPixelRGBA(0, 176), "below the logo");
            }
        }
    }

    @Test
    void theGamesOwnLogoAndEveryOtherPictureStayAsTheyAre() {
        try (NativeImage logo = marked(1024, 256); NativeImage square = marked(256, 256)) {
            assertSame(logo, LegacyTitleSheet.loaded(LegacyTitleSheet.LOGO, logo));
            assertSame(square, LegacyTitleSheet.loaded(ResourceLocation.withDefaultNamespace("textures/gui/container/furnace.png"), square));
            assertSame(square, LegacyTitleSheet.loaded(ResourceLocation.fromNamespaceAndPath("x", "textures/gui/title/minecraft.png"), square));
        }
    }
}
