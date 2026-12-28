package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceMetadata;
import org.junit.jupiter.api.Test;

/** Small and odd textures of old mods are stitched larger, and a coordinate within them shows the pixel it showed before. */
class EvenSpritesTest {
    private static int levels(int[] size) {
        return Integer.numberOfTrailingZeros(Math.min(Integer.lowestOneBit(size[0]), Integer.lowestOneBit(size[1])));
    }

    @Test
    void theAtlasKeepsItsLevels() {
        for (int mip = 1; mip <= 4; mip++) {
            for (int w = 1; w <= 300; w++) {
                for (int h : new int[] {1, 2, 7, 16, 18, 100, 250, 512}) {
                    int[] size = EvenSprites.size(w, h, 1 << mip);
                    assertTrue(levels(size) >= mip && size[0] >= w && size[1] >= h, w + "x" + h + " at " + mip);
                    assertTrue(size[0] <= 512 && size[1] <= 512, w + "x" + h + " became " + size[0] + "x" + size[1]);
                }
            }
        }
        assertArrayEquals(new int[] {16, 16}, EvenSprites.size(1, 1, 16));
        assertArrayEquals(new int[] {16, 16}, EvenSprites.size(2, 2, 16));
        assertArrayEquals(new int[] {144, 144}, EvenSprites.size(18, 18, 16));
        assertArrayEquals(new int[] {256, 256}, EvenSprites.size(250, 250, 16));
        assertArrayEquals(new int[] {32, 16}, EvenSprites.size(32, 16, 16));
    }

    /** By the factor the sprite grew, every coordinate answers the pixel it answered in the sprite's own size. */
    @Test
    void aCoordinateShowsTheSamePixel() {
        for (int own : new int[] {1, 2, 3, 8, 18, 24}) {
            int to = EvenSprites.size(own, own, 16)[0];
            assertEquals(0, to % own);
            for (int i = 0; i < to * 4; i++) {
                double u = (i + 0.5) / (to * 4);
                assertEquals((int) (u * own), EvenSprites.source((int) (u * to), own, to), own + " at " + u);
            }
        }
        // no whole factor: at most one pixel beside it, in order, from the first to the last
        int before = 0;
        for (int x = 0; x < 256; x++) {
            int at = EvenSprites.source(x, 250, 256);
            assertTrue(at >= before && at - before <= 1);
            before = at;
        }
        assertEquals(0, EvenSprites.source(0, 250, 256));
        assertEquals(249, before);
    }

    @Test
    void aFrameIsRepeatedPixelByPixel() {
        assertArrayEquals(new int[] {1, 1, 2, 2, 1, 1, 2, 2, 3, 3, 4, 4, 3, 3, 4, 4}, EvenSprites.resized(new int[] {1, 2, 3, 4}, 2, 2, 4, 4));
    }

    /** Two frames of 2x2, one below the other, in an atlas with four smaller versions; a sprite that fits and one of another mod stay. */
    @Test
    void theSpriteIsReplacedInItsPlace() throws ReflectiveOperationException {
        HoledSpritesTest.bootstrap();
        SpriteContents small = sprite("small", 2, 2, 2), whole = sprite("whole", 16, 16, 1), other = sprite("other", 2, 2, 1);
        List<SpriteContents> in = List.of(small, whole, other);
        List<SpriteContents> out = EvenSprites.fitting(in, 4, name -> !name.getPath().equals("other"));
        assertSame(whole, out.get(1));
        assertSame(other, out.get(2));
        SpriteContents large = out.get(0);
        assertEquals("minecraft:small 16x16 of 16x32", large.name() + " " + large.width() + "x" + large.height() + " of "
                + large.getOriginalImage().getWidth() + "x" + large.getOriginalImage().getHeight());
        assertEquals(0xFF000001, large.getOriginalImage().getPixelABGR(15, 0));
        assertEquals(0xFF000006, large.getOriginalImage().getPixelABGR(0, 31), "second frame, second row");
        assertSame(in, EvenSprites.fitting(in, 0, name -> true), "without smaller versions nothing changes");
    }

    /** Pixel {@code n} (row by row) has the colour {@code n}. */
    private static SpriteContents sprite(String name, int w, int h, int frames) {
        NativeImage image = new NativeImage(w, h * frames, false);
        for (int i = 0; i < w * h * frames; i++) image.setPixelABGR(i % w, i / w, 0xFF000000 | i);
        return new SpriteContents(Identifier.withDefaultNamespace(name), new FrameSize(w, h), image, ResourceMetadata.EMPTY);
    }
}
