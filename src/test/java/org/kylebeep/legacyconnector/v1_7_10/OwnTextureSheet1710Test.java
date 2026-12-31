package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.net.minecraftforge.client.event.TextureStitchEvent;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's own texture sheet that is loaded before the mod listens for the stitching: 1.7.10 stitched it again after start-up. */
class OwnTextureSheet1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Icons {
        IIcon icon;
        int stitched;

        @SubscribeEvent
        public void stitch(TextureStitchEvent.Pre event) {
            if (event.map.getTextureType() != 7194) return;
            stitched++;
            icon = event.map.registerIcon("sheettest:thing");
        }
    }

    @Test
    void aSheetLoadedTooEarlyGetsItsIconsLater() {
        Icons icons = new Icons();
        TextureMap neverLoaded = new TextureMap(7195, "textures/sheettest_other");
        assertNotNull(neverLoaded);
        new TextureManager().loadTextureMap(new ResourceLocation("textures/atlas/sheettest.png"), new TextureMap(7194, "textures/sheettest"));
        MinecraftForge.EVENT_BUS.register(icons);
        try {
            assertNull(icons.icon);
            TextureMap.mcc$loadOwnAgain();
            assertEquals(1, icons.stitched);
            assertNotNull(icons.icon);
            assertEquals("sheettest:sheettest/thing", icons.icon.mcc$modernName());
            assertEquals("sheettest:thing", icons.icon.getIconName());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(icons);
        }
    }
}
