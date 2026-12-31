package org.kylebeep.legacyconnector.v1_7_10.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.kylebeep.legacyconnector.core.pack.GreyPng;

/**
 * Up to 1.7.10 a mob head's item was a flat 16x16 picture ({@code textures/items/skull_<kind>.png}): vanilla's own head item, and every block that
 * takes its item icon from the vanilla head block. 1.8 made heads models. The picture is composed from the mob's skin as 1.7.10 drew it: the 8x8
 * front of the head at (4, 4), with a one pixel shadow to its right and below.
 */
public final class LegacySkullIcons {
    /** Icon kind, skin (under {@code textures/}), shadow colour as 1.7.10's icon had it. */
    private static final String[][] HEADS = {
            {"skeleton", "entity/skeleton/skeleton", "1c1c1c"},
            {"wither", "entity/skeleton/wither_skeleton", "060606"},
            {"zombie", "entity/zombie/zombie", "1c2913"},
            {"steve", "entity/player/wide/steve", "2d1c11"},
            {"creeper", "entity/creeper/creeper", "0c1d0a"}};

    private LegacySkullIcons() {
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        for (String[] head : HEADS) {
            byte[] skin = LegacySprites.vanillaTexture("textures/" + head[1] + ".png");
            if (skin == null) continue;
            try {
                byte[] png = compose(GreyPng.coloured(skin), Integer.parseInt(head[2], 16));
                out.putIfAbsent("assets/minecraft/textures/item/skull_" + head[0] + ".png", () -> png);
            } catch (IOException | RuntimeException e) {
                // a skin that cannot be read: that icon stays missing
            }
        }
    }

    static byte[] compose(byte[] skin, int shadow) throws IOException {
        BufferedImage in = ImageIO.read(new ByteArrayInputStream(skin));
        if (in == null) throw new IOException("not a picture");
        int s = Math.max(1, in.getWidth() / 64); // a larger skin keeps its scale
        BufferedImage out = new BufferedImage(16 * s, 16 * s, BufferedImage.TYPE_INT_ARGB);
        for (int y = 4 * s; y < 13 * s; y++) {
            for (int x = 4 * s; x < 13 * s; x++) {
                // the front of the head starts at (8, 8) of the skin
                boolean face = x < 12 * s && y < 12 * s;
                out.setRGB(x, y, 0xFF000000 | (face ? in.getRGB(x + 4 * s, y + 4 * s) : shadow));
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return bytes.toByteArray();
    }
}
