package legacyconnector.v1_12_2.net.minecraft.client.renderer.texture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResource;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A texture map a mod makes for itself: its populator names the sprites, and they come onto one sheet of their own, as 1.12.2 stitched them. */
class OwnSheet1122Test {
    /** Files of one colour each. */
    public static final class Files implements IResourceManager {
        final Map<String, byte[]> files = new HashMap<>();

        public Files picture(String path, int width, int height, int argb) throws Exception {
            var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, argb);
            var out = new ByteArrayOutputStream();
            javax.imageio.ImageIO.write(image, "png", out);
            files.put(path, out.toByteArray());
            return this;
        }

        @Override
        public Set<String> getResourceDomains() {
            return Set.of("sheettest");
        }

        @Override
        public IResource getResource(ResourceLocation location) throws FileNotFoundException {
            byte[] file = files.get(location.toString());
            if (file == null) throw new FileNotFoundException(location.toString());
            return new IResource() {
                @Override
                public ResourceLocation getResourceLocation() {
                    return location;
                }

                @Override
                public InputStream getInputStream() {
                    return new ByteArrayInputStream(file);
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
        public List<IResource> getAllResources(ResourceLocation location) throws FileNotFoundException {
            return List.of(getResource(location));
        }
    }

    /** The sheet, without a graphics card. */
    private static final class Sheet extends TextureMap {
        int width, height;
        final List<TextureAtlasSprite> placed = new ArrayList<>();

        Sheet(ITextureMapPopulator populator) {
            super("textures", populator);
        }

        @Override
        public int mcc$largestSheet() {
            return 1024;
        }

        @Override
        public void mcc$sheet(int width, int height) {
            this.width = width;
            this.height = height;
        }

        @Override
        public void mcc$place(TextureAtlasSprite sprite) {
            placed.add(sprite);
        }
    }

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theSpritesLieOnTheSheetEachInItsPlace() throws Exception {
        var made = new TextureAtlasSprite[3];
        var map = new Sheet(m -> {
            made[0] = m.registerSprite(new ResourceLocation("sheettest", "own/red"));
            made[1] = m.registerSprite(new ResourceLocation("sheettest", "own/blue"));
            made[2] = m.registerSprite(new ResourceLocation("sheettest", "own/absent"));
        });
        map.loadTexture(new Files().picture("sheettest:textures/own/red.png", 16, 16, 0xFFFF0000).picture("sheettest:textures/own/blue.png", 32, 32, 0xFF0000FF));
        assertSame(made[0], map.getAtlasSprite("sheettest:own/red"));
        assertEquals(3, map.placed.size(), "both, and the missing picture");
        assertEquals(0xFFFF0000, made[0].getFrameTextureData(0)[0][0]);
        assertEquals(32, made[1].getIconWidth());
        float inset = 0.01F / map.width; // 1.12.2's initSprite stays this far inside the picture on every side
        assertEquals(32.0F / map.width - 2.0F * inset, made[1].getMaxU() - made[1].getMinU(), 1.0E-6F);
        assertEquals((float) made[0].getOriginX() / map.width + inset, made[0].getMinU(), 1.0E-6F);
        boolean apart = made[0].getMaxU() <= made[1].getMinU() || made[1].getMaxU() <= made[0].getMinU() || made[0].getMaxV() <= made[1].getMinV() || made[1].getMaxV() <= made[0].getMinV();
        assertTrue(apart);
        assertEquals(map.getMissingSprite().getMinU(), made[2].getMinU(), "one without a file looks like the missing picture");
        assertEquals(16, map.getMissingSprite().getIconWidth());
        assertNotSame(made[2], map.getAtlasSprite("sheettest:own/absent"));
    }

    @Test
    void loadedAgainItAsksAgain() throws Exception {
        int[] asked = {0};
        var map = new Sheet(m -> {
            asked[0]++;
            m.registerSprite(new ResourceLocation("sheettest", "own/red"));
        });
        var files = new Files().picture("sheettest:textures/own/red.png", 16, 16, 0xFFFF0000);
        map.loadTexture(files);
        var first = map.getAtlasSprite("sheettest:own/red");
        map.loadTexture(files);
        assertEquals(2, asked[0]);
        assertNotSame(first, map.getAtlasSprite("sheettest:own/red"));
        assertFalse(map.getAtlasSprite("sheettest:own/red") == map.getMissingSprite());
    }
}
