package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** The removed vanilla GUI sheets put together from the 1.21.1 sprites, at the places 1.16-1.20.1 code blits, and the vanilla files that moved. */
class LegacySplitSheetsTest {
    /** Which texture covers a pixel of the composed sheet; every texture is a single color, at twice its size (a high resolution pack). */
    private static String at(String path, int x, int y) throws IOException {
        LegacySplitSheets.Sheet sheet = LegacySplitSheets.sheets().get(path);
        Map<String, Integer> colors = new HashMap<>();
        Map<String, LegacySplitSheets.Part> parts = new HashMap<>();
        for (LegacySplitSheets.Part p : sheet.parts()) {
            if (parts.putIfAbsent(p.texture(), p) == null) colors.put(p.texture(), 0xFF000000 | (colors.size() + 1));
        }
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(LegacySplitSheets.compose(sheet,
                name -> solid(parts.get(name).width() * 2, parts.get(name).height() * 2, colors.get(name)))));
        assertEquals(sheet.width(), image.getWidth());
        assertEquals(sheet.height(), image.getHeight());
        int color = image.getRGB(x, y);
        return colors.entrySet().stream().filter(e -> e.getValue() == color).map(e -> e.getKey().replace("gui/sprites/", "")).findFirst().orElse("");
    }

    private static byte[] solid(int width, int height, int argb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) image.setRGB(x, y, argb);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    @Test
    void spritesLandWhereLegacyCodeBlitsThem() throws IOException {
        // ImageButton(x, y, 20, 18, 0, 0, 19, recipe_button.png)
        assertEquals("recipe_book/button", at("gui/recipe_button", 19, 17));
        assertEquals("", at("gui/recipe_button", 0, 18));
        assertEquals("recipe_book/button_highlighted", at("gui/recipe_button", 0, 19));
        // StateSwitchingButton.initTextureValues(152, 41, 28, 18): pressed to the right, under the mouse below; the tab at (153, 2, 35, 0)
        assertEquals("recipe_book/filter_enabled_highlighted", at("gui/legacy_recipe_book", 180, 59));
        assertEquals("recipe_book/tab_selected", at("gui/legacy_recipe_book", 188, 2));
        assertEquals("gui/recipe_book", at("gui/legacy_recipe_book", 1, 1));
        // Checkbox: u 20 when focused, v 20 when selected, on a 64 pixel sheet
        assertEquals("widget/checkbox_highlighted", at("gui/checkbox", 20, 0));
        assertEquals("widget/checkbox_selected", at("gui/checkbox", 0, 20));
        // BossHealthOverlay: v = color * 10 (+ 5 progress), 80 + (overlay - 1) * 10
        assertEquals("boss_bar/blue_progress", at("gui/bars", 100, 15));
        assertEquals("boss_bar/white_background", at("gui/bars", 0, 60));
        assertEquals("boss_bar/notched_20_progress", at("gui/bars", 181, 119));
        // the server list's move up arrow at 96, the resource pack list's at 111
        assertEquals("server_list/move_up", at("gui/server_selection", 96, 0));
        assertEquals("server_list/move_up_highlighted", at("gui/resource_packs", 111, 32));
        assertEquals("world_list/error_highlighted", at("gui/world_selection", 127, 63));
        // the handle row is drawn from its left and right 4 pixels
        assertEquals("widget/slider_handle", at("gui/slider", 199, 59));
        assertEquals("widget/slider_highlighted", at("gui/slider", 0, 20));
        assertEquals("icon/accessibility", at("gui/accessibility", 10, 30));
        assertEquals("gui/container/villager", at("gui/container/villager2", 511, 255));
        assertEquals("container/villager/scroller_disabled", at("gui/container/villager2", 6, 199));
        assertEquals("advancements/goal_frame_unobtained", at("gui/advancements/widgets", 52, 154));
        assertEquals("advancements/tab_right_bottom_selected", at("gui/advancements/tabs", 160, 92));
    }

    @Test
    void theInventoryHasItsEffectIconsAtTheirOldCells() throws IOException {
        // InventoryEffectRenderer: the panel at (0, 166), an icon at (index % 8 * 18, 198 + index / 8 * 18)
        String sheet = "gui/container/legacy_inventory";
        assertEquals("gui/container/inventory", at(sheet, 175, 165));
        assertEquals("container/inventory/effect_background_large", at(sheet, 119, 197));
        assertEquals("mob_effect/haste", at(sheet, 2 * 18, 198));
        assertEquals("mob_effect/fire_resistance", at(sheet, 7 * 18 + 17, 198 + 18 + 17));
        assertEquals("mob_effect/wither", at(sheet, 18, 198 + 36));
        assertEquals("mob_effect/health_boost", at(sheet, 7 * 18, 198 + 36));
        // as fine as the inventory of a high resolution pack
        BufferedImage fine = ImageIO.read(new ByteArrayInputStream(LegacySplitSheets.inventory(name -> name.equals("gui/container/inventory") ? solid(1024, 1024, 0xFF000001)
                : name.equals("mob_effect/haste") ? solid(18, 18, 0xFF000002) : null)));
        assertEquals(1024, fine.getWidth());
        assertEquals(0xFF000001, fine.getRGB(36 * 4 - 1, 198 * 4));
        assertEquals(0xFF000002, fine.getRGB(36 * 4, 198 * 4));
        assertEquals(0xFF000002, fine.getRGB(54 * 4 - 1, 216 * 4 - 1));
        assertEquals(0xFF000001, fine.getRGB(54 * 4, 216 * 4 - 1));
    }

    @Test
    void partsStayOnTheirSheetAndInTheirTexture() {
        for (LegacySplitSheets.Sheet sheet : LegacySplitSheets.sheets().values()) {
            for (LegacySplitSheets.Part p : sheet.parts()) {
                assertTrue(p.x() >= 0 && p.y() >= 0 && p.x() + p.w() <= sheet.width() && p.y() + p.h() <= sheet.height(), sheet.path() + " " + p);
                assertTrue(p.sx() >= 0 && p.sy() >= 0 && p.sx() + p.sw() <= p.width() && p.sy() + p.sh() <= p.height(), sheet.path() + " " + p);
            }
        }
    }

    @Test
    void aSeeThroughPartKeepsWhatIsBelowIt() throws IOException {
        LegacySplitSheets.Sheet sheet = LegacySplitSheets.sheets().get("gui/accessibility");
        byte[] png = LegacySplitSheets.compose(sheet, name -> name.contains("icon/") ? solid(15, 15, 0) : solid(200, 20, 0xFF123456));
        assertEquals(0xFF123456, ImageIO.read(new ByteArrayInputStream(png)).getRGB(10, 10));
    }

    /** The pictures of 1.9 to 1.12: arms at (44, 38), of 1.6 to 1.8: a zombie with the villager's head at (0, 32). */
    @Test
    void aZombieVillagerHasItsArmsWhereTheOldModelLooks() throws IOException {
        for (String path : List.of("entity/zombie_villager/zombie_farmer", LegacySplitSheets.ZOMBIE_VILLAGER)) {
            byte[] png = LegacySplitSheets.compose(LegacySplitSheets.sheets().get(path), name -> name.endsWith("/zombie_villager") ? marked() : null);
            BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(png));
            assertEquals(0xFFAA0000, sheet.getRGB(44, 42), path);
            assertEquals(0xFFAA0000, sheet.getRGB(59, 53), path);
            assertEquals(0xFF0000AA, sheet.getRGB(16, 26), "body " + path);
            assertEquals(0, sheet.getRGB(40, 60), "no brim " + path);
        }
        assertEquals("entity/zombie/zombie", at("entity/zombie/zombie_villager", 40, 20));
        assertEquals("entity/zombie_villager/zombie_villager", at("entity/zombie/zombie_villager", 8, 40));
        assertEquals("", at("entity/zombie/zombie_villager", 0, 50));
    }

    /** The skin of the old model's wings has a picture of its own from below; a pack that paints it keeps it. */
    @Test
    void theDragonsWingsHaveAnUnderside() throws IOException {
        for (String path : List.of(LegacySplitSheets.DRAGON, LegacySplitSheets.DRAGON_EXPLODING)) {
            BufferedImage today = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
            today.setRGB(10, 90, 0xFF112233);
            today.setRGB(20, 190, 0xFF445566);
            today.setRGB(30, 150, 0xFF778899);
            today.setRGB(86, 150, 0xFFABCDEF);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            ImageIO.write(today, "png", bytes);
            BufferedImage sheet = ImageIO.read(new ByteArrayInputStream(LegacySplitSheets.compose(LegacySplitSheets.sheets().get(path), name -> bytes.toByteArray())));
            assertEquals(0xFF112233, sheet.getRGB(10, 90), path);
            assertEquals(0xFF112233, sheet.getRGB(66, 90), path);
            assertEquals(0xFF445566, sheet.getRGB(76, 190), path);
            assertEquals(0xFFABCDEF, sheet.getRGB(86, 150), "a pack's own " + path);
        }
    }

    /** Red arms at (44, 22), a green brim at (30, 47), the rest blue. */
    private static byte[] marked() {
        BufferedImage image = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) image.setRGB(x, y, x >= 44 && x < 60 && y >= 22 && y < 38 ? 0xFFAA0000 : x >= 30 && y >= 47 ? 0xFF00AA00 : 0xFF0000AA);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out.toByteArray();
    }

    @Test
    void theOldTabTileIsDarkDirt() throws IOException {
        int c = ImageIO.read(new ByteArrayInputStream(LegacySplitSheets.darkDirt(solid(16, 16, 0xFF866042)))).getRGB(3, 3);
        assertEquals(0xFF281C13, c);
    }

    @Test
    void aFileAModShipsIsKept() {
        Supplier<byte[]> own = () -> new byte[0];
        String bars = LegacySplitSheets.file("gui/bars");
        Map<String, Supplier<byte[]>> out = new HashMap<>(Map.of(bars, own));
        LegacySplitSheets.contribute(out);
        assertSame(own, out.get(bars));
        assertEquals(LegacySplitSheets.sheets().size() + LegacySplitSheets.MOVED.size() + 1 + 7 + LegacyHorseSheets.NAMES.size() + 2, out.size());
    }

    @Test
    void everyTextureExistsInTheGameWithItsSize() throws IOException {
        // the game's assets are on the test classpath in the development environment; skip where they are not
        Assumptions.assumeTrue(getClass().getResource("/assets/minecraft/textures/gui/sprites/hud/food_full.png") != null, "no game assets on the classpath");
        List<String> wrong = new ArrayList<>();
        for (LegacySplitSheets.Sheet sheet : LegacySplitSheets.sheets().values()) {
            if (getClass().getResource("/" + LegacySplitSheets.file(sheet.path())) != null) wrong.add("still in the game: " + sheet.path());
            for (LegacySplitSheets.Part p : sheet.parts()) {
                var file = getClass().getResource("/" + LegacySplitSheets.file(p.texture()));
                BufferedImage image = file == null ? null : ImageIO.read(file);
                if (image == null || image.getWidth() != p.width() || image.getHeight() != p.height()) wrong.add(p.texture());
            }
        }
        for (String now : LegacySplitSheets.MOVED.values()) if (getClass().getResource("/" + LegacySplitSheets.file(now)) == null) wrong.add(now);
        assertEquals(List.of(), wrong);
    }
}
