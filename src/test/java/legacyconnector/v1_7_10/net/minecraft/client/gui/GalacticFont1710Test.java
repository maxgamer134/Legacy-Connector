package legacyconnector.v1_7_10.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Minecraft.standardGalacticFontRenderer is a renderer on the enchanting table's sheet (startGame of 1.7.10), not the game's plain font. */
class GalacticFont1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theEnchantingTablesFontHasItsOwnSheet() {
        FontRenderer.mcc$registerGameFont();
        Minecraft game = Minecraft.getMinecraft();
        assertSame(FontRenderer.INSTANCE, game.fontRenderer);
        assertNotSame(FontRenderer.INSTANCE, game.standardGalacticFontRenderer);
        assertEquals("textures/font/ascii_sga.png", game.standardGalacticFontRenderer.locationFontTexture.getResourcePath());
        assertEquals("textures/font/ascii.png", game.fontRenderer.locationFontTexture.getResourcePath());
    }
}
