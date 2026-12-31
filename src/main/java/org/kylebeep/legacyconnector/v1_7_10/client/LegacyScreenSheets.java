package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.client.ComposedSheets;
import org.kylebeep.legacyconnector.core.client.SheetArt;

/**
 * The game's screens of 1.7.10 to 1.12.2 whose moving parts and buttons 1.20.2 cut out into sprites, whole again under names of their own: legacy screens draw
 * those parts from the sheet. {@link LegacyGuiTextures} ships each made of the game's own art; bound, it is made of the chosen packs' and again after a reload.
 */
final class LegacyScreenSheets {
    /** A sprite ({@code textures/gui/sprites/<name>.png}) and its place on the old sheet. */
    record Place(String sprite, int x, int y) {}

    /** @param base today's sheet, or null when nothing of it is left */
    record Layout(String base, Place... places) {}

    private static final String ENCHANTING = "container/enchanting_table/", BEACON = "container/beacon/";

    static final Map<String, Layout> LAYOUTS = Map.of(
            LegacyGuiTextures.FURNACE, new Layout("textures/gui/container/furnace.png",
                    new Place("container/furnace/lit_progress", 176, 0),
                    new Place("container/furnace/burn_progress", 176, 14)),
            LegacyGuiTextures.BREWING, new Layout("textures/gui/container/brewing_stand.png",
                    new Place("container/brewing_stand/brew_progress", 176, 0),
                    new Place("container/brewing_stand/bubbles", 185, 0),
                    new Place("container/brewing_stand/fuel_length", 176, 29)), // 1.12
            // the name field with and without an item, and the crossed out arrow (GuiRepair); the modern sheet has a red placeholder in the field's place
            LegacyGuiTextures.ANVIL, new Layout("textures/gui/container/anvil.png",
                    new Place("container/anvil/text_field", 0, 166),
                    new Place("container/anvil/text_field_disabled", 0, 182),
                    new Place("container/anvil/error", 176, 0)),
            // the three rows (GuiEnchantment), and 1.8's level numbers
            LegacyGuiTextures.ENCHANTING, new Layout("textures/gui/container/enchanting_table.png",
                    new Place(ENCHANTING + "enchantment_slot", 0, 166),
                    new Place(ENCHANTING + "enchantment_slot_disabled", 0, 185),
                    new Place(ENCHANTING + "enchantment_slot_highlighted", 0, 204),
                    new Place(ENCHANTING + "level_1", 0, 223),
                    new Place(ENCHANTING + "level_2", 16, 223),
                    new Place(ENCHANTING + "level_3", 32, 223),
                    new Place(ENCHANTING + "level_1_disabled", 0, 239),
                    new Place(ENCHANTING + "level_2_disabled", 16, 239),
                    new Place(ENCHANTING + "level_3_disabled", 32, 239)),
            // the chest's slots and those of the horse's gear (GuiScreenHorseInventory)
            LegacyGuiTextures.HORSE, new Layout("textures/gui/container/horse.png",
                    new Place("container/horse/chest_slots", 0, 166),
                    new Place("container/horse/armor_slot", 0, 220),
                    new Place("container/horse/saddle_slot", 18, 220),
                    new Place("container/horse/llama_armor_slot", 36, 220)),
            // the buttons and the marks on them (GuiBeacon.Button, ConfirmButton, CancelButton)
            LegacyGuiTextures.BEACON, new Layout("textures/gui/container/beacon.png",
                    new Place(BEACON + "button", 0, 219),
                    new Place(BEACON + "button_selected", 22, 219),
                    new Place(BEACON + "button_disabled", 44, 219),
                    new Place(BEACON + "button_highlighted", 66, 219),
                    new Place(BEACON + "confirm", 90, 220),
                    new Place(BEACON + "cancel", 112, 220)),
            // GuiScreenBook's buttons: forward at (0, 192), backward at (0, 205), highlighted 23 pixels to the right
            LegacyGuiTextures.BOOK, new Layout("textures/gui/book.png",
                    new Place("widget/page_forward", 0, 192),
                    new Place("widget/page_forward_highlighted", 23, 192),
                    new Place("widget/page_backward", 0, 205),
                    new Place("widget/page_backward_highlighted", 23, 205)),
            // the achievement frames (normal and special) and the toast
            LegacyGuiTextures.ACHIEVEMENT, new Layout(null,
                    new Place("advancements/task_frame_obtained", 0, 202),
                    new Place("advancements/challenge_frame_obtained", 26, 202),
                    new Place("toast/advancement", 96, 202)));

    private LegacyScreenSheets() {}

    /** Called with every vanilla texture that is bound: one of the sheets here is made on its first use. */
    static void ensure(String path) {
        if (LAYOUTS.containsKey(path) || path.equals(LegacyGuiTextures.TRADING)) {
            ComposedSheets.ensure(ResourceLocation.withDefaultNamespace(path), () -> compose(path));
        }
    }

    static NativeImage compose(String path) {
        if (path.equals(LegacyGuiTextures.TRADING)) return trading();
        Layout layout = LAYOUTS.get(path);
        if (path.equals(LegacyGuiTextures.ACHIEVEMENT)) {
            // today's game has no file of this name: one that is not the layer's own is a mod's or a pack's, drawn for the old screen
            byte[] found = SheetArt.textureBytes(path);
            NativeImage own = found == null || java.util.Arrays.equals(found, LegacyGuiTextures.shipped(path)) ? null : SheetArt.image(found);
            if (own != null) return own;
        }
        try (NativeImage packs = layout.base == null ? null : SheetArt.image(SheetArt.textureBytes(layout.base))) {
            return SheetArt.compose(256, 256, 1, sheet -> {
                if (layout.base != null) sheet.putTexture(layout.base, 0, 0);
                for (Place place : layout.places) if (!drawnThere(packs, layout.base, place)) sheet.put(place.sprite, place.x, place.y);
            });
        }
    }

    /**
     * A pack made for the old screen has the part on its sheet itself; on the game's own sheets all these places are empty. A pack that brings today's sprite
     * too, or one above it that does, shows that one on the game's screens: what is left on the sheet is not looked at there, and not here.
     */
    private static boolean drawnThere(NativeImage packs, String base, Place place) {
        if (packs == null || packs.getWidth() != packs.getHeight() || SheetArt.asHighAs(place.sprite, base)) return false;
        try (NativeImage part = SheetArt.gamesOwn("textures/gui/sprites/" + place.sprite + ".png")) {
            return part != null && painted(packs, place, part);
        }
    }

    private static boolean painted(NativeImage sheet, Place place, NativeImage part) {
        int size = sheet.getWidth(), right = (place.x + part.getWidth()) * size / 256, bottom = (place.y + part.getHeight()) * size / 256;
        for (int y = place.y * size / 256; y < bottom; y++) {
            for (int x = place.x * size / 256; x < right; x++) if (sheet.getPixelRGBA(x, y) >>> 24 != 0) return true;
        }
        return false;
    }

    /** {@link LegacyGuiTextures#tradingSheet} of the packs' art. */
    private static NativeImage trading() {
        String window = "textures/gui/container/villager.png";
        // a square picture has the layout of before 1.14, when the sheet was not yet twice as wide as high: it is the old sheet itself
        NativeImage packs = SheetArt.image(SheetArt.textureBytes(window));
        if (packs != null && packs.getWidth() == packs.getHeight()) return packs;
        if (packs != null) packs.close();
        return SheetArt.compose(256, 256, 1, sheet -> {
            sheet.putArea(window, 0, 0, 4, 166, 0, 0, 4, 166);
            sheet.putArea(window, 104, 0, 172, 166, 4, 0, 172, 166);
            sheet.putArea(window, 110, 20, 0, 0, 4, 18, 168, 64);
            sheet.putArea(window, 130, 31, 116, 30, 30, 47, 116, 30);
            sheet.putArea(window, 184, 36, 27, 18, 84, 22, 27, 18);
            sheet.put("container/villager/out_of_stock", 212, 0);
            String[] arrows = {"recipe_book/page_forward", "recipe_book/page_backward"};
            for (int row = 0; row < arrows.length; row++) {
                sheet.put(arrows[row], 176, 19 * row + 1);
                sheet.put(arrows[row] + "_highlighted", 188, 19 * row + 1);
                sheet.put(arrows[row], 200, 19 * row + 1);
            }
            // the third arrow of each row, darkened: there is no further trade
            sheet.then((image, scale) -> {
                for (int y = 0; y < 38 * scale; y++) for (int x = 200 * scale; x < 212 * scale; x++) {
                    int c = image.getPixelRGBA(x, y);
                    image.setPixelRGBA(x, y, c & 0xFF000000 | (c >> 1 & 0x7F7F7F));
                }
            });
        });
    }
}
