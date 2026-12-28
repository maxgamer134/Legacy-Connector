package legacyconnector.v1_20_1.net.minecraftforge.client.textures;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySpriteInfo1192;

/**
 * Forge 1.20.1's custom sprite loader, named by a texture's {@code .mcmeta} ({@code "forge": {"loader": "modid:name"}}) and registered with
 * {@code RegisterTextureAtlasSpriteLoadersEvent}. NeoForge 1.21.1 has no such loader; the layer reads the section while the atlas loads its sprites and
 * calls {@link #loadContents} for those textures, then {@link #makeSprite} for the contents it returned ({@code ForgeSpriteLoaders1201}).
 */
public interface ITextureAtlasSpriteLoader {
    SpriteContents loadContents(Identifier name, Resource resource, FrameSize frameSize, NativeImage image, AnimationMetadataSection animationMeta,
            ForgeTextureMetadata forgeMetaData);

    /**
     * Forge 1.19.2's loader method (until 1.19.3, when sprite contents were split from sprites): it built the sprite itself, a class of the mod with
     * 1.19.2's sprite constructor ({@code LegacyAtlasSprite1192} here). A 1.20.1 loader does not override it; the layer asks it first.
     */
    default TextureAtlasSprite load(TextureAtlas atlas, ResourceManager resourceManager, LegacySpriteInfo1192 info, Resource resource, int atlasWidth,
            int atlasHeight, int spriteX, int spriteY, int mipmapLevel, NativeImage image) {
        return null;
    }

    /**
     * Forge 36's loader method (1.16.5): it built the placed sprite itself, a class of the mod with 1.16's sprite constructor, from the 1.16 info, the
     * atlas size and the sprite's place. A loader of a later Forge does not override it; the layer asks it first, once the atlas is stitched.
     */
    default TextureAtlasSprite load(TextureAtlas atlas, ResourceManager resourceManager, org.kylebeep.legacyconnector.v1_16_5.client.SpriteInfo1165 info,
            Resource resource, int atlasWidth, int atlasHeight, int spriteX, int spriteY, int mipmapLevel, NativeImage image) {
        return null;
    }

    default TextureAtlasSprite makeSprite(Identifier atlasName, SpriteContents contents, int atlasWidth, int atlasHeight, int spriteX, int spriteY,
            int mipmapLevel) {
        return new TextureAtlasSprite(atlasName, contents, atlasWidth, atlasHeight, spriteX, spriteY) {};
    }
}
