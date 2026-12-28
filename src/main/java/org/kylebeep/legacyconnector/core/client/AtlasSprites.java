package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Arrays;
import java.util.Collection;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * Which sprite of the block atlas a texture coordinate lies in. Legacy renderers hand over atlas coordinates without saying whose they are,
 * while the modern pipeline asks each quad for its sprite (Sodium picks the layer of a face and the animated textures to update by it).
 *
 * <p>The atlas is cut into a grid of cells holding the sprites that touch them, built once per stitch, so a lookup while a chunk is meshed
 * does not walk the atlas.</p>
 */
public final class AtlasSprites {
    private static final int CELLS = 256;
    private static volatile Index blocks;

    private AtlasSprites() {}

    /** The block atlas was stitched again: its sprites have moved. */
    static void invalidate() {
        blocks = null;
    }

    /** The block atlas sprite at a coordinate (use the centre of a quad: an edge belongs to two sprites); null when there is none. */
    public static TextureAtlasSprite blockSpriteAt(float u, float v) {
        TextureAtlas atlas = StitchedAtlases.blocks();
        if (atlas == null) return null;
        Index index = blocks;
        if (index == null || index.atlas != atlas) {
            index = new Index(atlas, atlas.texturesByName.values());
            blocks = index;
        }
        return index.at(u, v);
    }

    /** Whether every pixel of the sprite is fully opaque (false when its pixels cannot be read). */
    public static boolean opaque(TextureAtlasSprite sprite) {
        if (sprite == null) return false;
        SpriteContents contents = sprite.contents();
        synchronized (OPAQUE) {
            return OPAQUE.computeIfAbsent(contents, AtlasSprites::scan);
        }
    }

    /** Weak keys: the sprites of an earlier stitch are not kept (a SpriteContents is equal only to itself). */
    private static final Map<SpriteContents, Boolean> OPAQUE = new WeakHashMap<>();

    private static boolean scan(SpriteContents contents) {
        try {
            NativeImage image = contents.getOriginalImage();
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    if ((image.getPixelABGR(x, y) >>> 24) != 255) return false;
                }
            }
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** The sprites of one stitch by the grid cells they touch. */
    static final class Index {
        final TextureAtlas atlas;
        private final TextureAtlasSprite[][] cells = new TextureAtlasSprite[CELLS * CELLS][];

        Index(TextureAtlas atlas, Collection<TextureAtlasSprite> sprites) {
            this.atlas = atlas;
            for (TextureAtlasSprite s : sprites) {
                int u1 = cell(s.getU1()), v1 = cell(s.getV1());
                for (int v = cell(s.getV0()); v <= v1; v++) {
                    for (int u = cell(s.getU0()); u <= u1; u++) {
                        TextureAtlasSprite[] old = cells[v * CELLS + u];
                        TextureAtlasSprite[] now = old == null ? new TextureAtlasSprite[1] : Arrays.copyOf(old, old.length + 1);
                        now[now.length - 1] = s;
                        cells[v * CELLS + u] = now;
                    }
                }
            }
        }

        TextureAtlasSprite at(float u, float v) {
            if (!(u >= 0 && u <= 1 && v >= 0 && v <= 1)) return null;
            TextureAtlasSprite[] here = cells[cell(v) * CELLS + cell(u)];
            if (here == null) return null;
            TextureAtlasSprite edge = null;
            for (TextureAtlasSprite s : here) {
                // a point on a border shows the texel after it (a face drawn from the corner of its icon)
                if (u >= s.getU0() && u < s.getU1() && v >= s.getV0() && v < s.getV1()) return s;
                if (edge == null && u >= s.getU0() && u <= s.getU1() && v >= s.getV0() && v <= s.getV1()) edge = s;
            }
            return edge;
        }

        private static int cell(float c) {
            return Math.max(0, Math.min(CELLS - 1, (int) (c * CELLS)));
        }
    }
}
