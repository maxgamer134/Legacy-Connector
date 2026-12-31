package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** Pictures of 1.7.10 the game no longer ships, composed as 1.7.10 drew them. */
class FlatPictures1710Test {
    @Test
    void aHeadsIconIsItsFaceWithAShadow() throws Exception {
        var skin = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        skin.setRGB(8, 8, 0xFF112233);
        skin.setRGB(15, 15, 0xFF445566);
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(skin, "png", bytes);
        var icon = ImageIO.read(new ByteArrayInputStream(LegacySkullIcons.compose(bytes.toByteArray(), 0x1C1C1C)));
        assertEquals(16, icon.getWidth());
        assertEquals(0xFF112233, icon.getRGB(4, 4));
        assertEquals(0xFF445566, icon.getRGB(11, 11));
        assertEquals(0xFF1C1C1C, icon.getRGB(12, 12));
        assertEquals(0, icon.getRGB(3, 3) >>> 24);
        assertEquals(0, icon.getRGB(13, 12) >>> 24);
    }

    @Test
    void theMarkersStandFourInARow() throws Exception {
        var icons = new BufferedImage[7];
        for (int i = 0; i < 7; i++) {
            icons[i] = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
            icons[i].setRGB(0, 0, 0xFF000001 + i);
        }
        var sheet = ImageIO.read(new ByteArrayInputStream(LegacyMapIconSheet.compose(icons, 8)));
        assertEquals(32, sheet.getWidth());
        assertEquals(0xFF000001, sheet.getRGB(0, 0));
        assertEquals(0xFF000006, sheet.getRGB(8, 8));
        assertEquals(0xFF0094FF, sheet.getRGB(24, 8));
        assertEquals(0xFF0094FF, sheet.getRGB(31, 31));
    }
}
