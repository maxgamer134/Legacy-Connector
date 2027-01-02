package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Which mods draw the two vanilla sheets by tile position, and which tile a position is. */
class VanillaSheetTilesTest {
    /** The texture lookup makes the 1.7.10 client object, which asks for the game folder: without one every later test of the run fails on it. */
    @org.junit.jupiter.api.BeforeAll
    static void gameFolder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void bothSheetsAreKnownByPath() {
        assertTrue(Textures152.isVanillaSheet("/terrain.png"));
        assertTrue(Textures152.isVanillaSheet("/gui/items.png"));
        assertTrue(Textures152.isVanillaSheet("gui/items.png"));
        assertFalse(Textures152.isVanillaSheet("/gui/gui.png"));
        assertFalse(Textures152.isVanillaSheet("/mymod/gui/items.png"));
        assertFalse(Textures152.isVanillaSheet(null));
    }

    /** The achievement window's sheet (a mod's own toast drew the missing texture, #721) and the mob skins are found under their names of 1.7.10. */
    @Test
    void oldVanillaPathsLeadToImagesTheGameOrTheLayerHas() {
        assertEquals("textures/gui/achievement/achievement_background.png", Textures152.VANILLA.get("achievement/bg.png"));
        for (var e : Textures152.VANILLA.entrySet()) {
            if (!e.getKey().startsWith("mob/") || java.util.Set.of("textures/entity/steve.png", "textures/entity/zombie_pigman.png", "textures/entity/bat.png").contains(e.getValue())) continue; // composed at run time
            var now = org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations.modern("minecraft", e.getValue());
            if (!now.getNamespace().equals("minecraft") || org.kylebeep.legacyconnector.core.client.ComposedSheetsForTests.composes(now.getPath())) continue;
            assertTrue(net.minecraft.client.Minecraft.class.getResource("/assets/minecraft/" + now.getPath()) != null, e.getKey() + " -> " + now);
        }
    }

    /** The sheet itself has only a blue square at 14, the game's animation painted the portal over it: a mod's portal block (Twilight Forest) names that tile. */
    @Test
    void theTilesOfTheAnimationsHaveATexture() {
        assertEquals("minecraft:block/nether_portal", String.valueOf(SpriteSheets147.spriteId("/terrain.png", 14, true)));
        assertEquals(14, SpriteSheets147.terrainIndexOf("portal"));
        for (int tile : new int[] {14, 31, 47, 205, 206, 237, 238}) assertFalse(SpriteSheets147.spriteId("/terrain.png", tile, true).contains("missingno"), "tile " + tile);
    }

    @Test
    void iconPositionsOf152AreLeftAlone() {
        for (String old : new String[] {"1.4.7", "1.3.2", "1.2.5", "1.1", "1.0", ""}) assertTrue(Textures152.drawsSheetTiles(old), old);
        for (String atlas : new String[] {"1.5.2", "1.6.4", "1.7.2", "1.7.10"}) assertFalse(Textures152.drawsSheetTiles(atlas), atlas);
    }

    @Test
    void positionsNameTheirTile() {
        // the rocket of 1.4.6: tile 201, column 9 of row 12
        assertEquals(201, SpriteSheets147.tileAt("/gui/items.png", (9 * 16 + 8) / 256.0, (12 * 16 + 8) / 256.0));
        assertEquals(0, SpriteSheets147.tileAt("/gui/items.png", -0.1, -0.1));
        assertEquals(255, SpriteSheets147.tileAt("/gui/items.png", 1.2, 1.2));
    }

    @Test
    void virtualTilesOfOverridesAreFoundBelowTheImage() {
        String sheet = "/tilestest/items.png";
        SpriteSheets147.override(sheet, "/tilestest/own.png", 261);
        assertEquals(261, SpriteSheets147.tileAt(sheet, (5 * 16 + 8) / 256.0, (16 * 16 + 8) / 256.0));
        assertEquals(246, SpriteSheets147.tileAt(sheet, (6 * 16 + 8) / 256.0, (16 * 16 + 8) / 256.0));
    }

    @Test
    void aPlaceTheGamesSheetLeftEmptyShowsWhatTheJarDrewThere() {
        assertEquals("legacy147:blocks/gui_items_png/193", SpriteSheets147.spriteId("/gui/items.png", 193, false));
    }
}
