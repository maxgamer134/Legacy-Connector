package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The deepslate form of an ore texture is written again at each resource reload (F3+T), and is the same picture as at the first load. */
class DeepslateOreReload1710Test {
    private static final int ROCK = 0xFF505058, ORE = 0xFF3060F0, OLD_STONE = 0xFF7D7D7D;

    private final Map<String, byte[]> files = new HashMap<>();
    private Object deepslateBefore;
    private final IResourcePack pack = new IResourcePack() {
        @Override
        public InputStream getInputStream(ResourceLocation location) throws IOException {
            return new ByteArrayInputStream(files.get(location.getResourcePath()));
        }

        @Override
        public boolean resourceExists(ResourceLocation location) {
            return location.getResourceDomain().equals("deepreload") && files.containsKey(location.getResourcePath());
        }

        @Override
        public Set getResourceDomains() {
            return Set.of("deepreload");
        }

        @Override
        public IMetadataSection getPackMetadata(IMetadataSerializer serializer, String section) {
            return null;
        }

        @Override
        public BufferedImage getPackImage() {
            return null;
        }

        @Override
        public String getPackName() {
            return "deepreload";
        }
    };

    private static java.lang.reflect.Field deepslate() throws ReflectiveOperationException {
        var field = OreBackgrounds.class.getDeclaredField("deepslate");
        field.setAccessible(true);
        return field;
    }

    /** A 16x16 picture: the ore in its upper left quarter, {@code rest} around it. */
    private static BufferedImage image(int ore, int rest) {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) image.setRGB(x, y, x < 8 && y < 8 ? ore : rest);
        return image;
    }

    private static byte[] png(BufferedImage image) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(image, "png", bytes);
        return bytes.toByteArray();
    }

    @BeforeEach
    void before() throws ReflectiveOperationException {
        Assumptions.assumeTrue(net.neoforged.fml.loading.FMLEnvironment.dist.isClient(), "only a client makes these pictures");
        deepslateBefore = deepslate().get(null);
        deepslate().set(null, image(ROCK, ROCK));
        LegacyResourcePacks.DEFAULT_PACKS.add(pack);
    }

    @AfterEach
    void after() throws ReflectiveOperationException {
        if (!LegacyResourcePacks.DEFAULT_PACKS.remove(pack)) return;
        deepslate().set(null, deepslateBefore);
    }

    private void sameAfterReload(String name, int rest) throws IOException {
        files.put("textures/blocks/" + name + ".png", png(image(ORE, rest)));
        String file = "assets/deepreload/textures/blocks/" + name + "_deepslate.png";
        Map<String, Supplier<byte[]>> first = new HashMap<>(), reload = new HashMap<>();

        assertEquals("deepreload:blocks/" + name + "_deepslate", OreBackgrounds.deepslateTexture("deepreload:blocks/" + name, first));
        assertNotNull(first.get(file), "made at the first load");
        BufferedImage made = ImageIO.read(new ByteArrayInputStream(first.get(file).get()));
        assertEquals(ORE, made.getRGB(2, 2), "the ore stays");
        assertEquals(ROCK, made.getRGB(12, 12), "deepslate around it");

        assertEquals("deepreload:blocks/" + name + "_deepslate", OreBackgrounds.deepslateTexture("deepreload:blocks/" + name, reload));
        assertNotNull(reload.get(file), "made again at a reload, whose pack starts empty");
        assertArrayEquals(first.get(file).get(), reload.get(file).get());
    }

    @Test
    void anOreOnTheOldStoneIsMadeAgain() throws IOException {
        sameAfterReload("stone_ore", OLD_STONE);
    }

    @Test
    void anOreWithoutARockOfItsOwnIsMadeAgain() throws IOException {
        sameAfterReload("overlay_ore", 0);
    }
}
