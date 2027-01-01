package org.kylebeep.legacyconnector.v1_6_4.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import legacyconnector.v1_6_4.net.minecraft.client.renderer.texture.Texture;
import legacyconnector.v1_6_4.net.minecraft.client.texturepacks.ITexturePack;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import org.junit.jupiter.api.Test;

/** Forge 1.5.2's TextureManager.createNewTexture asked every sprite's loadTexture first (CodeChickenCore's TextureSpecial and Immibis Core's TextureFX add their own frames). */
class Sprites152Test {
    private static final int RED = 0xFFFF0000, BLUE = 0x800000FF;

    static class Sheet extends TextureAtlasSprite {
        final boolean answer;
        final Texture[] frames;
        String file;
        BufferedImage image;

        Sheet(boolean answer, Texture... frames) {
            super("somemod:machine");
            this.answer = answer;
            this.frames = frames;
        }

        public boolean loadTexture(TextureManager manager, ITexturePack pack, String name, String file, BufferedImage image, ArrayList list) {
            this.file = name + " " + file;
            this.image = image;
            for (Texture t : frames) list.add(t);
            return answer;
        }
    }

    static final class Child extends Sheet {
        Child(Texture... frames) {
            super(true, frames);
        }
    }

    static final class Plain extends TextureAtlasSprite {
        Plain() {
            super("somemod:plain");
        }
    }

    private static Texture texture(int width, int height, int argb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < width; x++) for (int y = 0; y < height; y++) image.setRGB(x, y, argb);
        return new Texture("t", 2, width, height, 10496, 6408, 9728, 9728, image);
    }

    private static ITexturePack pack(String only) {
        return new ITexturePack() {
            @Override
            public InputStream getResourceAsStream(String path) {
                if (!path.equals(only)) return null;
                var out = new ByteArrayOutputStream();
                try {
                    javax.imageio.ImageIO.write(new BufferedImage(4, 2, BufferedImage.TYPE_INT_ARGB), "png", out);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
                return new ByteArrayInputStream(out.toByteArray());
            }

            @Override
            public String getTexturePackFileName() {
                return "test";
            }

            @Override
            public String getFirstDescriptionLine() {
                return "";
            }

            @Override
            public String getSecondDescriptionLine() {
                return "";
            }
        };
    }

    private static boolean load(TextureAtlasSprite sprite, String only) {
        return Sprites152.load(sprite, "somemod:machine", "blocks", null, pack(only));
    }

    @Test
    void theFramesASpriteMakesAreItsPicture() {
        var sprite = new Child(texture(8, 8, RED), texture(8, 8, BLUE));
        assertTrue(Sprites152.loadsItself(sprite), "inherited from the mod's own base class");
        assertTrue(load(sprite, null));
        assertEquals(2, sprite.getFrameCount());
        assertEquals(8, sprite.getIconWidth0());
        assertEquals(8, sprite.getIconHeight0());
        assertEquals(RED, sprite.getFrameTextureData(0)[0][0]);
        assertEquals(BLUE, sprite.getFrameTextureData(1)[0][63]);
        assertNull(sprite.image, "no such file");
    }

    @Test
    void theSpriteGetsItsFileAsTheStitcherReadIt() {
        var sprite = new Sheet(false);
        assertFalse(load(sprite, "/mods/somemod/textures/blocks/machine.png"), "the file is used as usual");
        assertEquals("somemod:machine mods/somemod/textures/blocks/machine.png", sprite.file);
        assertEquals(4, sprite.image.getWidth());
        assertEquals("textures/items/apple.png", Sprites152.file("apple", "items"));
    }

    @Test
    void aSpriteThatOnlyHoldsAPlaceHasNoPicture() {
        var sprite = new Sheet(true);
        assertTrue(load(sprite, null));
        assertEquals(0, sprite.getFrameCount());
    }

    @Test
    void aSpriteWithoutALoaderIsLeftAlone() {
        assertFalse(Sprites152.loadsItself(new Plain()));
        assertFalse(load(new Plain(), null));
    }
}
