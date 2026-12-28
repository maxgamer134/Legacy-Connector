package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import com.mojang.blaze3d.platform.NativeImage;
import legacyconnector.v1_20_1.net.minecraftforge.client.textures.ITextureAtlasSpriteLoader;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAtlasSprite1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacySpriteInfo1192;

/** A Forge 1.19.2 sprite loader building its own sprite class, whose upload makes the texture (XyCraft's procedural clouds, cut down). */
class ForgeSpriteLoader1192Test {
    /** The mod's sprite: fills its image in upload, as 1.19.2 called it when the atlas was stitched. */
    static final class Painted extends LegacyAtlasSprite1192 {
        Painted(TextureAtlas atlas, LegacySpriteInfo1192 info, int mip, int w, int h, int x, int y, NativeImage image) {
            super(atlas, info, mip, w, h, x, y, image);
        }

        @Override
        protected void upload(int x, int y, NativeImage[] images) {
            images[0].fillRect(0, 0, images[0].getWidth(), images[0].getHeight(), 0xFF00FF00);
            super.upload(x, y, images);
        }
    }

    static final class Loader1192 implements ITextureAtlasSpriteLoader {
        LegacySpriteInfo1192 seen;

        @Override
        public SpriteContents loadContents(Identifier name, Resource resource, FrameSize frameSize, NativeImage image,
                AnimationMetadataSection animationMeta, legacyconnector.v1_20_1.net.minecraftforge.client.textures.ForgeTextureMetadata forgeMetaData) {
            throw new AssertionError("a 1.19.2 loader is asked through load");
        }

        @Override
        public TextureAtlasSprite load(TextureAtlas atlas, ResourceManager resourceManager, LegacySpriteInfo1192 info, Resource resource, int atlasWidth,
                int atlasHeight, int spriteX, int spriteY, int mipmapLevel, NativeImage image) {
            seen = info;
            return new Painted(atlas, info, mipmapLevel, atlasWidth, atlasHeight, spriteX, spriteY, image);
        }
    }

    @Test
    void the1192SpriteWritesTheImageAtEachUpload() {
        Identifier id = Identifier.fromNamespaceAndPath("lctest", "fx/cloud");
        try (NativeImage image = new NativeImage(4, 4, true)) {
            Loader1192 loader = new Loader1192();
            LegacyAtlasSprite1192 sprite = ForgeSpriteLoaders1201.loadWith1192(loader, id, null, null, new FrameSize(4, 4), image,
                    AnimationMetadataSection.EMPTY);
            assertInstanceOf(Painted.class, sprite);
            assertEquals(id, loader.seen.name());
            assertEquals(4, loader.seen.width());
            assertEquals(0, image.getPixelRGBA(3, 3), "nothing is written before the first upload, as in 1.19.2");
            sprite.uploadImages(0, 0, new NativeImage[] {image});
            assertEquals(0xFF00FF00, image.getPixelRGBA(3, 3), "its upload wrote the image the atlas uploads");
        }
    }
}
