package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_7_10.net.minecraft.client.resources.AbstractResourcePack;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResource;
import legacyconnector.v1_7_10.net.minecraft.client.resources.SimpleReloadableResourceManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.PackMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import net.minecraft.client.renderer.texture.TextureAtlas;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnAnswers1710;

/** Icons of a class that redraws them itself, and what a mod's resource pack says of itself. */
class OwnSpriteTicks1710Test {
    private static final int RED = 0xFFFF0000, BLUE = 0xFF0000FF;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static byte[] png(int width, int... colours) throws IOException {
        BufferedImage image = new BufferedImage(width, colours.length * width, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < width; x++) image.setRGB(x, y, colours[y / width]);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    /** One picture of two frames, two ticks each. */
    public static class Files extends SimpleReloadableResourceManager {
        public final List<String> asked = new ArrayList<>();

        @Override
        public Set getResourceDomains() {
            return Set.of("lctest");
        }

        @Override
        public IResource getResource(ResourceLocation location) throws IOException {
            asked.add(location.getResourceDomain() + ":" + location.getResourcePath());
            byte[] picture = png(2, RED, BLUE);
            return new IResource() {
                @Override
                public InputStream getInputStream() {
                    return new ByteArrayInputStream(picture);
                }

                @Override
                public boolean hasMetadata() {
                    return true;
                }

                @Override
                public IMetadataSection getMetadata(String section) {
                    return IMetadataSerializer.mcc$parse("{\"animation\":{\"frametime\":2}}".getBytes(java.nio.charset.StandardCharsets.UTF_8), section);
                }

                @Override
                public String getResourcePackName() {
                    return "test";
                }
            };
        }
    }

    @Test
    void itsFramesAreReadAndShownWhenItAsks() throws IOException {
        var icon = new OwnAnswers1710.Turning("lctest:needle");
        Files files = new Files();
        OwnSpriteTicks1710.load(icon, "lctest:needle", "textures/items", files);
        assertEquals(List.of("lctest:textures/items/needle.png"), files.asked);
        assertEquals(2, icon.getFrameCount());
        assertTrue(icon.hasAnimationMetadata());
        icon.updateAnimation();
        icon.updateAnimation();
        assertEquals(1, icon.sent.size(), "whoever calls it moves the picture on, as in 1.7.10");
        icon.mcc$ownTicks = true;
        for (int i = 0; i < 4; i++) OwnSpriteTicks1710.tick(icon, i == 0 ? 1 : -1);
        assertEquals(3, icon.sent.size());
        assertArrayEquals(new int[] {BLUE, BLUE, BLUE, BLUE}, icon.sent.get(0));
        assertArrayEquals(new int[] {BLUE, BLUE, BLUE, BLUE}, icon.sent.get(2));
        assertArrayEquals(new int[] {RED, RED, RED, RED}, icon.sent.get(1));
        assertEquals(2, icon.getFrameTextureData(0).length, "with its smaller picture");
        icon.broken = true;
        OwnSpriteTicks1710.tick(icon, -1); // reported, not thrown
    }

    @Test
    void theGameLeavesOnlySuchAnIconAlone() {
        TextureMap map = new TextureMap(1, "textures/items");
        var own = new OwnAnswers1710.Turning("lctest:own");
        var still = new OwnAnswers1710.Still("lctest:still");
        assertTrue(map.setTextureEntry("lctest:own", own));
        assertTrue(map.setTextureEntry("lctest:still", still));
        var blocks = TextureAtlas.LOCATION_BLOCKS;
        assertTrue(OwnSpriteTicks1710.ownsTicks(blocks, net.minecraft.resources.ResourceLocation.parse(own.mcc$modernName())));
        assertFalse(OwnSpriteTicks1710.ownsTicks(blocks, net.minecraft.resources.ResourceLocation.parse(still.mcc$modernName())));
        assertFalse(OwnSpriteTicks1710.ownsTicks(TextureAtlas.LOCATION_PARTICLES, net.minecraft.resources.ResourceLocation.parse(own.mcc$modernName())));
    }

    /** The block atlas, without GL. */
    private static class Blocks extends TextureAtlas {
        Blocks() {
            super(LOCATION_BLOCKS);
        }

        @Override
        public void bind() {}

        @Override
        public int getId() {
            return 77;
        }

        @Override
        public net.minecraft.resources.ResourceLocation location() {
            return LOCATION_BLOCKS;
        }
    }

    /** A class that uploads through GL11 itself: its GL calls bind the texture noted last, which has to be the atlas whatever was bound before the tick. */
    @Test
    @SuppressWarnings("unchecked")
    void theAtlasIsTheBoundTextureForItsOwnGlCalls() throws ReflectiveOperationException {
        List<Integer> bound = new ArrayList<>();
        class Own extends OwnAnswers1710.Turning {
            Own(String name) {
                super(name);
            }

            @Override
            public void updateAnimation() {
                bound.add(RenderContext.mcc$boundById());
                RenderContext.mcc$boundById(5); // it binds something else
            }
        }
        var field = OwnSpriteTicks1710.class.getDeclaredField("TICKED");
        field.setAccessible(true);
        var ticked = (List<legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite>) field.get(null);
        var own = List.of(new Own("lctest:first"), new Own("lctest:second"));
        int before = RenderContext.mcc$boundById();
        ticked.addAll(own);
        try {
            RenderContext.mcc$boundById(-1); // the last texture was bound by its name
            OwnSpriteTicks1710.tick(org.kylebeep.legacyconnector.Allocated.of(Blocks.class), 0);
            assertEquals(List.of(77, 77), bound);
        } finally {
            ticked.removeAll(own);
            RenderContext.mcc$boundById(before);
        }
    }

    /** A pack held in memory. */
    public static class Pack extends AbstractResourcePack {
        public Pack() {
            super(new java.io.File("pack"));
        }

        @Override
        public InputStream getInputStreamByName(String name) throws IOException {
            return switch (name) {
                case "pack.mcmeta" -> new ByteArrayInputStream("{\"pack\":{\"pack_format\":1,\"description\":\"Mine\"}}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
                case "pack.png" -> new ByteArrayInputStream(png(4, RED));
                default -> throw new java.io.FileNotFoundException(name);
            };
        }

        @Override
        public boolean hasResourceName(String name) {
            return name.startsWith("pack.");
        }

        @Override
        public Set getResourceDomains() {
            return Set.of();
        }
    }

    @Test
    void aPackTellsItsDescriptionAndPicture() throws IOException {
        var about = (PackMetadataSection) new Pack().getPackMetadata(new IMetadataSerializer(), "pack");
        assertEquals(1, about.getPackFormat());
        assertEquals(RED, new Pack().getPackImage().getRGB(3, 3));
    }
}
