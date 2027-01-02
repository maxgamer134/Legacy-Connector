package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A map over a folder of its own reads that folder's files and stitches them into its own texture: a circuit editor's component pictures (#138). */
class OwnAtlas1122Test {
    private static final class Files implements IResourceManager {
        final List<String> read = new ArrayList<>();

        @Override
        public java.util.Set<String> getResourceDomains() {
            return java.util.Set.of("testmod");
        }

        @Override
        public IResource getResource(ResourceLocation location) throws IOException {
            read.add(location.toString());
            if (location.getPath().endsWith("absent.png")) throw new FileNotFoundException(location.toString());
            var out = new ByteArrayOutputStream();
            int height = location.getPath().endsWith("tall.png") ? 32 : 16;
            javax.imageio.ImageIO.write(new BufferedImage(16, height, BufferedImage.TYPE_INT_ARGB), "png", out);
            byte[] png = out.toByteArray();
            return new IResource() {
                @Override
                public ResourceLocation getResourceLocation() {
                    return location;
                }

                @Override
                public java.io.InputStream getInputStream() {
                    return new ByteArrayInputStream(png);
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
                public void close() {
                }
            };
        }

        @Override
        public List<IResource> getAllResources(ResourceLocation location) throws IOException {
            return List.of(getResource(location));
        }
    }

    @Test
    void aMapOverItsOwnFolderStitchesThatFoldersFiles() throws Exception {
        GameForTests.boot();
        var files = new Files();
        var sprites = new TextureAtlasSprite[3];
        var map = new TextureMap("textures/gates", m -> {
            sprites[0] = m.registerSprite(new ResourceLocation("testmod", "and"));
            sprites[1] = m.registerSprite(new ResourceLocation("testmod", "tall"));
            sprites[2] = m.registerSprite(new ResourceLocation("testmod", "absent"));
        });
        map.loadTexture(files);

        assertEquals(true, files.read.contains("testmod:textures/gates/and.png"), files.read.toString());
        assertSame(sprites[0], map.getAtlasSprite("testmod:and"));
        assertEquals(16, sprites[0].getIconWidth());
        assertEquals(32, sprites[1].getIconHeight(), "a tall picture without an animation file is one sprite");
        assertNotEquals(sprites[0].getMinU() + "/" + sprites[0].getMinV(), sprites[1].getMinU() + "/" + sprites[1].getMinV(), "each has its own place");
        assertEquals(16, sprites[2].getIconWidth(), "an unreadable one shows the missing picture");
        assertSame(map.getMissingSprite(), map.getAtlasSprite("testmod:never_registered"));
        assertNotSame(sprites[0], map.getMissingSprite());
    }

    @Test
    void aMapOverTexturesItselfStaysTheBlockAtlas() {
        assertEquals(false, new TextureMap("textures").mcc$own());
        assertEquals(true, new TextureMap("textures/gates").mcc$own());
    }
}
