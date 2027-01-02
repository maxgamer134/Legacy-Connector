package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourcePack;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSection;
import legacyconnector.v1_7_10.net.minecraft.client.resources.data.IMetadataSerializer;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

/** An animated ore whose rock is repainted takes its animation along into the generated pack. */
class AnimatedOreBackground1710Test {
    private static final int ROCK = 0xFF505058, ORE = 0xFF3060F0, OLD_STONE = 0xFF7D7D7D;

    private final Map<String, byte[]> files = new HashMap<>();
    private final IResourcePack pack = new IResourcePack() {
        @Override
        public InputStream getInputStream(ResourceLocation location) throws IOException {
            return new ByteArrayInputStream(files.get(location.getResourcePath()));
        }

        @Override
        public boolean resourceExists(ResourceLocation location) {
            return location.getResourceDomain().equals("movingore") && files.containsKey(location.getResourcePath());
        }

        @Override
        public Set getResourceDomains() {
            return Set.of("movingore");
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
            return "movingore";
        }
    };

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

    @Test
    void anAnimatedOreKeepsItsAnimationBesideTheNewRock() throws IOException {
        files.put("textures/blocks/moving_ore.png", png(image(ORE, OLD_STONE)));
        files.put("textures/blocks/moving_ore.png.mcmeta", "{\"animation\":{\"frametime\":2}}".getBytes(StandardCharsets.UTF_8));
        String file = "assets/movingore/textures/blocks/moving_ore.png";
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyResourcePacks.DEFAULT_PACKS.add(pack);
        try {
            assertTrue(OreBackgrounds.replaceRock("movingore", "moving_ore", new BufferedImage[] {image(ROCK, ROCK), null, null}, out));
        } finally {
            LegacyResourcePacks.DEFAULT_PACKS.remove(pack);
        }
        assertNotNull(out.get(file), "the picture on the modern rock");
        assertNotNull(out.get(file + ".mcmeta"), "its metadata has to be in the same pack");
        assertTrue(new String(out.get(file + ".mcmeta").get(), StandardCharsets.UTF_8).contains("frametime"));
    }
}
