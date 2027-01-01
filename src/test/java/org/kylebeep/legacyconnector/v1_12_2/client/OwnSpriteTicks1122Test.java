package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import testmod1122.TurningSprite1122;

class OwnSpriteTicks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void forget() {
        TextureMap.mcc$blocks().mcc$stitchPre(() -> { }); // the sprites of a test are not the next one's
        TextureMap.mcc$blocks().mcc$listOwnAnimations();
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

    /** The block atlas, without GL. */
    private static class Blocks extends TextureAtlas {
        Blocks() {
            super(LOCATION_BLOCKS);
        }

        @Override
        public void bind() {}

        @Override
        public int getId() {
            return 77;
        }

        @Override
        public net.minecraft.client.renderer.texture.TextureAtlasSprite getSprite(ResourceLocation name) {
            return null;
        }
    }

    /** A class that uploads through GL11 itself: its GL calls bind the texture noted last, which has to be the atlas whatever was bound before the tick. */
    @Test
    @SuppressWarnings("unchecked")
    void theAtlasIsTheBoundTextureForItsOwnGlCalls() throws ReflectiveOperationException {
        List<Integer> bound = new ArrayList<>();
        class Own extends TurningSprite1122 {
            Own(String name) {
                super(name, false, 1, 1, 2);
            }

            @Override
            public void updateAnimation() {
                bound.add(RenderContext.mcc$boundById());
                RenderContext.mcc$boundById(5); // it binds something else
            }
        }
        TextureMap map = TextureMap.mcc$blocks();
        map.mcc$stitchPre(() -> { });
        map.setTextureEntry(new Own("lctest:first"));
        map.setTextureEntry(new Own("lctest:second"));
        map.mcc$listOwnAnimations();
        var game = Allocated.of(Minecraft.class);
        Allocated.set(game, Minecraft.class, "modelManager", Allocated.of(net.minecraft.client.resources.model.ModelManager.class));
        var instance = Minecraft.class.getDeclaredField("instance");
        instance.setAccessible(true);
        var stitched = org.kylebeep.legacyconnector.core.client.StitchedAtlases.class.getDeclaredField("STITCHED");
        stitched.setAccessible(true);
        var atlases = (Map<ResourceLocation, TextureAtlas>) stitched.get(null);
        Object noGame = instance.get(null);
        TextureAtlas noAtlas = atlases.put(TextureAtlas.LOCATION_BLOCKS, Allocated.of(Blocks.class));
        int before = RenderContext.mcc$boundById();
        try {
            instance.set(null, game);
            RenderContext.mcc$boundById(-1); // the last texture was bound by its name
            map.updateAnimations();
            assertEquals(List.of(77, 77), bound);
        } finally {
            instance.set(null, noGame);
            if (noAtlas == null) atlases.remove(TextureAtlas.LOCATION_BLOCKS);
            else atlases.put(TextureAtlas.LOCATION_BLOCKS, noAtlas);
            RenderContext.mcc$boundById(before);
        }
    }

    @Test
    void onlyASpriteWhoseClassRedrawsItIsTakenFromTheGame() {
        TextureMap map = TextureMap.mcc$blocks();
        map.mcc$stitchPre(() -> { });
        TurningSprite1122 own = new TurningSprite1122("lctest:own", false, 1, 1, 2);
        map.setTextureEntry(own);
        map.setTextureEntry(new Plain("lctest:plain"));
        assertTrue(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.parse("lctest:own")));
        assertFalse(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.parse("lctest:plain")));
        assertFalse(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_PARTICLES, ResourceLocation.parse("lctest:own")));
        map.mcc$listOwnAnimations();
        map.updateAnimations();
        assertEquals(1, own.ticks);
        own.broken = true;
        map.updateAnimations();
        map.updateAnimations();
        assertEquals(2, own.ticks, "a sprite that fails is not asked again");
        map.mcc$stitchPre(() -> { });
        assertFalse(OwnSpriteTicks1122.ownsTicks(TextureAtlas.LOCATION_BLOCKS, ResourceLocation.parse("lctest:own")));
    }
}
