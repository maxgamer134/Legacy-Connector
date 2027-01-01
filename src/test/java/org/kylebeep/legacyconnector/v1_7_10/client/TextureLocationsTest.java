package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

/** Mod-domain texture paths with a leading slash normalize to that mod's asset namespace rather than classpath textures. */
class TextureLocationsTest {
    /** The texture lookup makes the 1.7.10 client object, which asks for the game folder: without one every later test of the run fails on it. */
    @org.junit.jupiter.api.BeforeAll
    static void gameFolder(@org.junit.jupiter.api.io.TempDir java.nio.file.Path gameDir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(gameDir);
    }

    @Test
    void modDomainLeadingSlashStripsSlashAndNormalizesInvalidChars() {
        ResourceLocation rl = TextureLocations.modern("examplemod", "/textures/desc/item#0.png");
        assertEquals("examplemod", rl.getNamespace());
        assertEquals("textures/desc/item_0.png", rl.getPath());
    }

    /** Only pictures today's game has elsewhere or in another layout need the exception; the block atlas and the screens have their own ways. */
    @Test
    void picturesAModBringsUnderTheirOldName() {
        var files = java.util.Set.of("textures/entity/illager/illusionist.png", "textures/entity/bat.png", "textures/entity/wolf/own.png",
                "textures/blocks/stone.png", "textures/gui/icons.png", "models/block/stone.json", "textures/entity/bat.png.mcmeta");
        var moved = TextureLocations.moved(files);
        assertEquals(java.util.Set.of("textures/entity/illager/illusionist.png", "textures/entity/bat.png"), moved);
    }

    @Test
    void defaultSteveAndAlexMapToLegacy32PxSheets() {
        assertEquals(LegacyEntityTextures.STEVE_32, TextureLocations.modern("minecraft", "textures/entity/steve.png"));
        assertEquals(LegacyEntityTextures.ALEX_32, TextureLocations.modern("minecraft", "textures/entity/alex.png"));
    }

    /** The file of 1.20.1 under the same name has sixteen icons in a row; a mod's own map item (1.7.10) drew four by four of them for one marker. */
    @Test
    void mapMarkersAreTheSheetWithFourInARow() {
        assertEquals("minecraft:" + LegacyMapIconSheet.PATH, TextureLocations.modern("minecraft", "textures/map/map_icons.png").toString());
        assertEquals("examplemod:textures/map/map_icons.png", TextureLocations.modern("examplemod", "textures/map/map_icons.png").toString());
    }
}
