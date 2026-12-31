package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.PicturesForTests;

class AddedPicturesTest {
    private static AddedPictures.Art art(String title, int width, int height, int u, int v) {
        return new AddedPictures.Art(AddedPictures.id("1122", title), title, width, height, u, v);
    }

    /** Every pixel tells where it lies on the old sheet of 256: red x, green y. */
    private static BufferedImage sheet(int size) {
        var out = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) out.setRGB(x, y, 0xFF000000 | x * 256 / size << 16 | y * 256 / size << 8);
        return out;
    }

    private static String at(BufferedImage image, int x, int y) {
        int c = image.getRGB(x, y);
        return (c >> 16 & 255) + " " + (c >> 8 & 255);
    }

    private static byte[] png(BufferedImage image) throws IOException {
        var out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    @Test
    void aNameIsAlwaysTheSameId() {
        assertEquals("legacyconnector:1122/zinger", AddedPictures.id("1122", "Zinger").toString());
        assertNotEquals(AddedPictures.id("1122", "Two Birds"), AddedPictures.id("1122", "two_birds"));
        assertNotEquals(AddedPictures.id("1122", "Two Birds"), AddedPictures.id("1122", "Two?Birds"));
        assertNotEquals(AddedPictures.id("1122", "a"), AddedPictures.id("1710", "a"));
        assertTrue(AddedPictures.id("1122", "").getPath().length() > "1122/".length());
    }

    @Test
    void theArtIsCutOutOfTheSheet() {
        var small = AddedPictures.cut(sheet(256), art("a", 32, 16, 48, 240));
        assertEquals("32 16", small.getWidth() + " " + small.getHeight());
        assertEquals("48 240", at(small, 0, 0));
        assertEquals("79 255", at(small, 31, 15));
        var fine = AddedPictures.cut(sheet(512), art("a", 32, 16, 48, 240));
        assertEquals("64 32", fine.getWidth() + " " + fine.getHeight());
        assertEquals("48 240", at(fine, 0, 0));
        assertEquals("79 255", at(fine, 63, 31));
        var over = AddedPictures.cut(sheet(256), art("a", 32, 16, 240, 256));
        assertEquals("240 0", at(over, 0, 0));
        assertEquals("15 0", at(over, 31, 0), "beyond its edge the sheet begins again");
        assertEquals(16, AddedPictures.cut(null, art("a", 16, 16, 0, 0)).getWidth());
    }

    /** LayeredColorMaskTexture of 1.12.2: as thick as the mask is red, nothing where it is clear, the cloth's own shades below. */
    @Test
    void theMaskBecomesClothOfThatThickness() {
        var mask = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        mask.setRGB(0, 0, 0xFF800000);
        mask.setRGB(1, 0, 0x00FF0000);
        var cloth = new BufferedImage(2, 1, BufferedImage.TYPE_INT_ARGB);
        cloth.setRGB(0, 0, 0xFF112233);
        cloth.setRGB(1, 0, 0xFF445566);
        var out = AddedPictures.shaded(mask, cloth);
        assertEquals("80112233", Integer.toHexString(out.getRGB(0, 0)));
        assertEquals(0, out.getRGB(1, 0) >>> 24);
        assertEquals(0, AddedPictures.shaded(null, cloth).getRGB(5, 5) >>> 24, "a pattern without a file shows nothing");
    }

    @Test
    void theFilesAreWhereTheGameLooks() throws IOException {
        var painting = art("Zinger", 32, 32, 0, 0);
        var pattern = new AddedPictures.Pattern(AddedPictures.id("1122", "hooks"), "hooks");
        Map<String, Supplier<byte[]>> out = new LinkedHashMap<>();
        AddedPictures.paintingAssets("1122", List.of(painting), () -> {
            try {
                return png(sheet(256));
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        }, out);
        AddedPictures.patternAssets("1122", List.of(pattern), path -> null, key -> key.equals("item.banner.hooks.silver") ? "Grey hooks" : null, out);
        var image = ImageIO.read(new ByteArrayInputStream(out.get("assets/legacyconnector/textures/painting/1122/zinger.png").get()));
        assertEquals("32 32", image.getWidth() + " " + image.getHeight());
        assertEquals("31 31", at(image, 31, 31));
        for (String kind : new String[] {"banner", "shield"})
            assertTrue(ImageIO.read(new ByteArrayInputStream(out.get("assets/legacyconnector/textures/entity/" + kind + "/1122/hooks.png").get())) != null);
        var names = PicturesForTests.json(out, "assets/legacyconnector_paintings_1122/lang/en_us.json");
        assertEquals("Zinger", names.get(painting.id().toLanguageKey("painting", "title")).getAsString());
        assertEquals("{\"item.banner.hooks.light_gray\":\"Grey hooks\"}", PicturesForTests.json(out, "assets/legacyconnector_banners_1122/lang/en_us.json").toString());
        out.clear();
        AddedPictures.paintingAssets("1122", List.of(), () -> null, out);
        AddedPictures.paintingData(List.of(), out);
        AddedPictures.patternAssets("1122", List.of(), path -> null, key -> null, out);
        AddedPictures.patternData(List.of(), out);
        assertTrue(out.isEmpty(), "nothing for a pack whose mods add none");
    }
}
