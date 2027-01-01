package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;

/**
 * The smaller pictures (mipmaps) an old sprite class made itself ({@code TextureAtlasSprite.generateMipmaps}): the modern atlas makes its own of every
 * sprite and takes these in their place.
 */
public final class SmallPictures {
    private SmallPictures() {}

    /** The size of the whole picture and the pixels (ARGB) of each level, the first entry unused. */
    private record Made(int width, int height, int[][] levels) {}

    private static final Map<ResourceLocation, Made> MADE = new ConcurrentHashMap<>();

    /** The sprites of the block atlas are registered anew. */
    public static void clear() {
        MADE.clear();
    }

    public static void keep(ResourceLocation sprite, int width, int height, int[][] levels) {
        if (levels.length > 1) MADE.put(sprite, new Made(width, height, levels));
        else MADE.remove(sprite);
    }

    /** After the game made the levels of a sprite: the class' own go over them, where it has the sprite in the size it was asked for. */
    public static void apply(ResourceLocation sprite, NativeImage[] levels) {
        Made made = MADE.isEmpty() ? null : MADE.get(sprite);
        if (made == null || levels.length == 0 || levels[0].getWidth() != made.width || levels[0].getHeight() != made.height) return;
        for (int level = 1; level < levels.length && level < made.levels.length; level++) {
            int[] pixels = made.levels[level];
            NativeImage image = levels[level];
            int w = image.getWidth(), h = image.getHeight();
            if (pixels == null || pixels.length != w * h) continue;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = pixels[y * w + x];
                    image.setPixelRGBA(x, y, argb & 0xFF00FF00 | argb >> 16 & 255 | (argb & 255) << 16);
                }
            }
        }
    }
}
