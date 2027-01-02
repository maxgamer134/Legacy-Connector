package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

/** A picture a jar drew into a place of its copy of the game's sheet that the game left empty (#937). */
class DrawnSheetTileB173Test {
    @Test
    void onlyADrawnPlaceGivesATile() {
        BufferedImage sheet = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
        sheet.setRGB(10 * 16 + 3, 16 + 4, 0xFF123456); // place 26
        assertEquals(0xFF123456, AssetsB173.drawnTile(sheet, 26).getRGB(3, 4));
        assertNull(AssetsB173.drawnTile(sheet, 27));
        assertNull(AssetsB173.drawnTile(sheet, 256));
        assertNull(AssetsB173.drawnTile(new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB), 0));
    }
}
