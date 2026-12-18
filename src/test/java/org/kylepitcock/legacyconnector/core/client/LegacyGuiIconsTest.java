package org.kylepitcock.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** The old GUI icon sheet put together from the 1.20.2+ sprites: cells where 1.16-1.20.1 code blits them, and sprites that exist in 1.21.1. */
class LegacyGuiIconsTest {
    private static byte[] solid(int width, int height, int argb) throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, argb);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    void cellsStayOnTheSheetAndNeverOverlap() {
        List<LegacyGuiIcons.Cell> cells = LegacyGuiIcons.layout();
        Set<Long> taken = new HashSet<>();
        Set<String> sprites = new HashSet<>();
        for (LegacyGuiIcons.Cell c : cells) {
            assertTrue(sprites.add(c.sprite()), "sprite placed twice: " + c.sprite());
            assertTrue(c.x() >= 0 && c.y() >= 0 && c.x() + c.width() <= 256 && c.y() + c.height() <= 256, c.toString());
            for (int y = c.y(); y < c.y() + c.height(); y++)
                for (int x = c.x(); x < c.x() + c.width(); x++) assertTrue(taken.add(((long) x << 16) | y), "overlap at " + x + "," + y + ": " + c);
        }
    }

    @Test
    void spritesLandWhereLegacyCodeBlitsThem() throws IOException {
        Map<String, Integer> colors = new HashMap<>();
        Map<String, int[]> sizes = new HashMap<>();
        for (LegacyGuiIcons.Cell c : LegacyGuiIcons.layout()) {
            colors.put(c.sprite(), 0xFF000000 | (colors.size() * 7919 + 1));
            sizes.put(c.sprite(), new int[] {c.width() * 2, c.height() * 2});   // a 2x resource pack: scaled into the cell
        }
        byte[] png = LegacyGuiIcons.compose(name -> {
            try {
                int[] size = sizes.get(name);
                return solid(size[0], size[1], colors.get(name));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(png));
        assertEquals(256, sheet.getWidth());
        // 1.16 IngameGui: full food shank at (52, 27), half heart at (61, 0), empty armor at (16, 9), bursting air at (25, 18), xp progress at (0, 69)
        assertEquals((int) colors.get("hud/food_full"), sheet.getRGB(52 + 4, 27 + 4));
        assertEquals((int) colors.get("hud/heart/half"), sheet.getRGB(61 + 4, 4));
        assertEquals((int) colors.get("hud/heart/hardcore_full"), sheet.getRGB(52 + 4, 45 + 4));
        assertEquals((int) colors.get("hud/heart/poisoned_full"), sheet.getRGB(88 + 4, 4));
        assertEquals((int) colors.get("hud/armor_empty"), sheet.getRGB(16 + 4, 9 + 4));
        assertEquals((int) colors.get("hud/air_bursting"), sheet.getRGB(25 + 4, 18 + 4));
        assertEquals((int) colors.get("hud/experience_bar_progress"), sheet.getRGB(100, 71));
        assertEquals((int) colors.get("icon/ping_5"), sheet.getRGB(4, 179));
        assertEquals(0, sheet.getRGB(250, 250) >>> 24, "an unused cell stays transparent");
    }

    @Test
    void aMissingSpriteLeavesItsCellEmpty() throws IOException {
        BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(LegacyGuiIcons.compose(name -> null)));
        assertEquals(0, sheet.getRGB(56, 31) >>> 24);
    }

    @Test
    void everySpriteExistsInTheGame() {
        // the game's assets are on the test classpath in the development environment; skip where they are not
        Assumptions.assumeTrue(getClass().getResource("/assets/minecraft/textures/gui/sprites/hud/food_full.png") != null, "no game assets on the classpath");
        List<String> missing = new ArrayList<>();
        for (LegacyGuiIcons.Cell c : LegacyGuiIcons.layout()) {
            try (InputStream in = getClass().getResourceAsStream("/assets/minecraft/textures/gui/sprites/" + c.sprite() + ".png")) {
                if (in == null) missing.add(c.sprite());
            } catch (IOException e) {
                missing.add(c.sprite());
            }
        }
        assertEquals(List.of(), missing);
    }
}
