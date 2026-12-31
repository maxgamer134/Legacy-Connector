package legacyconnector.v1_12_2.net.minecraft.client.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The resource pack over a mod's jar reads what the mod wrote, where the loader changed or moved it for the game. */
class PackOriginals1122Test {
    @TempDir
    Path dir;

    @Test
    void whatTheModWroteComesFirst() throws Exception {
        Path jar = dir.resolve("pack.jar");
        try (var zip = new ZipOutputStream(Files.newOutputStream(jar))) {
            put(zip, "assets/m/models/block/a.json", "converted");
            put(zip, "legacyconnector_raw/assets/m/models/block/a.json", "original");
            put(zip, "assets/m/models/block/b.json", "unchanged");
            put(zip, "legacyconnector_raw/pack.mcmeta", "the mod's");
            put(zip, "legacyconnector_raw/pack.png", "its picture");
        }
        try (var pack = new FileResourcePack(jar.toFile())) {
            assertEquals("original", read(pack, "assets/m/models/block/a.json"));
            assertEquals("unchanged", read(pack, "assets/m/models/block/b.json"));
            assertTrue(pack.hasResourceName("pack.mcmeta"));
            assertEquals("the mod's", read(pack, "pack.mcmeta"));
            assertEquals("its picture", read(pack, "pack.png"));
            assertFalse(pack.hasResourceName("assets/m/models/block/c.json"));
        }
    }

    private static String read(FileResourcePack pack, String name) throws Exception {
        try (var in = pack.getInputStreamByName(name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void put(ZipOutputStream zip, String name, String text) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
