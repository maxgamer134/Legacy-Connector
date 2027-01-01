package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What a mod's jar says of it beside its own version: the version mcmod.info names is the one shown, and the logo it names is the picture of its pack. */
class ShownVersionTest {
    @TempDir
    Path dir;

    private Path jar(String info, boolean logo) throws IOException {
        Path jar = dir.resolve("example.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            zip.putNextEntry(new ZipEntry("mcmod.info"));
            zip.write(info.getBytes(StandardCharsets.UTF_8));
            if (logo) {
                var image = new BufferedImage(17, 9, BufferedImage.TYPE_INT_RGB);
                image.setRGB(0, 0, 0xFF00FF);
                var png = new ByteArrayOutputStream();
                ImageIO.write(image, "png", png);
                zip.putNextEntry(new ZipEntry("art/logo.png"));
                zip.write(png.toByteArray());
            }
        }
        return jar;
    }

    private static final String INFO = "[{\"modid\":\"example\",\"name\":\"Example\",\"version\":\"9.9\",\"logoFile\":\"art/logo.png\"}]";

    @Test
    void mcmodInfoNamesTheShownVersion() throws IOException {
        Path jar = jar(INFO, false);
        var old = new legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata();
        old.modId = "example";
        old.version = "2.0";
        legacyconnector.v1_7_10.cpw.mods.fml.common.MetadataCollection.mcc$describe(old, jar);
        var later = new legacyconnector.v1_12_2.net.minecraftforge.fml.common.ModMetadata();
        later.modId = "example";
        later.version = "2.0";
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.MetadataCollection.mcc$describe(later, jar);
        assertArrayEquals(new String[] {"9.9", "9.9"}, new String[] {old.version, later.version});
    }

    @Test
    void aModTheFileDoesNotNameKeepsItsOwn() throws IOException {
        var md = new legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata();
        md.modId = "other";
        md.version = "2.0";
        legacyconnector.v1_7_10.cpw.mods.fml.common.MetadataCollection.mcc$describe(md, jar(INFO, false));
        assertEquals("2.0", md.version);
    }

    private static final class Mod extends legacyconnector.v1_7_10.cpw.mods.fml.common.DummyModContainer {
        private final Path jar;

        Mod(Path jar) {
            super(new legacyconnector.v1_7_10.cpw.mods.fml.common.ModMetadata());
            this.jar = jar;
            getMetadata().modId = "example";
            getMetadata().logoFile = "art/logo.png";
        }

        @Override
        public java.io.File getSource() {
            return jar.toFile();
        }
    }

    @Test
    void thePackShowsTheLogo() throws IOException {
        var image = new legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFileResourcePack(new Mod(jar(INFO, true))).getPackImage();
        assertEquals("17x9 ffff00ff", image.getWidth() + "x" + image.getHeight() + " " + Integer.toHexString(image.getRGB(0, 0)));
    }

    @Test
    void aLogoThatIsNotThereIsAMissingFile() throws IOException {
        var pack = new legacyconnector.v1_7_10.cpw.mods.fml.client.FMLFileResourcePack(new Mod(jar(INFO, false)));
        assertThrows(IOException.class, pack::getPackImage);
    }
}
