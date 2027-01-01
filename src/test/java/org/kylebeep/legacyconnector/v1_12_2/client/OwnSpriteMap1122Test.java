package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Names and sprites as 1.12.2's texture maps gave them. */
class OwnSpriteMap1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aMapOfAModsOwnHasOnlyItsOwnSprites() {
        var own = new TextureMap("textures/spritetest");
        var mine = own.registerSprite(new ResourceLocation("spritetest", "gauge"));
        assertSame(mine, own.getAtlasSprite("spritetest:gauge"));
        assertNotSame(mine, own.getAtlasSprite("minecraft:blocks/stone"));
        assertSame(own.getMissingSprite(), own.getAtlasSprite("minecraft:blocks/stone"), "the block atlas has it, this map does not");
    }

    @Test
    void aSpriteOfTheGameHasItsNameOf1122() {
        assertEquals("minecraft:blocks/stone", name("minecraft:block/stone"));
        assertEquals("minecraft:blocks/planks_oak", name("minecraft:block/oak_planks"));
        assertEquals("minecraft:blocks/structure_block_save", name("minecraft:block/structure_block_save"));
        assertEquals("minecraft:items/apple", name("minecraft:item/apple"));
        assertEquals("spritetest:block/stone", name("spritetest:block/stone"), "a mod's own keeps the name it has");
    }

    private static String name(String modern) {
        return Sprites1122.legacyName(net.minecraft.resources.ResourceLocation.parse(modern));
    }
}
