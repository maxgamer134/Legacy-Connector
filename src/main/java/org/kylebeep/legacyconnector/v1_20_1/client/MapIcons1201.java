package org.kylebeep.legacyconnector.v1_20_1.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.server.packs.PackType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The map icon sheet {@code minecraft:textures/map/map_icons.png} of 1.20.4 and older, rebuilt from the single icons 1.20.5 split it into
 * ({@code textures/map/decorations/*.png}). Legacy block and item models (a map on a wall, a map table) and legacy code name the sheet and pick
 * an icon by its UVs: icon {@code i} sits in cell {@code (i % 16, i / 16)} of a 16 x 16 grid, in the order of the old {@code MapDecoration.Type}.
 * 1.21.1 has no file under that name, so those faces showed the missing texture. The sheet goes into the generated asset pack; the block atlas
 * takes it where a legacy model names it (the converted jar's atlas sources).
 */
public final class MapIcons1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Pack");
    static final String PATH = "assets/minecraft/textures/map/map_icons.png";
    /** The old sheet's icons by index (1.19: 0-26; 1.20.2 added the village and structure icons 27-33). */
    static final List<String> ICONS = List.of("player", "frame", "red_marker", "blue_marker", "target_x", "target_point", "player_off_map",
            "player_off_limits", "woodland_mansion", "ocean_monument", "white_banner", "orange_banner", "magenta_banner", "light_blue_banner",
            "yellow_banner", "lime_banner", "pink_banner", "gray_banner", "light_gray_banner", "cyan_banner", "purple_banner", "blue_banner",
            "brown_banner", "green_banner", "red_banner", "black_banner", "red_x", "desert_village", "plains_village", "savanna_village",
            "snowy_village", "taiga_village", "jungle_temple", "swamp_hut");

    private MapIcons1201() {
    }

    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.CLIENT_RESOURCES || out.containsKey(PATH)) return;
        out.put(PATH, MapIcons1201::sheet);
    }

    private static volatile byte[] cached;
    // built once: the vanilla icons do not change between reloads

    static byte[] sheet() {
        byte[] b = cached;
        if (b == null) cached = b = build(MapIcons1201::vanillaIcon);
        return b;
    }

    /** An icon from the game's vanilla pack (the client jar's assets), else from the class path. */
    private static InputStream vanillaIcon(String name) throws IOException {
        String path = "textures/map/decorations/" + name + ".png";
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc != null) {
            var supplier = mc.getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES,
                    net.minecraft.resources.Identifier.withDefaultNamespace(path));
            if (supplier != null) return supplier.get();
        }
        ClassLoader loader = MapIcons1201.class.getClassLoader();
        return loader == null ? null : loader.getResourceAsStream("assets/minecraft/" + path);
    }

    interface Source {
        InputStream open(String icon) throws IOException;
    }

    /** The sheet: each icon in its cell, the cell as large as the largest icon (8 pixels for vanilla's). */
    static byte[] build(Source source) {
        BufferedImage[] icons = new BufferedImage[ICONS.size()];
        int cell = 8;
        int found = 0;
        for (int i = 0; i < icons.length; i++) {
            try (InputStream in = source.open(ICONS.get(i))) {
                if (in == null) continue;
                icons[i] = ImageIO.read(in);
                if (icons[i] != null) {
                    cell = Math.max(cell, Math.max(icons[i].getWidth(), icons[i].getHeight()));
                    found++;
                }
            } catch (IOException e) {
                icons[i] = null;
            }
        }
        BufferedImage sheet = new BufferedImage(16 * cell, 16 * cell, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < icons.length; i++) {
            BufferedImage icon = icons[i];
            if (icon == null) continue;
            int x0 = i % 16 * cell;
            int y0 = i / 16 * cell;
            for (int y = 0; y < Math.min(cell, icon.getHeight()); y++) {
                for (int x = 0; x < Math.min(cell, icon.getWidth()); x++) sheet.setRGB(x0 + x, y0 + y, icon.getRGB(x, y));
            }
        }
        if (found < icons.length) LOG.warn("Legacy map icon sheet: {} of {} icons found", found, icons.length);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(sheet, "png", bytes);
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
