package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationFrame;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** 1.16's interpolated-frame blend: the current and next frame mixed by how far the current frame has run, a subclass's own pixels read through getPixel. */
class InterpolationData1165Test {
    private static final Identifier NAME = Identifier.parse("m:block/pulse");
    private static final int RED = 0xFF0000FF, BLUE = 0xFFFF0000; // ABGR as NativeImage stores it

    static final class Sprite extends TextureAtlasSprite {
        Sprite(SpriteContents contents) {
            super(Identifier.parse("minecraft:textures/atlas/blocks.png"), contents, 64, 64, 0, 0);
        }
    }

    /** Two 2x2 frames stacked (red, then blue), each shown 4 ticks, interpolated. */
    private static SpriteContents twoFrames() {
        NativeImage image = new NativeImage(2, 4, false);
        for (int y = 0; y < 4; y++) for (int x = 0; x < 2; x++) image.setPixelABGR(x, y, y < 2 ? RED : BLUE);
        AnimationMetadataSection animation = new AnimationMetadataSection(List.of(new AnimationFrame(0, 4), new AnimationFrame(1, 4)), 2, 2, 4, true);
        return Sprites1165.contents(new SpriteInfo1165(NAME, 2, 2, animation), 0, image);
    }

    @Test
    void halfwayThroughAFrameMixesTheTwoEqually() {
        SpriteContents contents = twoFrames();
        Sprite sprite = new Sprite(contents);
        InterpolationData1165 data = new InterpolationData1165(sprite, Sprites1165.info(sprite), 0);
        try {
            Sprites1165.setFrame(sprite, 0);
            Sprites1165.setSubFrame(sprite, 2);
            assertTrue(data.blend());
            int pixel = data.activeFrame[0].getPixelABGR(1, 1);
            assertEquals(0xFF, pixel >>> 24, "alpha of the current frame");
            assertEquals(127, pixel & 0xFF, "red half");
            assertEquals(127, pixel >> 16 & 0xFF, "blue half");

            Sprites1165.setSubFrame(sprite, 0);
            assertTrue(data.blend());
            assertEquals(RED, data.activeFrame[0].getPixelABGR(0, 0), "start of the frame: the current frame alone");
        } finally {
            data.close();
            contents.close();
        }
    }

    @Test
    void aSubclassReadsItsOwnPixels() {
        SpriteContents contents = twoFrames();
        Sprite sprite = new Sprite(contents);
        InterpolationData1165 data = new InterpolationData1165(sprite, Sprites1165.info(sprite), 0) {
            @Override
            protected int getPixel(int frameIndex, int mipLevel, int x, int y) {
                return frameIndex == 0 ? 0xFF000000 : 0xFF0000FF; // frame 0 black, frame 1 red
            }
        };
        try {
            Sprites1165.setFrame(sprite, 1); // the last frame blends into the first
            Sprites1165.setSubFrame(sprite, 1);
            assertTrue(data.blend());
            assertEquals(191, data.activeFrame[0].getPixelABGR(0, 0) & 0xFF, "three quarters of the current (red) frame, from the subclass's pixels");
        } finally {
            data.close();
            contents.close();
        }
    }

    @Test
    void aStillSpriteBlendsNothing() {
        NativeImage image = new NativeImage(2, 2, false);
        SpriteContents contents = Sprites1165.contents(new SpriteInfo1165(NAME, 2, 2, AnimationMetadataSection.EMPTY), 0, image);
        Sprite sprite = new Sprite(contents);
        InterpolationData1165 data = new InterpolationData1165(sprite, Sprites1165.info(sprite), 0);
        try {
            assertFalse(data.blend());
        } finally {
            data.close();
            contents.close();
        }
    }
}
