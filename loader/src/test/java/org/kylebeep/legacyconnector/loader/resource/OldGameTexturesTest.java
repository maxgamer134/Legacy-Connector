package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class OldGameTexturesTest {
    private static byte[] png(int w, int h, int argb) throws IOException {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) img.setRGB(x, y, argb);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private static BufferedImage read(byte[] png) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    @Test
    void aMobsFileReplacesTheModernTextureInItsLayout() throws IOException {
        List<String> source = new ArrayList<>();
        Map<String, byte[]> out = OldGameTextures.replacements(Map.of("mob/pig.png", png(64, 32, 0xffff00ff), "mob/zombie.png", png(64, 32, 0xffff00ff),
                "mob/pigzombie.png", png(64, 32, 0xffff00ff), "mob/icecreeper.png", png(64, 32, 0xffff00ff)), source);
        assertEquals(3, source.size()); // a mob of the mod's own replaces nothing
        assertEquals(32, read(out.get("assets/minecraft/textures/entity/pig/pig.png")).getHeight());
        BufferedImage zombie = read(out.get("assets/minecraft/textures/entity/zombie/zombie.png"));
        assertEquals(64, zombie.getHeight());
        assertEquals(0, zombie.getRGB(0, 40) >>> 24);
        BufferedImage piglin = read(out.get("assets/minecraft/textures/entity/piglin/zombified_piglin.png"));
        assertEquals(64, piglin.getHeight());
        assertEquals(0xffff00ff, piglin.getRGB(17, 9)); // the last column of the 10 wide face
    }

    @Test
    void aSheetReplacesTileByTileAndNotWhatTheGameDrewByCode() throws IOException {
        Map<String, byte[]> out = OldGameTextures.replacements(Map.of("terrain.png", png(256, 256, 0xffff00ff), "gui/items.png", png(256, 256, 0xffff00ff)),
                new ArrayList<>());
        assertTrue(out.containsKey("assets/minecraft/textures/block/stone.png"), out.keySet().toString());
        assertTrue(out.containsKey("assets/minecraft/textures/item/iron_ingot.png"), out.keySet().toString());
        assertTrue(out.keySet().stream().noneMatch(p -> p.contains("water") || p.contains("lava")));
        // every name is a texture of the game, where its resources are at hand
        ClassLoader loader = getClass().getClassLoader();
        if (loader.getResource("assets/minecraft/textures/block/stone.png") != null) {
            assertEquals(List.of(), out.keySet().stream().filter(p -> p.startsWith("assets/minecraft/") && loader.getResource(p) == null).toList()); // the rest are the places the game had nothing at
        }
    }

    @Test
    void theSameFullyTransparentPixelsHashAlike() {
        BufferedImage a = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB), b = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        b.setRGB(0, 0, 0x00ff0000);
        assertEquals(OldGameTextures.hash(a), OldGameTextures.hash(b));
    }
}
