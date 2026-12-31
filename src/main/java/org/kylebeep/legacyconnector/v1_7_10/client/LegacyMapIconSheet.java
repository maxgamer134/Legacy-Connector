package org.kylebeep.legacyconnector.v1_7_10.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.kylebeep.legacyconnector.core.pack.GreyPng;

/**
 * {@code textures/map/map_icons.png} as 1.7.10 had it: a 4x4 sheet of 8x8 cells, marker {@code i} in column {@code i % 4} of row {@code i / 4}.
 * Markers 0 to 6 exist; cells 7 to 15 were one solid blue. It has a name of its own because 1.20.1's sheet under the old name has sixteen in a row.
 */
public final class LegacyMapIconSheet {
    /** Under {@code textures/}: what a legacy bind or read of {@code textures/map/map_icons.png} gets. */
    public static final String PATH = "textures/map/legacy/map_icons_1710.png";
    private static final List<String> ICONS = List.of("player", "frame", "red_marker", "blue_marker", "target_x", "target_point", "player_off_map");
    private static final int FILLER = 0xFF0094FF;

    private LegacyMapIconSheet() {
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        try {
            BufferedImage[] icons = new BufferedImage[ICONS.size()];
            int cell = 8;
            for (int i = 0; i < icons.length; i++) {
                byte[] png = LegacySprites.vanillaTexture("textures/map/decorations/" + ICONS.get(i) + ".png");
                if (png == null) continue;
                icons[i] = ImageIO.read(new ByteArrayInputStream(GreyPng.coloured(png)));
                if (icons[i] != null) cell = Math.max(cell, icons[i].getWidth());
            }
            byte[] sheet = compose(icons, cell);
            out.put("assets/minecraft/" + PATH, () -> sheet);
        } catch (IOException | RuntimeException e) {
            // legacy code keeps the missing texture
        }
    }

    static byte[] compose(BufferedImage[] icons, int cell) throws IOException {
        BufferedImage sheet = new BufferedImage(4 * cell, 4 * cell, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 16; i++) {
            BufferedImage icon = i < icons.length ? icons[i] : null;
            if (icon == null && i < icons.length) continue;
            for (int y = 0; y < cell; y++) {
                for (int x = 0; x < cell; x++) {
                    int argb = icon == null ? FILLER : icon.getRGB(x * icon.getWidth() / cell, y * icon.getHeight() / cell);
                    sheet.setRGB(i % 4 * cell + x, i / 4 * cell + y, argb);
                }
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(sheet, "png", bytes);
        return bytes.toByteArray();
    }
}
