package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;

/**
 * {@code textures/map/map_icons.png} as 1.8 to 1.12.2 had it: four rows of four icons, marker {@code i} in column {@code i % 4} of row
 * {@code i / 4}. 1.20.5 split the sheet into one file per icon; it is composed once from those, for mods that draw a map's markers themselves.
 * (The 1.20.1 layer's sheet of the same name has sixteen in a row, so the two cannot share a file.)
 */
public final class MapIcons1122 {
    /** By marker number; 1.8 had the first seven. */
    static final List<String> ICONS = List.of("player", "frame", "red_marker", "blue_marker", "target_x", "target_point", "player_off_map",
            "player_off_limits", "woodland_mansion", "ocean_monument");
    private static final ResourceLocation SHEET = ResourceLocation.withDefaultNamespace("textures/map/legacy/map_icons_4x4.png");

    private MapIcons1122() {
    }

    /** The sheet's name, composed the first time it is asked for on the render thread. */
    public static ResourceLocation sheet() {
        ComposedSheets.ensure(SHEET, () -> compose(Minecraft.getInstance().getResourceManager()));
        return SHEET;
    }

    /** The sheet as a PNG file, for old code that reads the file (minimap mods); null when it cannot be composed. */
    public static byte[] png(ResourceManager resources) {
        try (NativeImage sheet = compose(resources)) {
            return sheet.asByteArray();
        } catch (IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Textures").warn("Could not compose the legacy map icons: {}", e.toString());
            return null;
        }
    }

    private static NativeImage compose(ResourceManager resources) throws IOException {
        NativeImage[] icons = new NativeImage[ICONS.size()];
        try {
            int cell = 8;
            for (int i = 0; i < icons.length; i++) {
                var file = resources.getResource(ResourceLocation.withDefaultNamespace("textures/map/decorations/" + ICONS.get(i) + ".png"));
                if (file.isEmpty()) continue;
                try (InputStream in = file.get().open()) {
                    icons[i] = NativeImage.read(in);
                }
                cell = Math.max(cell, Math.max(icons[i].getWidth(), icons[i].getHeight()));
            }
            NativeImage sheet = new NativeImage(NativeImage.Format.RGBA, 4 * cell, 4 * cell, true);
            for (int i = 0; i < icons.length; i++) {
                if (icons[i] == null) continue;
                // an icon smaller than the largest (a resource pack's) is scaled up to its cell
                for (int y = 0; y < cell; y++) {
                    for (int x = 0; x < cell; x++) {
                        sheet.setPixelRGBA(i % 4 * cell + x, i / 4 * cell + y,
                                icons[i].getPixelRGBA(x * icons[i].getWidth() / cell, y * icons[i].getHeight() / cell));
                    }
                }
            }
            return sheet;
        } finally {
            for (NativeImage icon : icons) if (icon != null) icon.close();
        }
    }
}
