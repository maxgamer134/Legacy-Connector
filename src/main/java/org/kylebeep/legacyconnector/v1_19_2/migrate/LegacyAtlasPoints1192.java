package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.texture.Stitcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

/**
 * The two points of Minecraft 1.19.2's atlas loading that {@code TextureAtlasLegacy1192Mixin} puts back on {@code TextureAtlas}, for legacy mixins into
 * them: the per-texture step that read a texture's size and animation into a {@code TextureAtlasSprite.Info} ({@code lambda$getBasicSpriteInfos$2}),
 * and {@code getLoadedSprites}, whose result list was the atlas's sprites. 1.19.3 moved both into {@code SpriteLoader}, which calls them through this
 * interface when a legacy mixin applied to the atlas.
 */
public interface LegacyAtlasPoints1192 {
    /**
     * The 1.19.2 info of one texture the atlas reads (its frame size, as legacy mixins may have changed it), or null when 1.19.2 skipped the texture.
     * {@code resourceManager} is the one the atlas loads from (legacy mixins read the texture's other metadata through it).
     */
    @Nullable
    LegacySpriteInfo1192 legacyconnector$spriteInfo(Identifier name, Resource resource, @Nullable ResourceManager resourceManager);

    /** The stitched sprites as {@code getLoadedSprites} answers them: legacy mixins may have replaced some in the list. */
    List<TextureAtlasSprite> legacyconnector$loadedSprites(List<TextureAtlasSprite> stitched, Stitcher<?> stitcher, int width, int height, int mipLevel);

    /**
     * The entries the atlas stitches: a texture for which a 1.16 mixin queued other infos than the texture's own in 1.16's per-texture step (a mod's
     * texture type cut into pieces, each its own sprite) is stitched as those infos, as 1.16's stitcher took the queue.
     */
    default List<net.minecraft.client.renderer.texture.SpriteContents> legacyconnector$entries(List<net.minecraft.client.renderer.texture.SpriteContents> contents) {
        return contents;
    }
}
