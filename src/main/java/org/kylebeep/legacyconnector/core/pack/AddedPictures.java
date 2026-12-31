package org.kylebeep.legacyconnector.core.pack;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.resources.ResourceLocation;

/**
 * Paintings and banner patterns that old mods add to the game's lists (Forge's {@code EnumHelper}). Up to 1.12.2 both were enum constants; the game reads
 * them from data now, and what it hangs, saves, sends and draws is an entry of that data. Every added one gets an entry of its own and its picture in the
 * form the game draws today: a painting is cut out of the sheet of all paintings, a banner pattern's mask becomes the shaded cloth under the mask.
 */
public final class AddedPictures {
    public static final String NAMESPACE = "legacyconnector";
    /** Pixels along a side of the old painting sheet; the places on it are counted in these also when the sheet is larger. */
    private static final int SHEET = 256;
    /** The largest painting the game takes, in blocks. */
    private static final int LARGEST = 16;

    private AddedPictures() {}

    /** An added painting: its old title, and its size and place on the sheet in pixels. */
    public record Art(ResourceLocation id, String title, int width, int height, int u, int v) {
        int blocksWide() {
            return blocks(width);
        }

        int blocksHigh() {
            return blocks(height);
        }
    }

    /** An added banner pattern: the name of its texture. */
    public record Pattern(ResourceLocation id, String file) {}

    /** The id of a constant that mods of {@code version} (digits only) added under {@code name}; the same in every start, whatever else is installed. */
    public static ResourceLocation id(String version, String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        String path = lower.replaceAll("[^a-z0-9_.-]", "_");
        // two names must not meet because their other characters are lost
        if (!path.equals(lower) || path.isEmpty()) path += "_" + Integer.toHexString(lower.hashCode());
        return ResourceLocation.fromNamespaceAndPath(NAMESPACE, version + "/" + path);
    }

    /** The old game drew as many whole blocks as the picture has. */
    private static int blocks(int pixels) {
        return Math.max(1, Math.min(LARGEST, pixels / 16));
    }

    // ------------------------------------------------------------------ data

    public static void paintingData(List<Art> arts, Map<String, Supplier<byte[]>> out) {
        if (arts.isEmpty()) return;
        JsonArray all = new JsonArray();
        for (Art art : arts) {
            JsonObject json = new JsonObject();
            json.addProperty("asset_id", art.id().toString());
            json.addProperty("width", art.blocksWide());
            json.addProperty("height", art.blocksHigh());
            put(out, "data/" + art.id().getNamespace() + "/painting_variant/" + art.id().getPath() + ".json", json);
            JsonObject entry = new JsonObject();
            entry.addProperty("id", art.id().toString());
            entry.addProperty("required", false);
            all.add(entry);
        }
        // the paintings a player may get: the old game chose among all of them
        JsonObject tag = new JsonObject();
        tag.add("values", all);
        put(out, "data/minecraft/tags/painting_variant/placeable.json", tag);
    }

    /** No loom tag names them: a pattern was made in the crafting grid, and is still ({@code RecipesBanners}). */
    public static void patternData(List<Pattern> patterns, Map<String, Supplier<byte[]>> out) {
        for (Pattern pattern : patterns) {
            JsonObject json = new JsonObject();
            json.addProperty("asset_id", pattern.id().toString());
            json.addProperty("translation_key", key(pattern));
            put(out, "data/" + pattern.id().getNamespace() + "/banner_pattern/" + pattern.id().getPath() + ".json", json);
        }
    }

    /** The old language key without its colour. */
    private static String key(Pattern pattern) {
        return "item.banner." + pattern.file();
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, JsonObject json) {
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        out.put(path, () -> bytes);
    }

    // ------------------------------------------------------------------ pictures

    /** {@code sheet} answers the PNG of the old painting sheet, or null; it is asked when a picture is read. */
    public static void paintingAssets(String version, List<Art> arts, Supplier<byte[]> sheet, Map<String, Supplier<byte[]>> out) {
        if (arts.isEmpty()) return;
        Supplier<BufferedImage> read = kept(() -> image(sheet.get()));
        JsonObject names = new JsonObject();
        for (Art art : arts) {
            out.put("assets/" + art.id().getNamespace() + "/textures/painting/" + art.id().getPath() + ".png", () -> png(cut(read.get(), art)));
            names.addProperty(art.id().toLanguageKey("painting", "title"), art.title());
            names.addProperty(art.id().toLanguageKey("painting", "author"), ""); // the old game named none
        }
        put(out, "assets/" + NAMESPACE + "_paintings_" + version + "/lang/en_us.json", names);
    }

    /** The picture for as long as there is memory for it: every painting of a mod lies on the same sheet. */
    private static Supplier<BufferedImage> kept(Supplier<BufferedImage> read) {
        return new Supplier<>() {
            private SoftReference<BufferedImage> last = new SoftReference<>(null);

            @Override
            public synchronized BufferedImage get() {
                BufferedImage image = last.get();
                if (image == null) last = new SoftReference<>(image = read.get());
                return image;
            }
        };
    }

    /** The art's place on the sheet, in the sheet's own resolution. The old game repeated the sheet beyond its edges. */
    static BufferedImage cut(BufferedImage sheet, Art art) {
        int scale = sheet == null ? 1 : Math.max(1, sheet.getWidth() / SHEET);
        int width = art.blocksWide() * 16, height = art.blocksHigh() * 16;
        // of a size that is no whole number of blocks it drew the right and lower part
        int u = art.u() + Math.max(0, art.width() - width), v = art.v() + Math.max(0, art.height() - height);
        BufferedImage out = new BufferedImage(width * scale, height * scale, BufferedImage.TYPE_INT_ARGB);
        if (sheet == null) return out;
        for (int y = 0; y < out.getHeight(); y++) {
            int sy = Math.floorMod((v * scale + y) * sheet.getHeight() / (SHEET * scale), sheet.getHeight());
            for (int x = 0; x < out.getWidth(); x++) {
                int sx = Math.floorMod((u * scale + x) * sheet.getWidth() / (SHEET * scale), sheet.getWidth());
                out.setRGB(x, y, sheet.getRGB(sx, sy));
            }
        }
        return out;
    }

    /**
     * {@code texture} answers the PNG of a game or mod texture ({@code entity/banner/creeper}) or null, {@code text} an English text by its old key or null.
     */
    public static void patternAssets(String version, List<Pattern> patterns, java.util.function.Function<String, byte[]> texture,
            java.util.function.UnaryOperator<String> text, Map<String, Supplier<byte[]>> out) {
        if (patterns.isEmpty()) return;
        for (String kind : new String[] {"banner", "shield"}) {
            Supplier<BufferedImage> cloth = kept(() -> image(GreyPng.coloured(texture.apply("entity/" + kind + "_base"))));
            for (Pattern pattern : patterns) {
                out.put("assets/" + pattern.id().getNamespace() + "/textures/entity/" + kind + "/" + pattern.id().getPath() + ".png",
                        () -> png(shaded(image(texture.apply("entity/" + kind + "/" + pattern.file().toLowerCase(Locale.ROOT))), cloth.get())));
            }
        }
        // two colours have other names now; the texts of the others are found under the mod's own keys
        out.put("assets/" + NAMESPACE + "_banners_" + version + "/lang/en_us.json", () -> {
            JsonObject names = new JsonObject();
            for (Pattern pattern : patterns) {
                for (String[] colour : new String[][] {{"light_blue", "lightBlue"}, {"light_gray", "silver"}}) {
                    String old = text.apply(key(pattern) + "." + colour[1]);
                    if (old != null) names.addProperty(key(pattern) + "." + colour[0], old);
                }
            }
            return names.toString().getBytes(StandardCharsets.UTF_8);
        });
    }

    /**
     * 1.12.2 ({@code LayeredColorMaskTexture}) laid the dyed cloth over the banner wherever the pattern's file is not clear, as thick as the file is red. Since
     * 1.15 the file is that layer itself: the cloth's colour, and the red as its alpha (so the game's own files were made from the old ones). A pattern
     * without a file shows nothing.
     */
    static BufferedImage shaded(BufferedImage mask, BufferedImage cloth) {
        BufferedImage out = new BufferedImage(mask == null ? 64 : mask.getWidth(), mask == null ? 64 : mask.getHeight(), BufferedImage.TYPE_INT_ARGB);
        if (mask == null) return out;
        for (int y = 0; y < out.getHeight(); y++) {
            for (int x = 0; x < out.getWidth(); x++) {
                int old = mask.getRGB(x, y);
                int colour = cloth == null ? 0xFFFFFF : cloth.getRGB(x * cloth.getWidth() / out.getWidth(), y * cloth.getHeight() / out.getHeight()) & 0xFFFFFF;
                out.setRGB(x, y, (old >>> 24 == 0 ? 0 : old >> 16 & 255) << 24 | colour);
            }
        }
        return out;
    }

    private static BufferedImage image(byte[] png) {
        if (png == null) return null;
        try {
            return ImageIO.read(new ByteArrayInputStream(png));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static byte[] png(BufferedImage image) {
        var bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }
}
