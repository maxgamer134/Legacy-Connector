package org.kylebeep.legacyconnector.core.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.LoggerFactory;

/**
 * Vanilla pictures of 1.13 to 1.20.1 that 1.21.1 no longer has under their name, served from the generated asset pack: GUI sheets 1.20.2 split into
 * sprites are put together again (recipe book button, check box, boss bars, server and world list, ...), and files that only moved are copies of the
 * new one. Mods name these files and blit the old coordinates; without them they draw the missing texture or a black square.
 *
 * <p>The positions come from a pixel comparison of the 1.20.1 and 1.16.5 client with the 1.21.1 sprites. {@code icons.png} has its own class
 * ({@link LegacyGuiIcons}); {@code widgets.png}, {@code toasts.png}, the creative tabs and the bundle are composed when they are bound
 * ({@code LegacyGuiSheets}). {@code stream_indicator.png} has no successor and stays missing.
 */
public final class LegacySplitSheets {
    private LegacySplitSheets() {}

    /**
     * One picture on a sheet: a texture (path under {@code textures/}, without {@code .png}) of {@code width} x {@code height} pixels, the part of it
     * that is used ({@code sx}, {@code sy}, {@code sw}, {@code sh}) and where that part goes ({@code x}, {@code y}, {@code w}, {@code h}).
     */
    record Part(String texture, int width, int height, int sx, int sy, int sw, int sh, int x, int y, int w, int h) {}

    /** A sheet under {@code textures/}, without {@code .png}. Later parts are drawn over earlier ones. */
    record Sheet(String path, int width, int height, List<Part> parts) {
        private Sheet(String path, int width, int height) {
            this(path, width, height, new ArrayList<>());
        }

        /** A whole GUI sprite. */
        private Sheet add(String sprite, int x, int y, int w, int h) {
            return part("gui/sprites/" + sprite, w, h, 0, 0, w, h, x, y, w, h);
        }

        /** A sprite and its highlighted form at a second place. */
        private Sheet button(String sprite, int x, int y, int hx, int hy, int w, int h) {
            return add(sprite, x, y, w, h).add(sprite + "_highlighted", hx, hy, w, h);
        }

        private Sheet part(String texture, int width, int height, int sx, int sy, int sw, int sh, int x, int y, int w, int h) {
            parts.add(new Part(texture, width, height, sx, sy, sw, sh, x, y, w, h));
            return this;
        }
    }

    /** The villagers of 1.13.2 and older had one picture per profession: old name to today's profession. */
    private static final Map<String, String> PROFESSIONS = Map.of("farmer", "farmer", "librarian", "librarian", "priest", "cleric", "smith", "armorer",
            "butcher", "butcher");

    /** The plain zombie villager in the layout of 1.9 to 1.13 (path under {@code textures/}). */
    public static final String ZOMBIE_VILLAGER = "entity/legacy/zombie_villager";

    /** The ender dragon, alive and dissolving, with the undersides of its wings (paths under {@code textures/}). */
    public static final String DRAGON = "entity/legacy/dragon", DRAGON_EXPLODING = "entity/legacy/dragon_exploding";

    /** The inventory's picture as it was up to 1.12.2; the game's own file kept its name and lost the lower part ({@link #inventory}). */
    private static final String INVENTORY = "gui/container/legacy_inventory";

    /** {@link #INVENTORY} as a texture: what legacy code gets when it binds {@code textures/gui/container/inventory.png}. */
    public static final net.minecraft.resources.ResourceLocation LEGACY_INVENTORY =
            net.minecraft.resources.ResourceLocation.withDefaultNamespace("textures/" + INVENTORY + ".png");

    /** The effects by their icon's cell, eight to a row ({@code Potion.setIconIndex(x, y)}, the same in 1.7.10 and 1.12.2). */
    private static final List<String> EFFECT_CELLS = List.of("speed", "slowness", "haste", "mining_fatigue", "strength", "weakness", "poison", "regeneration",
            "invisibility", "hunger", "jump_boost", "nausea", "night_vision", "blindness", "resistance", "fire_resistance",
            "water_breathing", "wither", "absorption", "levitation", "glowing", "luck", "unluck", "health_boost");

    private static final Map<String, Sheet> SHEETS = build();

    /** Files that moved: old path to new path, under {@code textures/}. */
    static final Map<String, String> MOVED = moved(
            "gui/options_background", "block/dirt",
            "entity/steve", "entity/player/wide/steve",
            "entity/alex", "entity/player/slim/alex",
            "misc/enchanted_item_glint", "misc/enchanted_glint_item",
            "entity/arrow", "entity/projectiles/arrow",
            "entity/squid", "entity/squid/squid",
            "entity/iron_golem", "entity/iron_golem/iron_golem",
            "entity/sign", "entity/signs/oak",
            "entity/cow/mooshroom", "entity/cow/red_mooshroom",
            // the piglins' own cut of leather armor in 1.16
            "models/armor/piglin_leather_layer_1", "models/armor/leather_layer_1",
            "models/armor/piglin_leather_layer_1_overlay", "models/armor/leather_layer_1_overlay");

    private static Map<String, String> moved(String... pairs) {
        Map<String, String> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put(pairs[i], pairs[i + 1]);
        return Collections.unmodifiableMap(out);
    }


    static Map<String, Sheet> sheets() {
        return SHEETS;
    }

    private static Map<String, Sheet> build() {
        List<Sheet> all = new ArrayList<>();
        PROFESSIONS.forEach((old, now) -> {
            all.add(villager("villager", old, now));
            all.add(zombieVillager("entity/zombie_villager/zombie_" + old, List.of("zombie_villager", "type/plains", "profession/" + now)));
        });
        all.add(zombieVillager(ZOMBIE_VILLAGER, List.of("zombie_villager")));
        all.add(dragon(DRAGON, "entity/enderdragon/dragon"));
        all.add(dragon(DRAGON_EXPLODING, "entity/enderdragon/dragon_exploding"));
        // 1.6 to 1.8: a zombie with the villager's head below it
        all.add(new Sheet("entity/zombie/zombie_villager", 64, 64).part("entity/zombie/zombie", 64, 64, 0, 0, 64, 32, 0, 0, 64, 32)
                .part("entity/zombie_villager/zombie_villager", 64, 64, 0, 0, 32, 18, 0, 32, 32, 18));
        all.add(new Sheet("gui/recipe_button", 256, 256).button("recipe_book/button", 0, 0, 0, 19, 20, 18));
        all.add(recipeBook());
        all.add(inventory());
        all.add(new Sheet("gui/checkbox", 64, 64).button("widget/checkbox", 0, 0, 20, 0, 20, 20)
                .button("widget/checkbox_selected", 0, 20, 20, 20, 20, 20));
        all.add(bars());
        all.add(moveButtons(new Sheet("gui/server_selection", 256, 256).button("server_list/join", 0, 0, 0, 32, 32, 32), 64));
        all.add(moveButtons(new Sheet("gui/resource_packs", 256, 256).button("transferable_list/select", 0, 0, 0, 32, 32, 32), 79));
        all.add(new Sheet("gui/world_selection", 256, 256).button("world_list/join", 0, 0, 0, 32, 32, 32)
                .button("world_list/marked_join", 32, 0, 32, 32, 32, 32).button("world_list/warning", 64, 0, 64, 32, 32, 32)
                .button("world_list/error", 96, 0, 96, 32, 32, 32));
        all.add(slider());
        all.add(accessibility());
        all.add(new Sheet("gui/container/villager2", 512, 256).part("gui/container/villager", 512, 256, 0, 0, 512, 256, 0, 0, 512, 256)
                .add("container/villager/out_of_stock", 311, 0, 28, 21).add("container/villager/trade_arrow", 15, 171, 10, 9)
                .add("container/villager/trade_arrow_out_of_stock", 25, 171, 10, 9).add("container/villager/discount_strikethrough", 0, 176, 9, 2)
                .add("container/villager/experience_bar_result", 0, 181, 102, 5).add("container/villager/experience_bar_background", 0, 186, 102, 5)
                .add("container/villager/experience_bar_current", 0, 191, 102, 5).add("container/villager/scroller", 0, 199, 6, 27)
                .add("container/villager/scroller_disabled", 6, 199, 6, 27));
        all.add(advancementTabs());
        all.add(advancementWidgets());
        all.add(new Sheet("gui/container/stats_icons", 128, 128).add("container/slot", 0, 0, 18, 18).add("statistics/sort_down", 18, 0, 18, 18)
                .add("statistics/sort_up", 36, 0, 18, 18).add("statistics/header", 0, 18, 18, 18).add("statistics/item_crafted", 18, 18, 18, 18)
                .add("statistics/item_used", 36, 18, 18, 18).add("statistics/block_mined", 54, 18, 18, 18)
                .add("statistics/item_broken", 72, 18, 18, 18).add("statistics/item_picked_up", 90, 18, 18, 18)
                .add("statistics/item_dropped", 108, 18, 18, 18));
        all.add(new Sheet("gui/spectator_widgets", 256, 256).add("spectator/teleport_to_player", 0, 0, 16, 16)
                .add("spectator/teleport_to_team", 16, 0, 16, 16).add("spectator/close", 128, 0, 16, 16)
                .add("spectator/scroll_left", 144, 0, 16, 16).add("spectator/scroll_right", 160, 0, 16, 16));
        all.add(new Sheet("gui/social_interactions", 256, 256).add("social_interactions/background", 1, 1, 236, 34).add("icon/search", 243, 1, 12, 12)
                .button("social_interactions/mute_button", 0, 38, 0, 58, 20, 20).button("social_interactions/unmute_button", 20, 38, 20, 58, 20, 20));
        all.add(new Sheet("gui/report_button", 64, 64).button("social_interactions/report_button", 0, 0, 0, 20, 20, 20)
                .add("social_interactions/report_button_disabled", 0, 40, 20, 20));
        all.add(new Sheet("gui/chat_tags", 32, 32).add("icon/chat_modified", 0, 0, 9, 9));
        all.add(new Sheet("gui/checkmark", 9, 8).add("icon/checkmark", 0, 0, 9, 8));
        all.add(new Sheet("gui/info_icon", 20, 20).add("icon/info", 0, 0, 20, 20));
        all.add(new Sheet("gui/unseen_notification", 10, 10).add("icon/unseen_notification", 0, 0, 10, 10));
        Map<String, Sheet> out = new LinkedHashMap<>();
        for (Sheet sheet : all) out.put(sheet.path(), sheet);
        return Collections.unmodifiableMap(out);
    }

    /**
     * The recipe book: 1.21.1 kept the file with the book alone, so the whole sheet has a name of its own ({@code StateSheet1201} gives it to mods).
     * Buttons have their pressed form to the right and the highlighted one below.
     */
    private static Sheet recipeBook() {
        return new Sheet("gui/legacy_recipe_book", 256, 256).part("gui/recipe_book", 256, 256, 0, 0, 256, 256, 0, 0, 256, 256)
                .add("recipe_book/tab", 153, 2, 35, 27).add("recipe_book/tab_selected", 188, 2, 35, 27)
                .button("recipe_book/filter_disabled", 152, 41, 152, 59, 26, 16).button("recipe_book/filter_enabled", 180, 41, 180, 59, 26, 16)
                .button("recipe_book/furnace_filter_disabled", 152, 182, 152, 200, 26, 16)
                .button("recipe_book/furnace_filter_enabled", 180, 182, 180, 200, 26, 16)
                .button("recipe_book/crafting_overlay", 152, 78, 152, 104, 24, 24).button("recipe_book/crafting_overlay_disabled", 178, 78, 178, 104, 24, 24)
                .button("recipe_book/furnace_overlay", 152, 130, 152, 156, 24, 24).button("recipe_book/furnace_overlay_disabled", 178, 130, 178, 156, 24, 24)
                .button("recipe_book/page_forward", 1, 208, 1, 226, 12, 17).button("recipe_book/page_backward", 14, 208, 14, 226, 12, 17)
                .add("recipe_book/slot_craftable", 29, 206, 25, 25).add("recipe_book/slot_uncraftable", 54, 206, 25, 25)
                .add("recipe_book/slot_many_craftable", 29, 231, 25, 25).add("recipe_book/slot_many_uncraftable", 54, 231, 25, 25)
                .add("recipe_book/overlay_recipe", 82, 208, 32, 32);
    }

    /** The inventory with what stood below it up to 1.12.2: the panel behind an effect and the effects' icons, which mods draw by their cell. */
    private static Sheet inventory() {
        Sheet sheet = new Sheet(INVENTORY, 256, 256).part("gui/container/inventory", 256, 256, 0, 0, 256, 256, 0, 0, 256, 256)
                .add("container/inventory/effect_background_large", 0, 166, 120, 32);
        for (int i = 0; i < EFFECT_CELLS.size(); i++) {
            sheet.part("mob_effect/" + EFFECT_CELLS.get(i), 18, 18, 0, 0, 18, 18, i % 8 * 18, 198 + i / 8 * 18, 18, 18);
        }
        return sheet;
    }

    /** The leave and the two move arrows the server list and the resource pack list share. */
    private static Sheet moveButtons(Sheet sheet, int x) {
        return sheet.button("transferable_list/unselect", 32, 0, 32, 32, 32, 32).button("server_list/move_down", x, 0, x, 32, 32, 32)
                .button("server_list/move_up", x + 32, 0, x + 32, 32, 32, 32);
    }

    /** One pair of rows (background, progress) per color, then per notch overlay from row 80. */
    private static Sheet bars() {
        Sheet sheet = new Sheet("gui/bars", 256, 256);
        List<String> rows = List.of("pink", "blue", "red", "green", "yellow", "purple", "white", "", "notched_6", "notched_10", "notched_12", "notched_20");
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).isEmpty()) continue;
            sheet.add("boss_bar/" + rows.get(i) + "_background", 0, i * 10, 182, 5).add("boss_bar/" + rows.get(i) + "_progress", 0, i * 10 + 5, 182, 5);
        }
        return sheet;
    }

    /** 1.19.4's slider: the track, highlighted track, handle and highlighted handle as 200 x 20 rows (the handle was drawn from its left and right end). */
    private static Sheet slider() {
        Sheet sheet = new Sheet("gui/slider", 256, 256).button("widget/slider", 0, 0, 0, 20, 200, 20);
        int y = 40;
        for (String handle : List.of("gui/sprites/widget/slider_handle", "gui/sprites/widget/slider_handle_highlighted")) {
            sheet.part(handle, 8, 20, 0, 0, 4, 20, 0, y, 4, 20).part(handle, 8, 20, 3, 0, 1, 20, 4, y, 192, 20)
                    .part(handle, 8, 20, 4, 0, 4, 20, 196, y, 4, 20);
            y += 20;
        }
        return sheet;
    }

    /** The 20 x 20 accessibility button and its highlighted form: the button frame with the icon on it. */
    private static Sheet accessibility() {
        Sheet sheet = new Sheet("gui/accessibility", 32, 64);
        int y = 0;
        for (String button : List.of("gui/sprites/widget/button", "gui/sprites/widget/button_highlighted")) {
            sheet.part(button, 200, 20, 0, 0, 10, 20, 0, y, 10, 20).part(button, 200, 20, 190, 0, 10, 20, 10, y, 10, 20)
                    .add("icon/accessibility", 2, y + 2, 15, 15);
            y += 20;
        }
        return sheet;
    }

    /** The advancement screen's tabs: above and below the window (28 x 32), left and right of it (32 x 28), the selected ones a row below. */
    private static Sheet advancementTabs() {
        Sheet sheet = new Sheet("gui/advancements/tabs", 256, 256);
        String[][] sides = {{"above_left", "above_middle", "above_right", "below_left", "below_middle", "below_right"},
                {"left_top", "left_middle", "left_bottom", "right_top", "right_middle", "right_bottom"}};
        for (int i = 0; i < 6; i++) {
            sheet.add("advancements/tab_" + sides[0][i], i * 28, 0, 28, 32).add("advancements/tab_" + sides[0][i] + "_selected", i * 28, 32, 28, 32);
            sheet.add("advancements/tab_" + sides[1][i], i * 32, 64, 32, 28).add("advancements/tab_" + sides[1][i] + "_selected", i * 32, 92, 32, 28);
        }
        return sheet;
    }

    private static Sheet advancementWidgets() {
        Sheet sheet = new Sheet("gui/advancements/widgets", 256, 256).add("advancements/box_obtained", 0, 0, 200, 26)
                .add("advancements/box_unobtained", 0, 26, 200, 26).add("advancements/title_box", 0, 52, 200, 26);
        int x = 0;
        for (String frame : List.of("task", "challenge", "goal")) {
            sheet.add("advancements/" + frame + "_frame_obtained", x, 128, 26, 26).add("advancements/" + frame + "_frame_unobtained", x, 154, 26, 26);
            x += 26;
        }
        return sheet;
    }

    /** An old villager picture: the villager, the clothes of the plains and those of the profession, which 1.14 draws as three layers of one model. */
    private static Sheet villager(String kind, String old, String profession) {
        Sheet sheet = new Sheet("entity/" + kind + "/" + old, 64, 64);
        for (String layer : List.of(kind, "type/plains", "profession/" + profession)) {
            sheet.part("entity/" + kind + "/" + layer, 64, 64, 0, 0, 64, 64, 0, 0, 64, 64);
        }
        return sheet;
    }

    /**
     * A zombie villager's picture as 1.9 to 1.13 had it. 1.14 kept the file name of the plain one, so that sheet has a name of its own. The arms lay at
     * (44, 38), where the new picture has nothing; it has them at (44, 22). The brim of the new hat is left out.
     */
    private static Sheet zombieVillager(String path, List<String> layers) {
        Sheet sheet = new Sheet(path, 64, 64);
        for (String layer : layers) {
            String texture = "entity/zombie_villager/" + layer;
            sheet.part(texture, 64, 64, 0, 0, 64, 22, 0, 0, 64, 22).part(texture, 64, 64, 0, 22, 44, 16, 0, 22, 44, 16)
                    .part(texture, 64, 64, 0, 38, 28, 26, 0, 38, 28, 26).part(texture, 64, 64, 44, 22, 16, 16, 44, 38, 16, 16);
        }
        return sheet;
    }

    /**
     * The old dragon model draws the skin of a wing as a flat box with culling on: from below one sees the box's own underside, at (56, 88) and (56, 144).
     * The old picture had the wing there a second time, today's leaves it empty. The copy lies under the whole picture, so that a resource pack that still
     * paints the underside keeps its own. The dissolving picture had another pattern there than on top; it dissolves like the top here.
     */
    private static Sheet dragon(String path, String texture) {
        return new Sheet(path, 256, 256).part(texture, 256, 256, 0, 88, 56, 112, 56, 88, 56, 112).part(texture, 256, 256, 0, 0, 256, 256, 0, 0, 256, 256);
    }

    /**
     * The sheet from the textures {@code read} returns (PNG bytes by path under {@code textures/}, null when missing). A texture of a high resolution
     * pack is scaled to its place, a missing one leaves its place as it is.
     */
    static byte[] compose(Sheet sheet, Function<String, byte[]> read) throws IOException {
        return compose(sheet, read, 1);
    }

    /** The inventory's sheet, as fine as the inventory's own picture (a high resolution pack): whole screens are drawn from it. */
    static byte[] inventory(Function<String, byte[]> read) throws IOException {
        byte[] png = read.apply("gui/container/inventory");
        BufferedImage own = png == null ? null : ImageIO.read(new ByteArrayInputStream(png));
        return compose(SHEETS.get(INVENTORY), read, own == null ? 1 : Math.clamp(own.getWidth() / 256, 1, 8));
    }

    private static byte[] compose(Sheet sheet, Function<String, byte[]> read, int scale) throws IOException {
        BufferedImage out = new BufferedImage(sheet.width() * scale, sheet.height() * scale, BufferedImage.TYPE_INT_ARGB);
        for (Part p : sheet.parts()) {
            byte[] png = read.apply(p.texture());
            BufferedImage image = png == null ? null : ImageIO.read(new ByteArrayInputStream(png));
            if (image == null) continue;
            // an animated texture is a vertical strip of frames: its first frame
            int height = Math.min(image.getHeight(), Math.max(1, image.getWidth() * p.height() / p.width()));
            int w = p.w() * scale, h = p.h() * scale;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = image.getRGB((p.sx() * scale + x * p.sw() / p.w()) * image.getWidth() / (p.width() * scale),
                            (p.sy() * scale + y * p.sh() / p.h()) * height / (p.height() * scale));
                    int ox = p.x() * scale + x, oy = p.y() * scale + y;
                    if (argb >>> 24 != 0) out.setRGB(ox, oy, over(argb, out.getRGB(ox, oy)));
                }
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return bytes.toByteArray();
    }

    /** A pixel drawn over another one; onto an empty one it is kept exactly. */
    private static int over(int top, int below) {
        int a = top >>> 24;
        if (a == 255 || below >>> 24 == 0) return top;
        int rest = (below >>> 24) * (255 - a) / 255;
        int alpha = a + rest;
        int argb = alpha << 24;
        for (int shift = 0; shift <= 16; shift += 8) argb |= ((top >> shift & 255) * a + (below >> shift & 255) * rest) / alpha << shift;
        return argb;
    }

    /** Adds the sheets and the moved files to the generated asset pack (client). */
    public static void register() {
        GeneratedPack.addLateContributor((type, out) -> {
            if (type == PackType.CLIENT_RESOURCES) contribute(out);
        });
    }

    /** A mod that ships one of the files keeps its own. */
    static void contribute(Map<String, Supplier<byte[]>> out) {
        for (Sheet sheet : SHEETS.values()) {
            out.putIfAbsent(file(sheet.path()), () -> {
                try {
                    return sheet.path().equals(INVENTORY) ? inventory(LegacyGuiIcons::texture) : compose(sheet, LegacyGuiIcons::texture);
                } catch (IOException | RuntimeException e) {
                    LoggerFactory.getLogger("LegacyConnector/Textures").warn("The legacy GUI sheet {} could not be put together", sheet.path(), e);
                    throw new java.io.UncheckedIOException(e instanceof IOException io ? io : new IOException(e));
                }
            });
        }
        MOVED.forEach((old, now) -> out.putIfAbsent(file(old), () -> {
            byte[] png = LegacyGuiIcons.texture(now);
            if (png == null) throw new java.io.UncheckedIOException(new java.io.FileNotFoundException(file(now)));
            return png;
        }));
        out.putIfAbsent(file("gui/light_dirt_background"), () -> {
            try {
                return darkDirt(LegacyGuiIcons.texture("block/dirt"));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        LegacyChestSheets.contribute(out);
        LegacyHorseSheets.contribute(out);
        LegacyGlintPicture.contribute(out);
    }

    /** 1.20.1's dark tile behind the tabs of a menu: the dirt block at 30 percent. */
    static byte[] darkDirt(byte[] dirt) throws IOException {
        BufferedImage in = ImageIO.read(new ByteArrayInputStream(dirt));
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) {
            for (int x = 0; x < in.getWidth(); x++) {
                int c = in.getRGB(x, y);
                out.setRGB(x, y, c & 0xFF000000 | (c >> 16 & 255) * 3 / 10 << 16 | (c >> 8 & 255) * 3 / 10 << 8 | (c & 255) * 3 / 10);
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return bytes.toByteArray();
    }

    static String file(String path) {
        return "assets/minecraft/textures/" + path + ".png";
    }
}
