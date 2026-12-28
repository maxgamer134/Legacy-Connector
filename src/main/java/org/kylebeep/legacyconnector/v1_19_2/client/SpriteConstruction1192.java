package org.kylebeep.legacyconnector.v1_19_2.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.Identifier;
import org.kylebeep.legacyconnector.v1_16_5.client.SpriteInfo1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySpriteInfo1192;

/**
 * What {@code TextureAtlasSprite}'s constructor was handed up to 1.19.2 ({@code atlas, info, mipLevel, atlasWidth, atlasHeight, x, y, image}), read back
 * from what 1.19.3's is ({@code atlasLocation, contents, atlasWidth, atlasHeight, x, y}): the arguments of a mod's hook in it ({@code M} rows of
 * {@code mixin-targets.tsv}). A mod keeps them to build another sprite of the same texture.
 */
public final class SpriteConstruction1192 {
    private SpriteConstruction1192() {}

    /** The atlas of that location; null while it is loaded for the first time, before the game knows it. */
    public static TextureAtlas atlas(Identifier location) {
        Minecraft game = Minecraft.getInstance();
        if (game == null || game.getTextureManager() == null) return null;
        return game.getTextureManager().getTexture(location, null) instanceof TextureAtlas atlas ? atlas : null;
    }

    public static LegacySpriteInfo1192 info(SpriteContents contents) {
        return new LegacySpriteInfo1192(contents.name(), contents.width(), contents.height(), animation(contents));
    }

    /** The same for a mod of 1.16.5 or 1.17.1. */
    public static SpriteInfo1165 info1165(SpriteContents contents) {
        return new SpriteInfo1165(contents.name(), contents.width(), contents.height(), animation(contents));
    }

    private static AnimationMetadataSection animation(SpriteContents contents) {
        return contents.metadata().getSection(AnimationMetadataSection.SERIALIZER).orElse(AnimationMetadataSection.EMPTY);
    }

    /** The mip levels the atlas makes: the video setting's. The contents get theirs only after the sprites are built, so they do not say yet. */
    public static int mipLevel(SpriteContents contents) {
        if (contents.byMipLevel.length > 1) return contents.byMipLevel.length - 1;
        Minecraft game = Minecraft.getInstance();
        return game == null || game.options == null ? 0 : game.options.mipmapLevels().get();
    }

    public static NativeImage image(SpriteContents contents) {
        return contents.getOriginalImage();
    }
}
