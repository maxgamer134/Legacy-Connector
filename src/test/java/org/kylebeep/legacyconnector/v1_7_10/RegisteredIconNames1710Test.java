package org.kylebeep.legacyconnector.v1_7_10;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_6_4.bridge.SpriteSheets147;

/** An icon reports the name it was registered with, as 1.7.10's sprites did, and is drawn with its modern sprite. */
class RegisteredIconNames1710Test {
    static final class OwnSprite extends TextureAtlasSprite {
        OwnSprite(String name) {
            super(name);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aRegisteredIconKeepsItsName() {
        var blocks = new TextureMap(0, "textures/blocks");
        var icon = blocks.registerIcon("icontest:machines/spark");
        assertEquals("icontest:machines/spark", icon.getIconName());
        assertEquals("icontest:blocks/machines/spark", icon.mcc$modernName());
        assertSame(icon, blocks.registerIcon(icon.getIconName()), "registering the reported name again finds the same icon");
        assertEquals("icontest:gem", new TextureMap(1, "textures/items").registerIcon("icontest:gem").getIconName());
    }

    @Test
    void aSpriteOfTheModsOwnKeepsTheNameItWasMadeWith() {
        var sprite = new OwnSprite("icontest:made");
        assertTrue(new TextureMap(0, "textures/blocks").setTextureEntry("icontest:entry", sprite));
        assertEquals("icontest:made", sprite.getIconName());
        assertEquals("icontest:blocks/entry", sprite.mcc$modernName());
    }

    @Test
    void theAtlasIsBuiltFromTheModernNames() {
        var own = new TextureMap(7311, "textures/icontest_sheet");
        own.registerIcon("icontest:dot");
        assertTrue(TextureMap.mcc$spriteIds().contains("icontest:icontest_sheet/dot"));
    }

    @Test
    void theGamesOwnIconsHaveNoDomain() throws Exception {
        var list = net.neoforged.fml.ModList.class.getDeclaredField("INSTANCE");
        list.setAccessible(true);
        Object before = list.get(null);
        try {
            if (before == null) net.neoforged.fml.ModList.of(java.util.List.of(), java.util.List.of()); // looks through the mods for a texture of that name
            var stone = new TextureMap(0, "textures/blocks").mcc$vanillaIcon("stone");
            assertEquals("stone", stone.getIconName());
            assertEquals(1, SpriteSheets147.indexOf(stone, true), "the second tile of the old terrain sheet");
        } finally {
            list.set(null, before);
        }
    }
}
