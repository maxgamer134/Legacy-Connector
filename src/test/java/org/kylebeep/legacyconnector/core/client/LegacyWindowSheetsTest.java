package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The flame, arrows and buttons a 1.13.2 to 1.20.1 mod draws from the game's window sheets are back at their old places. */
class LegacyWindowSheetsTest {
    private static final int WINDOW = 0xFFC6C6C6;

    /** A sheet as the game has it now: the window alone, the rest empty. */
    private static NativeImage sheet(int scale) {
        NativeImage out = new NativeImage(256 * scale, 256 * scale, true);
        out.fillRect(0, 0, 176 * scale, 166 * scale, WINDOW);
        return out;
    }

    /** A picture that says at each pixel where it is in the sprite. */
    private static NativeImage marked(int width, int height) {
        NativeImage out = new NativeImage(width, height, false);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) out.setPixelABGR(x, y, 0xFF000000 | y << 8 | x);
        return out;
    }

    private static List<LegacyWindowSheets.Part> parts(String sheet) {
        return LegacyWindowSheets.of(Identifier.withDefaultNamespace("textures/gui/container/" + sheet + ".png"));
    }

    @Test
    void theFlameAndTheArrowAreWhereAFurnaceWindowDrawsThem() {
        try (NativeImage sheet = sheet(1)) {
            LegacyWindowSheets.restore(parts("furnace"), sheet, name -> name.endsWith("lit_progress") ? marked(14, 14) : marked(24, 16));
            // AbstractFurnaceScreen: blit(x + 56, y + 36 + 12 - k, 176, 12 - k, 14, k + 1) and blit(x + 79, y + 34, 176, 14, l + 1, 16)
            assertEquals(0xFF000000, sheet.getPixelABGR(176, 0));
            assertEquals(0xFF000D0D, sheet.getPixelABGR(189, 13));
            assertEquals(0xFF000000, sheet.getPixelABGR(176, 14));
            assertEquals(0xFF000F17, sheet.getPixelABGR(199, 29));
            assertEquals(0, sheet.getPixelABGR(200, 14));
            assertEquals(WINDOW, sheet.getPixelABGR(175, 14), "the window itself");
        }
    }

    @Test
    void aFinerPackKeepsItsResolutionAndAnAnimationShowsItsFirstPicture() {
        try (NativeImage sheet = sheet(2)) {
            // the flame twice as fine, the arrow as in the game but with three pictures below each other
            LegacyWindowSheets.restore(parts("furnace"), sheet, name -> name.endsWith("lit_progress") ? marked(28, 28) : marked(24, 48));
            assertEquals(0xFF001B1B, sheet.getPixelABGR(379, 27));
            assertEquals(0xFF000F17, sheet.getPixelABGR(399, 59));
            assertEquals(0xFF000F17, sheet.getPixelABGR(398, 58));
        }
    }

    @Test
    void aSheetThatStillHasAPartKeepsIt() {
        try (NativeImage sheet = sheet(1)) {
            sheet.setPixelABGR(180, 5, 0xFF112233);
            LegacyWindowSheets.restore(parts("furnace"), sheet, name -> name.endsWith("lit_progress") ? marked(14, 14) : marked(24, 16));
            assertEquals(0xFF112233, sheet.getPixelABGR(180, 5));
            assertEquals(0, sheet.getPixelABGR(176, 0), "nothing of the new flame around the pack's own");
            assertEquals(0xFF000F17, sheet.getPixelABGR(199, 29));
        }
    }

    @Test
    void aMissingSpriteOrAnOddSheetChangesNothing() {
        try (NativeImage sheet = sheet(1); NativeImage odd = new NativeImage(100, 100, true)) {
            LegacyWindowSheets.restore(parts("anvil"), sheet, name -> null);
            assertEquals(0, sheet.getPixelABGR(0, 166));
            LegacyWindowSheets.restore(parts("anvil"), odd, name -> marked(110, 16));
            assertEquals(0, odd.getPixelABGR(0, 0));
        }
    }

    @Test
    void onlyTheGamesOwnWindowSheetsAreMeant() {
        assertNotNull(parts("anvil"));
        assertNull(parts("dispenser"), "nothing was cut out of it");
        assertNull(LegacyWindowSheets.of(Identifier.fromNamespaceAndPath("somemod", "textures/gui/container/furnace.png")));
        assertNull(LegacyWindowSheets.of(Identifier.withDefaultNamespace("textures/gui/furnace.png")));
    }

    /** Every sheet in the game's own size, read from its file: a part that lies outside, or a sheet of another size, was never put back. */
    @Test
    void everySheetOfTheGameTakesItsParts() throws java.io.IOException {
        for (String name : LegacyWindowSheets.sheets().keySet()) {
            String path = "textures/gui/" + (name.equals("book") ? "" : "container/") + name + ".png";
            List<LegacyWindowSheets.Part> parts = LegacyWindowSheets.of(Identifier.withDefaultNamespace(path));
            assertNotNull(parts, path);
            try (var in = net.minecraft.client.Minecraft.class.getResourceAsStream("/assets/minecraft/" + path)) {
                assertNotNull(in, path);
                try (NativeImage sheet = NativeImage.read(in)) {
                    LegacyWindowSheets.restore(parts, sheet, sprite -> marked(200, 200));
                    for (LegacyWindowSheets.Part part : parts) assertEquals(0xFF000000, sheet.getPixelABGR(part.x(), part.y()), name + " " + part);
                }
            }
        }
    }

    /** PageButton of 1.13.2 to 1.20.1: blit(BOOK, x, y, highlighted ? 23 : 0, forward ? 192 : 205, 23, 13). */
    @Test
    void theBooksPageArrows() {
        List<LegacyWindowSheets.Part> arrows = LegacyWindowSheets.of(Identifier.withDefaultNamespace("textures/gui/book.png"));
        assertEquals(List.of("widget/page_forward 0 192", "widget/page_forward_highlighted 23 192", "widget/page_backward 0 205", "widget/page_backward_highlighted 23 205"),
                arrows.stream().map(p -> p.sprite() + " " + p.x() + " " + p.y()).toList());
        assertNull(parts("book"));
    }

    @Test
    void partsStayOnTheirSheetAndApartFromEachOther() {
        LegacyWindowSheets.sheets().forEach((name, parts) -> {
            assertFalse(parts.isEmpty(), name);
            for (LegacyWindowSheets.Part a : parts) {
                assertTrue(a.x() >= 0 && a.y() >= 0 && a.x() + a.w() <= LegacyWindowSheets.size(parts) && a.y() + a.h() <= LegacyWindowSheets.size(parts), name + " " + a);
                for (LegacyWindowSheets.Part b : parts) {
                    boolean apart = a == b || a.x() + a.w() <= b.x() || b.x() + b.w() <= a.x() || a.y() + a.h() <= b.y() || b.y() + b.h() <= a.y();
                    assertTrue(apart, name + " " + a + " " + b);
                }
            }
        });
    }
}
