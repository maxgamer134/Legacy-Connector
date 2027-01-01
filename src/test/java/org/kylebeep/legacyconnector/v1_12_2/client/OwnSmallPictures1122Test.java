package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.NativeImage;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.client.SmallPictures;

/** A sprite class that makes its smaller pictures itself: the atlas shows those far away, and not the ones the game would make. */
class OwnSmallPictures1122Test {
    public static class Painted extends TextureAtlasSprite {
        int asked = -1;

        public Painted() {
            super("smalltest:blocks/painted");
        }

        @Override
        public void generateMipmaps(int level) {
            asked = level;
            int[][] all = new int[level + 1][];
            all[0] = framesTextureData.get(0)[0];
            for (int i = 1; i <= level; i++) {
                all[i] = new int[(width >> i) * (height >> i)];
                java.util.Arrays.fill(all[i], 0xFF102030 + i);
            }
            framesTextureData.set(0, all);
        }
    }

    private static final IResourceManager FILES = new IResourceManager() {
        @Override
        public Set<String> getResourceDomains() {
            return Set.of("smalltest");
        }

        @Override
        public IResource getResource(ResourceLocation location) {
            return new IResource() {
                @Override
                public ResourceLocation getResourceLocation() {
                    return location;
                }

                @Override
                public InputStream getInputStream() {
                    try {
                        var image = new BufferedImage(8, 8, BufferedImage.TYPE_INT_ARGB);
                        for (int i = 0; i < 64; i++) image.setRGB(i % 8, i / 8, 0xFFFFFFFF);
                        var out = new ByteArrayOutputStream();
                        javax.imageio.ImageIO.write(image, "png", out);
                        return new ByteArrayInputStream(out.toByteArray());
                    } catch (java.io.IOException e) {
                        throw new AssertionError(e);
                    }
                }

                @Override
                public boolean hasMetadata() {
                    return false;
                }

                @Override
                public String getResourcePackName() {
                    return "test";
                }

                @Override
                public void close() {}
            };
        }

        @Override
        public List<IResource> getAllResources(ResourceLocation location) {
            return List.of(getResource(location));
        }
    };

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @AfterEach
    void forget() {
        SmallPictures.clear();
    }

    @Test
    void theClassIsAskedAndItsPicturesAreShown() {
        var sprite = new Painted();
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        CustomSprites1122.ownPicture(FILES, sprite, 4, out);
        assertEquals(3, sprite.asked, "no more levels than 8 points can be halved");
        assertTrue(out.isEmpty(), "the large picture is the file's");
        var name = Sprites1122.modernName("smalltest:blocks/painted");
        NativeImage[] levels = {new NativeImage(8, 8, true), new NativeImage(4, 4, true), new NativeImage(2, 2, true)};
        try {
            SmallPictures.apply(name, levels);
            assertEquals(0, levels[0].getPixelRGBA(3, 3), "the large one stays");
            assertEquals(0xFF312010, levels[1].getPixelRGBA(3, 3), "red and blue as the graphics card has them");
            assertEquals(0xFF322010, levels[2].getPixelRGBA(1, 0));
            SmallPictures.clear();
            levels[1].setPixelRGBA(0, 0, 5);
            SmallPictures.apply(name, levels);
            assertEquals(5, levels[1].getPixelRGBA(0, 0));
        } finally {
            for (var level : levels) level.close();
        }
    }
}
