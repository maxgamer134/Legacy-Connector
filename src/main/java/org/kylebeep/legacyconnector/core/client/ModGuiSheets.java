package org.kylebeep.legacyconnector.core.client;

import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.slf4j.LoggerFactory;

/**
 * A mod's own look for the game's buttons, hotbar and bars. Until 1.20.1 these were on two sheets, {@code textures/gui/widgets.png} and
 * {@code icons.png}, and a mod changed them by shipping the file under {@code assets/minecraft}. The game reads GUI sprites now and never opens such a
 * sheet, so the parts the mod painted are cut out and served as the sprites of today, from the generated asset pack: a resource pack the player
 * selects still wins, as it did over the mod. A part that is Minecraft's own old art stays as the game has it now. Of several mods with the same sheet
 * the last loaded one has it, whole, as in the old game.
 */
public final class ModGuiSheets {
    private ModGuiSheets() {}

    private static final String FOLDER = "assets/minecraft/textures/gui/";
    private static final String FINGERPRINTS = "/legacyconnector/legacy/gui-sheet-fingerprints.txt";
    /** Both sheets are 256 x 256, or a multiple of it. */
    private static final int SIZE = 256;

    /** The parts of {@code widgets.png}. The slider's groove was the disabled button; its handle is put together from the button's two ends. */
    static List<LegacyGuiIcons.Cell> widgets() {
        List<LegacyGuiIcons.Cell> cells = new ArrayList<>();
        cells.add(new LegacyGuiIcons.Cell("hud/hotbar", 0, 0, 182, 22));
        cells.add(new LegacyGuiIcons.Cell("hud/hotbar_selection", 0, 22, 24, 23));
        cells.add(new LegacyGuiIcons.Cell("widget/button_disabled", 0, 46, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("widget/slider", 0, 46, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("widget/slider_highlighted", 0, 46, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("widget/button", 0, 66, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("widget/slider_handle", 0, 66, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("widget/button_highlighted", 0, 86, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("widget/slider_handle_highlighted", 0, 86, 200, 20));
        cells.add(new LegacyGuiIcons.Cell("hud/hotbar_offhand_left", 24, 22, 29, 24));
        cells.add(new LegacyGuiIcons.Cell("hud/hotbar_offhand_right", 53, 22, 29, 24));
        String[] states = {"", "_highlighted", "_disabled"};
        for (int i = 0; i < states.length; i++) {
            cells.add(new LegacyGuiIcons.Cell("widget/locked_button" + states[i], 0, 146 + i * 20, 20, 20));
            cells.add(new LegacyGuiIcons.Cell("widget/unlocked_button" + states[i], 20, 146 + i * 20, 20, 20));
        }
        return cells;
    }

    /** The parts of {@code icons.png}, without the boss bar: its colours are several sprites now. */
    static List<LegacyGuiIcons.Cell> icons() {
        return LegacyGuiIcons.layout().stream().filter(c -> !c.sprite().startsWith("boss_bar/")).toList();
    }

    public static void register() {
        GeneratedPack.addLateContributor((type, out) -> {
            if (type != PackType.CLIENT_RESOURCES) return;
            contribute("widgets", widgets(), out);
            contribute("icons", icons(), out);
        });
    }

    private static void contribute(String sheet, List<LegacyGuiIcons.Cell> cells, Map<String, Supplier<byte[]>> out) {
        Path file = lastSheet(FOLDER + sheet + ".png");
        if (file == null) return;
        try (InputStream in = Files.newInputStream(file)) {
            BufferedImage image = ImageIO.read(in);
            Map<String, byte[]> files = image == null ? Map.of() : cut(sheet, image, cells, fingerprints());
            files.forEach((name, bytes) -> out.putIfAbsent(name, () -> bytes));
            LoggerFactory.getLogger("LegacyConnector/Textures").info("The textures/gui/{}.png of a legacy mod ({}) changes {} GUI sprite(s)", sheet, file,
                    files.keySet().stream().filter(n -> n.endsWith(".png")).count());
        } catch (IOException | RuntimeException e) {
            LoggerFactory.getLogger("LegacyConnector/Textures").warn("The textures/gui/{}.png of a legacy mod ({}) could not be read", sheet, file, e);
        }
    }

    /** The file of the last loaded translated jar that holds it: the old game asked its packs from the last one to the first. */
    private static Path lastSheet(String path) {
        var mods = net.neoforged.fml.ModList.get();
        if (mods == null) return null;
        Path last = null;
        for (var info : mods.getModFiles()) {
            Path root = org.kylebeep.legacyconnector.core.ModFileRoots.of(info.getFile());
            // written into every translated jar by the loader
            if (!Files.isRegularFile(root.resolve("META-INF/legacyconnector/provenance.json"))) continue;
            Path file = root.resolve(path);
            if (Files.isRegularFile(file)) last = file;
        }
        return last;
    }

    /** The sprites (and how they stretch) the sheet has a picture of its own for, by their path in a pack. */
    static Map<String, byte[]> cut(String sheet, BufferedImage image, List<LegacyGuiIcons.Cell> cells, Set<String> vanilla) throws IOException {
        Map<String, byte[]> out = new java.util.LinkedHashMap<>();
        int scale = image.getWidth() / SIZE;
        if (scale < 1 || image.getWidth() != scale * SIZE || image.getHeight() != image.getWidth()) return out;
        for (LegacyGuiIcons.Cell cell : cells) {
            int width = cell.width() * scale, height = cell.height() * scale;
            int[] pixels = image.getRGB(cell.x() * scale, cell.y() * scale, width, height, null, 0, width);
            boolean empty = true;
            for (int i = 0; i < pixels.length; i++) {
                if (pixels[i] >>> 24 == 0) pixels[i] = 0;
                else empty = false;
            }
            // nothing there: a part that came with a later version than the mod's
            if (empty || scale == 1 && vanilla.contains(line(sheet, cell, pixels))) continue;
            String meta = null;
            int cut = width;
            if (cell.sprite().startsWith("widget/slider_handle")) {
                // GuiSlider drew the first and the last four pixels of the button
                int half = 4 * scale;
                cut = 2 * half;
                int[] handle = new int[cut * height];
                for (int y = 0; y < height; y++) {
                    System.arraycopy(pixels, y * width, handle, y * cut, half);
                    System.arraycopy(pixels, (y + 1) * width - half, handle, y * cut + half, half);
                }
                pixels = handle;
                meta = nineSlice(8, 3);
            } else if (cell.width() == 200) {
                // the old button was its left half and its right half, whatever its width: a picture at either end stays whole
                meta = nineSlice(200, 99);
            }
            BufferedImage sprite = new BufferedImage(cut, height, BufferedImage.TYPE_INT_ARGB);
            sprite.setRGB(0, 0, cut, height, pixels, 0, cut);
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(sprite, "png", png);
            String name = FOLDER + "sprites/" + cell.sprite() + ".png";
            out.put(name, png.toByteArray());
            if (meta != null) out.put(name + ".mcmeta", meta.getBytes(StandardCharsets.UTF_8));
        }
        return out;
    }

    private static String nineSlice(int width, int side) {
        return "{\"gui\":{\"scaling\":{\"type\":\"nine_slice\",\"width\":" + width + ",\"height\":20,\"border\":{\"left\":" + side + ",\"top\":3,\"right\":" + side + ",\"bottom\":3}}}}";
    }

    /** The line of the fingerprint file for this part ({@code tools/gen_gui_sheet_fingerprints.py}). */
    static String line(String sheet, LegacyGuiIcons.Cell cell, int[] pixels) {
        byte[] bytes = new byte[pixels.length * 4];
        java.nio.ByteBuffer.wrap(bytes).asIntBuffer().put(pixels);
        try {
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes), 0, 8);
            return sheet + " " + cell.x() + " " + cell.y() + " " + cell.width() + " " + cell.height() + " " + hash;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static Set<String> fingerprints() throws IOException {
        Set<String> out = new HashSet<>();
        try (InputStream in = ModGuiSheets.class.getResourceAsStream(FINGERPRINTS)) {
            if (in == null) throw new java.io.FileNotFoundException(FINGERPRINTS);
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().filter(l -> !l.startsWith("#")).forEach(out::add);
        }
        return out;
    }
}
