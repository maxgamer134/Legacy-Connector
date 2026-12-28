package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;

/** Which sprite an atlas coordinate belongs to, and whether that sprite is opaque. */
class AtlasSpritesTest {
    private static final Identifier ATLAS = Identifier.parse("m:textures/atlas/blocks.png");

    static class Sprite extends TextureAtlasSprite {
        Sprite(String name, int size, int x, int y, int lastPixel) {
            super(ATLAS, contents(name, size, lastPixel), 1024, 1024, x, y);
        }

        private static SpriteContents contents(String name, int size, int lastPixel) {
            NativeImage image = new NativeImage(size, size, false);
            image.fillRect(0, 0, size, size, 0xFF336699);
            image.setPixelRGBA(size - 1, size - 1, lastPixel);
            return new SpriteContents(Identifier.parse(name), new FrameSize(size, size), image, ResourceMetadata.EMPTY);
        }
    }

    @Test
    void aCoordinateFindsTheSpriteItLiesIn() {
        Sprite small = new Sprite("m:small", 8, 0, 0, -1), beside = new Sprite("m:beside", 8, 8, 0, -1), large = new Sprite("m:large", 256, 512, 256, -1);
        var index = new AtlasSprites.Index(null, List.of(small, beside, large));
        assertSame(small, index.at(4 / 1024F, 4 / 1024F));
        assertSame(beside, index.at(12 / 1024F, 4 / 1024F));
        assertSame(large, index.at(513 / 1024F, 257 / 1024F));
        assertSame(large, index.at(767 / 1024F, 511 / 1024F));
        assertSame(beside, index.at(8 / 1024F, 0F), "a border shows the texel after it");
        assertSame(small, index.at(4 / 1024F, 8 / 1024F), "nothing after it");
        assertNull(index.at(300 / 1024F, 300 / 1024F));
        assertNull(index.at(Float.NaN, 0.5F));
        assertNull(index.at(7.5F, 0.5F));
    }

    @Test
    void oneSeeThroughPixelMakesASpriteNotOpaque() {
        assertTrue(AtlasSprites.opaque(new Sprite("m:planks", 16, 0, 0, 0xFF000000)));
        assertFalse(AtlasSprites.opaque(new Sprite("m:glass", 16, 0, 0, 0x80000000)));
        assertFalse(AtlasSprites.opaque(null));
    }
}
