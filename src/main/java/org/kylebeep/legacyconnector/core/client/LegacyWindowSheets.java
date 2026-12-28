package org.kylebeep.legacyconnector.core.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.slf4j.LoggerFactory;

/**
 * The parts beside the window on the sheets of the game's own windows ({@code textures/gui/container/furnace.png}: the flame and the arrow). 1.20.2 made
 * them sprites and left their places empty, while the file kept its name, so a window of a 1.13.2 to 1.20.1 mod that draws them from the game's sheet
 * drew nothing. They are put back when the sheet is loaded, only where it is empty: the game's own windows look as they did, and a pack or mod whose sheet
 * still has a part keeps it. Older mods have sheets under names of their own ({@code LegacyGuiTextures}).
 *
 * <p>The places come from a pixel comparison of the 1.13.2 and 1.20.1 clients with 1.21.1's: 54 of the 59 sprites are on the old sheet pixel by pixel;
 * one pixel of the small effect box and the frame of the recipe book's button were drawn a little differently there.
 */
public final class LegacyWindowSheets {
    private LegacyWindowSheets() {}

    /** The sheets are 256 x 256, or a multiple of it... */
    static final int SIZE = 256;
    /** ...but for the game mode switcher's. */
    private static final String SMALL = "gamemode_switcher";
    /** The written book's window, {@code textures/gui/book.png}: not a container's, its page arrows went the same way. */
    private static final String BOOK = "book";

    /** A sprite (path under {@code textures/gui/sprites/}, without {@code .png}) and its place. */
    record Part(String sprite, int x, int y, int w, int h) {}

    /** By the sheet's path under {@code textures/gui/container/}, without {@code .png}, and {@link #BOOK}. */
    private static final Map<String, List<Part>> SHEETS = build();

    static Map<String, List<Part>> sheets() {
        return SHEETS;
    }

    private static Map<String, List<Part>> build() {
        Map<String, List<Part>> out = new LinkedHashMap<>();
        for (String oven : List.of("furnace", "blast_furnace", "smoker")) {
            own(out, oven, "lit_progress", 176, 0, 14, 14, "burn_progress", 176, 14, 24, 16);
        }
        own(out, "brewing_stand", "brew_progress", 176, 0, 9, 28, "bubbles", 185, 0, 12, 29, "fuel_length", 176, 29, 18, 4);
        own(out, "anvil", "text_field", 0, 166, 110, 16, "text_field_disabled", 0, 182, 110, 16, "error", 176, 0, 28, 21);
        own(out, "grindstone", "error", 176, 0, 28, 21);
        own(out, "smithing", "error", 176, 0, 28, 21);
        own(out, "beacon", "button", 0, 219, 22, 22, "button_selected", 22, 219, 22, 22, "button_disabled", 44, 219, 22, 22,
                "button_highlighted", 66, 219, 22, 22, "confirm", 90, 220, 18, 18, "cancel", 112, 220, 18, 18);
        own(out, "enchanting_table", "enchantment_slot", 0, 166, 108, 19, "enchantment_slot_disabled", 0, 185, 108, 19,
                "enchantment_slot_highlighted", 0, 204, 108, 19, "level_1", 0, 223, 16, 16, "level_2", 16, 223, 16, 16, "level_3", 32, 223, 16, 16,
                "level_1_disabled", 0, 239, 16, 16, "level_2_disabled", 16, 239, 16, 16, "level_3_disabled", 32, 239, 16, 16);
        own(out, "horse", "chest_slots", 0, 166, 90, 54, "armor_slot", 0, 220, 18, 18, "saddle_slot", 18, 220, 18, 18, "llama_armor_slot", 36, 220, 18, 18);
        own(out, "cartography_table", "map", 176, 0, 66, 66, "scaled_map", 176, 66, 66, 66, "duplicated_map", 176, 132, 50, 66,
                "error", 226, 132, 28, 21, "locked", 52, 214, 10, 14);
        own(out, "loom", "banner_slot", 176, 0, 16, 16, "dye_slot", 192, 0, 16, 16, "pattern_slot", 208, 0, 16, 16, "scroller", 232, 0, 12, 15,
                "scroller_disabled", 244, 0, 12, 15, "pattern", 0, 166, 14, 14, "pattern_selected", 0, 180, 14, 14, "pattern_highlighted", 0, 194, 14, 14);
        own(out, "stonecutter", "scroller", 176, 0, 12, 15, "scroller_disabled", 188, 0, 12, 15, "recipe", 0, 166, 16, 18,
                "recipe_selected", 0, 184, 16, 18, "recipe_highlighted", 0, 202, 16, 18);
        put(out, BOOK, "widget/", "page_forward", 0, 192, 23, 13, "page_forward_highlighted", 23, 192, 23, 13,
                "page_backward", 0, 205, 23, 13, "page_backward_highlighted", 23, 205, 23, 13);
        put(out, SMALL, "gamemode_switcher/", "slot", 0, 75, 26, 26, "selection", 26, 75, 26, 26);
        own(out, "inventory", "effect_background_large", 0, 166, 120, 32, "effect_background_small", 0, 198, 32, 32);
        put(out, "inventory", "recipe_book/", "button", 178, 0, 20, 18, "button_highlighted", 178, 19, 20, 18);
        put(out, "crafting_table", "recipe_book/", "button", 0, 168, 20, 18, "button_highlighted", 0, 187, 20, 18);
        return Collections.unmodifiableMap(out);
    }

    private static void own(Map<String, List<Part>> out, String sheet, Object... parts) {
        put(out, sheet, "container/" + sheet + "/", parts);
    }

    private static void put(Map<String, List<Part>> out, String sheet, String folder, Object... parts) {
        List<Part> list = out.computeIfAbsent(sheet, k -> new ArrayList<>());
        for (int i = 0; i < parts.length; i += 5) {
            list.add(new Part(folder + parts[i], (Integer) parts[i + 1], (Integer) parts[i + 2], (Integer) parts[i + 3], (Integer) parts[i + 4]));
        }
    }

    /** The parts missing on a sheet, or null for any other texture. */
    static List<Part> of(Identifier texture) {
        String path = texture.getPath(), folder = "textures/gui/container/";
        if (!texture.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)) return null;
        if (path.equals("textures/gui/book.png")) return SHEETS.get(BOOK);
        if (!path.startsWith(folder) || !path.endsWith(".png")) return null;
        String sheet = path.substring(folder.length(), path.length() - 4);
        return sheet.equals(BOOK) ? null : SHEETS.get(sheet);
    }

    /** The width and height of a sheet of the game with these parts. */
    static int size(List<Part> parts) {
        return parts == SHEETS.get(SMALL) ? 128 : SIZE;
    }

    /** Called with every texture file the game loads; changes the picture of a window's sheet while a mod of 1.13.2 to 1.20.1 is loaded. */
    public static void loaded(Identifier texture, NativeImage image, ResourceManager resources) {
        List<Part> parts = of(texture);
        if (parts == null || image == null || org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds().isEmpty()) return;
        restore(parts, image, sprite -> read(resources, sprite));
    }

    private static NativeImage read(ResourceManager resources, String sprite) {
        var file = resources.getResource(Identifier.withDefaultNamespace("textures/gui/sprites/" + sprite + ".png"));
        if (file.isEmpty()) return null;
        try (InputStream in = file.get().open()) {
            return NativeImage.read(in);
        } catch (IOException e) {
            LoggerFactory.getLogger("LegacyConnector/Textures").warn("The sprite {} could not be put back on its window's sheet", sprite, e);
            return null;
        }
    }

    /** Draws each part whose place is empty, at the sheet's resolution. The sprites are closed afterwards. */
    static void restore(List<Part> parts, NativeImage sheet, Function<String, NativeImage> sprites) {
        int size = size(parts), scale = sheet.getWidth() / size;
        if (scale < 1 || sheet.getWidth() != scale * size || sheet.getHeight() != sheet.getWidth() || !sheet.format().hasAlpha()) return;
        for (Part part : parts) {
            int left = part.x() * scale, top = part.y() * scale, width = part.w() * scale, height = part.h() * scale;
            if (!empty(sheet, left, top, width, height)) continue;
            try (NativeImage sprite = sprites.apply(part.sprite())) {
                if (sprite == null) continue;
                // an animated sprite is a vertical strip of frames: its first one
                int rows = Math.min(sprite.getHeight(), Math.max(1, sprite.getWidth() * part.h() / part.w()));
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        sheet.setPixelRGBA(left + x, top + y, sprite.getPixelRGBA(x * sprite.getWidth() / width, y * rows / height));
                    }
                }
            }
        }
    }

    private static boolean empty(NativeImage sheet, int left, int top, int width, int height) {
        for (int y = top; y < top + height; y++) {
            for (int x = left; x < left + width; x++) if (sheet.getPixelRGBA(x, y) >>> 24 != 0) return false;
        }
        return true;
    }
}
