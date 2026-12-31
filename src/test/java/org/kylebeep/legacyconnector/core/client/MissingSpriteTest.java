package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Map;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.world.inventory.InventoryMenu;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.client.Sprites1122;
import org.kylebeep.legacyconnector.v1_7_10.client.AtlasUV;

/** Every name the atlas does not have gives the one missing sprite, in 1.7.10 and in 1.12.2: mods compare with it by identity. */
class MissingSpriteTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Sprite extends TextureAtlasSprite {
        Sprite(String name, int x) {
            super(InventoryMenu.BLOCK_ATLAS, new SpriteContents(ResourceLocation.parse(name), new FrameSize(2, 2), new NativeImage(2, 2, true),
                    ResourceMetadata.EMPTY), 16, 16, x, 0);
        }
    }

    @Test
    void in1122() throws ReflectiveOperationException {
        var missing = new Sprite("minecraft:missingno", 0);
        var stone = new Sprite("testmod:blocks/stone", 4);
        var map = new legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap("textures");
        // it stands for the block atlas: a map a mod made for itself has only the sprites registered in it
        var blocks = map.getClass().getDeclaredField("blocks");
        blocks.setAccessible(true);
        var games = blocks.get(null);
        blocks.set(null, map);
        var early = map.getAtlasSprite("testmod:blocks/stone");
        Sprites1122.setBaking(id -> id.equals(stone.contents().name()) ? stone : missing);
        try {
            assertSame(map.getMissingSprite(), map.mcc$spriteOf(missing));
            assertSame(map.getMissingSprite(), map.getAtlasSprite("testmod:blocks/none"));
            assertSame(map.getMissingSprite(), map.getAtlasSprite("minecraft:missingno"));
            assertEquals("missingno", map.getMissingSprite().getIconName());
            assertSame(early, map.getAtlasSprite("testmod:blocks/stone"), "asked for before the atlas was there");
            assertSame(early, map.mcc$spriteOf(stone));
            assertEquals(stone.getU0(), early.getMinU());
        } finally {
            blocks.set(null, games);
            Sprites1122.setBaking(null);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void in1710() throws ReflectiveOperationException {
        var missing = new Sprite("minecraft:missingno", 0);
        var stone = new Sprite("testmod:blocks/stone", 4);
        TextureAtlas atlas = Allocated.of(TextureAtlas.class);
        Allocated.set(atlas, TextureAtlas.class, "texturesByName", Map.of(stone.contents().name(), stone));
        Allocated.set(atlas, TextureAtlas.class, "missingSprite", missing);
        var field = StitchedAtlases.class.getDeclaredField("STITCHED");
        field.setAccessible(true);
        var stitched = (Map<ResourceLocation, TextureAtlas>) field.get(null);
        var map = new legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap(0, "textures/blocks");
        var none = map.getAtlasSprite("missingno");
        assertNotSame(none, map.getAtlasSprite("testmod:none"), "no atlas to ask yet");
        var before = stitched.put(InventoryMenu.BLOCK_ATLAS, atlas);
        AtlasUV.invalidate();
        try {
            assertSame(none, map.getAtlasSprite("testmod:none"));
            assertSame(none, map.getAtlasSprite(null));
            assertEquals("missingno", none.getIconName());
            assertNotSame(none, map.getAtlasSprite("testmod:stone"));
        } finally {
            if (before == null) stitched.remove(InventoryMenu.BLOCK_ATLAS);
            else stitched.put(InventoryMenu.BLOCK_ATLAS, before);
            AtlasUV.invalidate();
        }
    }
}
