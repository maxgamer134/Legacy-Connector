package legacyconnector.v1_20_1.net.minecraftforge.client.textures;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

/**
 * Forge 1.20.1's custom sprite loader, named by a texture's {@code .mcmeta} ({@code "forge": {"loader": "modid:name"}}) and registered with
 * {@code RegisterTextureAtlasSpriteLoadersEvent}. NeoForge 1.21.1 has no such loader; the layer reads the section while the atlas loads its sprites and
 * calls {@link #loadContents} for those textures, then {@link #makeSprite} for the contents it returned ({@code ForgeSpriteLoaders1201}).
 */
public interface ITextureAtlasSpriteLoader {
    SpriteContents loadContents(ResourceLocation name, Resource resource, FrameSize frameSize, NativeImage image, AnimationMetadataSection animationMeta,
            ForgeTextureMetadata forgeMetaData);

    default TextureAtlasSprite makeSprite(ResourceLocation atlasName, SpriteContents contents, int atlasWidth, int atlasHeight, int spriteX, int spriteY,
            int mipmapLevel) {
        return new TextureAtlasSprite(atlasName, contents, atlasWidth, atlasHeight, spriteX, spriteY) {};
    }
}
