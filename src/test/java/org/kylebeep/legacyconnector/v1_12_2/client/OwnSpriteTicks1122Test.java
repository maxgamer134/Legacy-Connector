package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.TurningSprite1122;

class OwnSpriteTicks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void forget() {
        OwnSpriteTicks1122.clear();
    }

    private static final class Plain extends TextureAtlasSprite {
        Plain(String name) {
            super(name);
        }
    }

    @Test
    void theFramesFollowTheirTimesAndStartAgain() {
        TurningSprite1122 sprite = new TurningSprite1122("lctest:turning", false, 2, 0xFF000001, 0xFF000002);
        for (int i = 0; i < 4; i++) sprite.updateAnimation();
        assertEquals(2, sprite.sent.size());
        assertArrayEquals(new int[] {0xFF000002}, sprite.sent.get(0));
        assertArrayEquals(new int[] {0xFF000001}, sprite.sent.get(1));
    }

    @Test
    void aBlendGoesFromOneFrameToTheNextAndKeepsTheFirstOnesAlpha() {
        TurningSprite1122 sprite = new TurningSprite1122("lctest:blend", true, 4, 0x80000000, 0xFF6428C8);
        sprite.updateAnimation();
        assertArrayEquals(new int[] {0x80190A32}, sprite.sent.get(0)); // a quarter of the way
    }

    @Test
    void onlyASpriteWhoseClassRedrawsItIsTakenFromTheGame() {
        TextureMap map = new TextureMap("textures");
        TurningSprite1122 own = new TurningSprite1122("lctest:own", false, 1, 1, 2);
        map.setTextureEntry(own);
        map.setTextureEntry(new Plain("lctest:plain"));
        assertTrue(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_BLOCKS, Identifier.parse("lctest:own")));
        assertFalse(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_BLOCKS, Identifier.parse("lctest:plain")));
        assertFalse(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_PARTICLES, Identifier.parse("lctest:own")));
        map.mcc$listOwnAnimations();
        map.updateAnimations();
        assertEquals(1, own.ticks);
        own.broken = true;
        map.updateAnimations();
        map.updateAnimations();
        assertEquals(2, own.ticks, "a sprite that fails is not asked again");
        map.mcc$stitchPre(() -> { });
        assertFalse(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_BLOCKS, Identifier.parse("lctest:own")));
    }
}
