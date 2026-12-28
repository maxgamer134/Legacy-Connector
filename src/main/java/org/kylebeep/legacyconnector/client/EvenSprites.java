package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_20_1.ForgeSpriteLoaders1201;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Sprites of old mods whose size does not divide into the atlas's smaller versions (mip levels). The game gives the whole atlas only as many levels as
 * its worst sprite allows: one picture of 1x1, 2x2 or 18x18 pixels took them from every block, so all distant terrain flickered. 1.4.7 had no such levels
 * at all, and its sheets, cut into tiles, hold many such pictures. They are stitched larger, with their pixels repeated, as a resource pack of a higher
 * resolution would hold them: a coordinate within the sprite shows the same pixel as before.
 */
public final class EvenSprites {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Render");
    /** Up to this size a sprite grows by a whole factor; a larger one goes to the next fitting size (250 to 256), where an uneven pixel is not seen. */
    private static final int WHOLE_FACTOR = 256;

    private EvenSprites() {}

    /** The sprites to stitch with {@code mipLevel} smaller versions. A sprite that is replaced is closed. */
    public static List<SpriteContents> fitting(List<SpriteContents> contents, int mipLevel) {
        return fitting(contents, mipLevel, HoledSprites::ofLegacyBlocks);
    }

    static List<SpriteContents> fitting(List<SpriteContents> contents, int mipLevel, Predicate<Identifier> wanted) {
        if (mipLevel <= 0) return contents;
        int step = 1 << mipLevel;
        long start = System.nanoTime();
        List<SpriteContents> out = null;
        int grown = 0;
        for (int i = 0; i < contents.size(); i++) {
            SpriteContents sprite = contents.get(i);
            int w = sprite.width(), h = sprite.height();
            if (w % step == 0 && h % step == 0 || w <= 0 || h <= 0) continue;
            // a subclass or a mod's sprite loader draws the sprite itself, in the size it knows
            if (sprite.getClass() != SpriteContents.class || !wanted.test(sprite.name()) || ForgeSpriteLoaders1201.hasLoader(sprite)) continue;
            try {
                SpriteContents larger = grow(sprite, step);
                if (out == null) out = new ArrayList<>(contents);
                out.set(i, larger);
                sprite.close();
                grown++;
            } catch (RuntimeException e) {
                LOG.warn("The sprite {} ({}x{}) keeps its size: {}", sprite.name(), w, h, e.toString());
            }
        }
        if (grown > 0) LOG.info("{} textures of old mods with a size that is no multiple of {} are stitched larger, so the atlas keeps its {} mip levels, in {} ms", grown, step,
                mipLevel, (System.nanoTime() - start) / 1_000_000L);
        return out == null ? contents : out;
    }

    private static SpriteContents grow(SpriteContents sprite, int step) {
        NativeImage image = sprite.getOriginalImage();
        int w = sprite.width(), h = sprite.height();
        int[] size = size(w, h, step);
        int columns = image.getWidth() / w, rows = image.getHeight() / h;
        NativeImage out = new NativeImage(columns * size[0], rows * size[1], false);
        try {
            for (int y = 0; y < out.getHeight(); y++) {
                int fromY = y / size[1] * h + source(y % size[1], h, size[1]);
                for (int x = 0; x < out.getWidth(); x++) {
                    out.setPixelRGBA(x, y, image.getPixelRGBA(x / size[0] * w + source(x % size[0], w, size[0]), fromY));
                }
            }
            return new SpriteContents(sprite.name(), new FrameSize(size[0], size[1]), out, sprite.metadata());
        } catch (RuntimeException e) {
            out.close();
            throw e;
        }
    }

    /** The size (a multiple of {@code step}, a power of two) a frame of {@code w} x {@code h} is stitched in. */
    static int[] size(int w, int h, int step) {
        int factor = Math.max(1, step / Math.min(Integer.lowestOneBit(w), Integer.lowestOneBit(h)));
        if ((long) Math.max(w, h) * factor <= WHOLE_FACTOR) return new int[] {w * factor, h * factor};
        return new int[] {(w + step - 1) / step * step, (h + step - 1) / step * step};
    }

    /** The pixel of a row of {@code from} that lies at the middle of pixel {@code at} of the same row drawn with {@code to} pixels. */
    static int source(int at, int from, int to) {
        return (int) ((2L * at + 1) * from / (2L * to));
    }

    /** A frame's pixels (rows of {@code w}) in the size the atlas holds its sprite in; the array itself when that is its own size. */
    public static int[] resized(int[] pixels, int w, int h, int toW, int toH) {
        if (w == toW && h == toH) return pixels;
        int[] out = new int[toW * toH];
        for (int y = 0; y < toH; y++) {
            int row = source(y, h, toH) * w;
            for (int x = 0; x < toW; x++) out[y * toW + x] = pixels[row + source(x, w, toW)];
        }
        return out;
    }
}
