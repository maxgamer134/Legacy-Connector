package org.kylebeep.legacyconnector.core.client;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.kylebeep.legacyconnector.core.pack.ChosenPacks;
import org.slf4j.LoggerFactory;

/**
 * The picture of the enchantment glint as it was up to 1.14.4: grey stripes, the same file in every version from 1.4.7 on. The drawing code gave them their
 * colour, so mods used the picture for anything that shimmers, in a colour of their own (force fields, beams, bows). 1.15 drew a new picture that is
 * purple already: a mod's white field came out purple, and the glint's own purple was multiplied in twice.
 *
 * <p>The game no longer has the old picture and the layer does not ship it. It is read from the original client jar, where the player has one (the layer keeps one
 * for legacy coremods, see {@code VanillaJar}). Without one it is today's picture without its colour: no colour of its own, but today's stripes. A resource
 * pack the player chose comes before both.
 */
public final class LegacyGlintPicture {
    /** Under {@code textures/}, without {@code .png}: a name of its own, mods of 1.15 and newer ask for the purple one by the old name. */
    public static final String PATH = "misc/legacy_enchanted_item_glint";
    private static final String OLD = "misc/enchanted_item_glint", TODAY = "misc/enchanted_glint_item";
    /** The versions whose client jar {@code VanillaJar} knows, and where the picture lies in it. */
    private static final String[][] ORIGINALS = {{"1.7.10", LegacySplitSheets.file(OLD)}, {"1.12.2", LegacySplitSheets.file(OLD)},
            {"1.6.4", LegacySplitSheets.file(OLD)}, {"1.5.2", "misc/glint.png"}, {"1.4.7", "misc/glint.png"}};
    /** As the old game's own file beside it said: smoothed, not in squares. */
    private static final byte[] SMOOTH = "{\"texture\":{\"blur\":true}}".getBytes(StandardCharsets.UTF_8);

    private LegacyGlintPicture() {}

    static void contribute(Map<String, Supplier<byte[]>> out) {
        String file = LegacySplitSheets.file(PATH);
        out.putIfAbsent(file, () -> {
            try {
                byte[] png = picture(LegacyGlintPicture::ofAChosenPack, LegacyGlintPicture::original, LegacyGuiIcons::texture);
                if (png == null) throw new java.io.FileNotFoundException(file);
                return png;
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
        out.putIfAbsent(file + ".mcmeta", () -> SMOOTH);
    }

    /** A chosen pack's picture (the old file as it is, today's without its colour), else the original's, else today's without its colour. */
    static byte[] picture(Function<String, byte[]> chosen, Supplier<byte[]> original, Function<String, byte[]> game) throws IOException {
        byte[] png = chosen.apply(OLD);
        if (png != null) return png;
        png = chosen.apply(TODAY);
        if (png != null) return grey(png);
        png = original.get();
        if (png != null) return png;
        png = game.apply(TODAY);
        return png == null ? null : grey(png);
    }

    private static byte[] ofAChosenPack(String path) {
        var found = ChosenPacks.find(ResourceLocation.withDefaultNamespace("textures/" + path + ".png"));
        return found == null ? null : found.bytes();
    }

    private static byte[] original() {
        try {
            Class<?> jars = Class.forName("org.kylebeep.legacyconnector.loader.transform.VanillaJar", true, LegacyGlintPicture.class.getClassLoader());
            var find = MethodHandles.publicLookup().findStatic(jars, "findLocal", MethodType.methodType(Path.class, Path.class, String.class));
            for (String[] version : ORIGINALS) {
                Path jar = (Path) find.invokeExact(FMLPaths.GAMEDIR.get(), version[0]);
                byte[] png = jar == null ? null : entry(jar, version[1]);
                if (png != null) return png;
            }
        } catch (Throwable e) {
            LoggerFactory.getLogger("LegacyConnector/Textures").debug("No original client jar for the old glint picture", e);
        }
        return null;
    }

    static byte[] entry(Path jar, String name) throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry entry = zip.getEntry(name);
            if (entry == null) return null;
            try (InputStream in = zip.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }

    /** The picture with its colour taken out: every pixel as bright as its strongest channel. */
    static byte[] grey(byte[] png) throws IOException {
        BufferedImage in = ImageIO.read(new ByteArrayInputStream(png));
        if (in == null) throw new IOException("not a picture");
        BufferedImage out = new BufferedImage(in.getWidth(), in.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < in.getHeight(); y++) {
            for (int x = 0; x < in.getWidth(); x++) {
                int c = in.getRGB(x, y);
                int v = Math.max(c >> 16 & 255, Math.max(c >> 8 & 255, c & 255));
                out.setRGB(x, y, c & 0xFF000000 | v << 16 | v << 8 | v);
            }
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "png", bytes);
        return bytes.toByteArray();
    }
}
