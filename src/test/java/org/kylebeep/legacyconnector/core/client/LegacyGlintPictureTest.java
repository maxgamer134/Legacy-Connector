package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_7_10.client.TextureLocations;

/** Old mods draw their shimmer with a grey picture and a colour of their own. */
class LegacyGlintPictureTest {
    private static final byte[] ORIGINAL = {1}, PACK = {2};

    @BeforeAll
    static void gameFolder(@TempDir Path gameDir) {
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    private static byte[] png(int... argb) throws IOException {
        BufferedImage image = new BufferedImage(argb.length, 1, BufferedImage.TYPE_INT_ARGB);
        for (int x = 0; x < argb.length; x++) image.setRGB(x, 0, argb[x]);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private static int[] pixels(byte[] png) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        return image.getRGB(0, 0, image.getWidth(), 1, null, 0, image.getWidth());
    }

    @Test
    void theOldNameIsNotTodaysPurplePicture() {
        assertEquals("minecraft:textures/" + LegacyGlintPicture.PATH + ".png",
                TextureLocations.modern("minecraft", "textures/misc/enchanted_item_glint.png").toString());
    }

    @Test
    void theOriginalPictureIsUsedUnchanged() throws IOException {
        byte[] purple = png(0xFF582A8F);
        assertArrayEquals(ORIGINAL, LegacyGlintPicture.picture(p -> null, () -> ORIGINAL, p -> purple));
    }

    @Test
    void withoutTheOriginalTodaysPictureLosesItsColour() throws IOException {
        byte[] purple = png(0xFF582A8F, 0xFF1A0830, 0xFFA755FF, 0x80582A8F);
        byte[] made = LegacyGlintPicture.picture(p -> null, () -> null, p -> p.equals("misc/enchanted_glint_item") ? purple : null);
        assertArrayEquals(new int[] {0xFF8F8F8F, 0xFF303030, 0xFFFFFFFF, 0x808F8F8F}, pixels(made));
    }

    @Test
    void aChosenPackComesFirst() throws IOException {
        assertArrayEquals(PACK, LegacyGlintPicture.picture(p -> p.equals("misc/enchanted_item_glint") ? PACK : null, () -> ORIGINAL, p -> null));
        byte[] green = png(0xFF10C020);
        byte[] made = LegacyGlintPicture.picture(p -> p.equals("misc/enchanted_glint_item") ? green : null, () -> ORIGINAL, p -> null);
        assertArrayEquals(new int[] {0xFFC0C0C0}, pixels(made));
    }

    @Test
    void nothingIsMadeOfNothing() throws IOException {
        assertNull(LegacyGlintPicture.picture(p -> null, () -> null, p -> null));
    }

    @Test
    void theFileIsReadFromTheJarAsItIs(@TempDir Path dir) throws IOException {
        Path jar = dir.resolve("client.jar");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("misc/glint.png"));
            zip.write(ORIGINAL);
        }
        assertArrayEquals(ORIGINAL, LegacyGlintPicture.entry(jar, "misc/glint.png"));
        assertNull(LegacyGlintPicture.entry(jar, "misc/other.png"));
    }

    @Test
    void theTextureIsReadAnewOnlyWhenThePictureCame() {
        var anew = new java.util.concurrent.atomic.AtomicInteger();
        LegacyGlintPicture.ask(() -> null, anew::incrementAndGet);
        assertEquals(0, anew.get());
        LegacyGlintPicture.ask(() -> ORIGINAL, anew::incrementAndGet);
        assertEquals(1, anew.get());
    }

    /** The generated pack keeps what it read once; this one is today's picture first and may be the original's a moment later. */
    @Test
    void theAnswerIsNotKeptByThePack() {
        int[] asked = {0};
        Supplier<byte[]> content = org.kylebeep.legacyconnector.core.pack.GeneratedPack.uncached(() -> new byte[] {(byte) ++asked[0]});
        assertEquals(1, content.get()[0]);
        assertEquals(2, content.get()[0]);
    }

    @Test
    void itIsSmoothedAsTheOldFileAskedFor() {
        Map<String, Supplier<byte[]>> out = new HashMap<>();
        LegacyGlintPicture.contribute(out);
        String meta = new String(out.get(LegacySplitSheets.file(LegacyGlintPicture.PATH) + ".mcmeta").get(), StandardCharsets.UTF_8);
        assertTrue(meta.contains("\"blur\":true"), meta);
    }
}
