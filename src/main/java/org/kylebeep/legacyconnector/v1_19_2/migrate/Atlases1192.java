package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Set;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;

/**
 * A 1.19.2 mod's own texture atlas: up to 1.19.2 a mod could stitch its sprites itself ({@code prepareToStitch} of its atlas class, its own
 * {@code Stitcher}, {@code registerSprite(info)}, {@code gatherSprites(loader)}, {@code MissingTextureAtlasSprite.info()}/{@code newInstance(...)},
 * {@code new Preparations(...)}, {@code reload(preparations)}). 1.19.3 moved that into {@code SpriteLoader}. The members here are the 1.19.2 steps on
 * the current stitcher, with {@link LegacySpriteInfo1192} as its entry; the sprites, preparations and upload are the 1.16 bridge's
 * ({@code Atlases1165}), which had the same steps.
 */
public final class Atlases1192 {
    private Atlases1192() {}

    /** {@code Stitcher.registerSprite(info)}: the info is the stitcher's entry. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void registerSprite(Stitcher stitcher, LegacySpriteInfo1192 info) {
        stitcher.registerSprite(info);
    }

    /** {@code Stitcher.gatherSprites(loader)}: each placed info with the size the stitcher reached and its place. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void gatherSprites(Stitcher stitcher, LegacyStitcherLoader1192 loader) {
        int width = stitcher.getWidth();
        int height = stitcher.getHeight();
        stitcher.gatherSprites((entry, x, y) -> loader.load((LegacySpriteInfo1192) entry, width, height, x, y));
    }

    /** One info for the missing sprite (mods compare it by identity, as 1.19.2's was a constant). */
    private static final LegacySpriteInfo1192 MISSING_INFO = new LegacySpriteInfo1192(MissingTextureAtlasSprite.getLocation(), 16, 16, null);

    /** {@code MissingTextureAtlasSprite.info()}. */
    public static LegacySpriteInfo1192 missingInfo() {
        return MISSING_INFO;
    }

    /** Forge 43's {@code ForgeHooksClient.onTextureStitchedPre(atlas, sprites)}: the stitch event for the mod's atlas. */
    public static void stitchPre(TextureAtlas atlas, Set<Identifier> sprites) {
        org.kylebeep.legacyconnector.v1_18_2.client.Client1182.postStitchPre(atlas, sprites);
    }
}
