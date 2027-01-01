package org.kylebeep.legacyconnector.v1_12_2.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.pack.ChosenPacks;

/**
 * The pictures of Forge 1.12.2's bucket model, worked out from the game's: a bucket's opening is where its water bucket differs from its empty one.
 * <ul>
 * <li>{@link #OPENING}: the opening of the bucket as it looks now, a resource pack's too. For models that show the game's bucket.</li>
 * <li>{@code forge:items/bucket_fluid}: Forge's mask, for buckets a mod drew itself. They were drawn like 1.12.2's bucket, which lay one row lower than
 * today's, and no resource pack changes them: so it is the opening of the game's own bucket, one row down.</li>
 * <li>{@code forge:items/vanilla_bucket_cover_mask}: the rest of the square. {@code forge:items/bucket_cover}: nothing, as in Forge, which filled it only
 * when bucket and mask came from one pack.</li>
 * </ul>
 */
public final class BucketPictures {
    public static final ResourceLocation OPENING = ResourceLocation.fromNamespaceAndPath("legacyconnector", "item/bucket_opening");
    private static final String EMPTY = "textures/item/bucket.png", FILLED = "textures/item/water_bucket.png";

    private BucketPictures() {}

    static void contribute(Map<String, Supplier<byte[]>> out) {
        contribute(out, BucketPictures::ofTheGame, path -> {
            var found = ChosenPacks.find(ResourceLocation.withDefaultNamespace(path));
            return found == null ? null : found.bytes();
        });
    }

    /** {@code game} and {@code chosen} read a file of the game and of the packs the player chose, or answer null. */
    static void contribute(Map<String, Supplier<byte[]>> out, Function<String, byte[]> game, Function<String, byte[]> chosen) {
        BufferedImage own = opening(game.apply(EMPTY), game.apply(FILLED));
        if (own == null) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Buckets").warn("The game's bucket pictures show no opening: fluids in old mods' buckets have no mask");
            return;
        }
        byte[] empty = chosen.apply(EMPTY), filled = chosen.apply(FILLED);
        BufferedImage now = empty == null && filled == null ? own
                : opening(empty == null ? game.apply(EMPTY) : empty, filled == null ? game.apply(FILLED) : filled);
        BufferedImage lower = lower(own);
        put(out, "assets/legacyconnector/textures/" + OPENING.getPath() + ".png", now == null ? own : now);
        put(out, "assets/forge/textures/items/bucket_fluid.png", lower);
        put(out, "assets/forge/textures/items/vanilla_bucket_cover_mask.png", rest(lower));
        put(out, "assets/forge/textures/items/bucket_cover.png", new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB));
    }

    /** Where the two pictures differ, in white; null when they are no pair: other sizes, no difference, or most of the bucket differs. */
    static BufferedImage opening(byte[] empty, byte[] filled) {
        BufferedImage a = read(empty), b = read(filled);
        if (a == null || b == null || a.getWidth() != b.getWidth()) return null;
        int size = a.getWidth(); // of an animated picture the first frame
        if (a.getHeight() < size || b.getHeight() < size) return null;
        BufferedImage mask = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        int differ = 0, bucket = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int p = a.getRGB(x, y), q = b.getRGB(x, y);
                if (q >>> 24 != 0) bucket++;
                if (p == q || p >>> 24 == 0 && q >>> 24 == 0) continue;
                mask.setRGB(x, y, 0xFFFFFFFF);
                differ++;
            }
        }
        return differ == 0 || differ > bucket / 2 ? null : mask;
    }

    private static BufferedImage lower(BufferedImage mask) {
        int size = mask.getWidth(), row = Math.max(1, size / 16);
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = row; y < size; y++) for (int x = 0; x < size; x++) out.setRGB(x, y, mask.getRGB(x, y - row));
        return out;
    }

    private static BufferedImage rest(BufferedImage mask) {
        int size = mask.getWidth();
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) if (mask.getRGB(x, y) >>> 24 == 0) out.setRGB(x, y, 0xFFFFFFFF);
        return out;
    }

    private static void put(Map<String, Supplier<byte[]>> out, String path, BufferedImage image) {
        var bytes = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", bytes);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        byte[] png = bytes.toByteArray();
        out.put(path, () -> png);
    }

    private static BufferedImage read(byte[] png) {
        if (png == null) return null;
        try {
            return ImageIO.read(new ByteArrayInputStream(png));
        } catch (IOException | RuntimeException e) {
            return null; // a damaged file of a pack, whatever its reader throws
        }
    }

    private static byte[] ofTheGame(String path) {
        try {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null) {
                try (var in = net.minecraft.client.Minecraft.class.getResourceAsStream("/assets/minecraft/" + path)) {
                    return in == null ? null : in.readAllBytes();
                }
            }
            var file = mc.getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, ResourceLocation.withDefaultNamespace(path));
            if (file == null) return null;
            try (var in = file.get()) {
                return in.readAllBytes();
            }
        } catch (IOException e) {
            return null;
        }
    }
}
