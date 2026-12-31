package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.Allocated;

/** The jar the user put into the mods folder, found from the copy the layer made of it. */
class InstalledJarsTest {
    private static final String SHA_OF_B = "3e23e8160039594a33894f6564e1b1348bbd7a0088d42c4acb73eeaed59c009d";

    private static File copyOf(Path file, String original) throws Exception {
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            zip.putNextEntry(new ZipEntry("META-INF/legacyconnector/provenance.json"));
            zip.write(("{\"originalFile\":\"" + original + "\",\"legacyVersion\":\"1.7.10\"}").getBytes(StandardCharsets.UTF_8));
        }
        return file.toFile();
    }

    @Test
    void aJarWithoutAModIsFoundInTheModsFolder(@TempDir Path dir) throws Exception {
        Path mods = Files.createDirectories(dir.resolve("mods")), versioned = Files.createDirectories(mods.resolve("1.7.10"));
        Path cache = Files.createDirectories(dir.resolve("cache"));
        Path before = FMLPaths.MODSDIR.get();
        Allocated.set(FMLPaths.MODSDIR, FMLPaths.class, "absolutePath", mods);
        try {
            Path api = Files.write(mods.resolve("someapi.jar"), new byte[] {1});
            assertEquals(api.toFile(), InstalledJars.of(copyOf(cache.resolve("someapi-123.jar"), "someapi.jar")));
            Path other = Files.write(versioned.resolve("other.jar"), new byte[] {1});
            assertEquals(other.toFile(), InstalledJars.of(copyOf(cache.resolve("other-123.jar"), "other.jar")));
            assertNull(InstalledJars.of(copyOf(cache.resolve("gone-123.jar"), "gone.jar")));
            assertNull(InstalledJars.of(api.toFile()), "no copy the layer made");
            assertNull(InstalledJars.of(dir.toFile()));
        } finally {
            Allocated.set(FMLPaths.MODSDIR, FMLPaths.class, "absolutePath", before);
        }
    }

    @Test
    void ofSeveralWithTheNameTheOneItWasMadeFrom(@TempDir Path dir) throws Exception {
        Path a = Files.createDirectories(dir.resolve("a")), b = Files.createDirectories(dir.resolve("b"));
        Files.writeString(a.resolve("x.jar"), "a");
        Path second = Files.writeString(b.resolve("x.jar"), "b");
        assertEquals(second.toFile(), InstalledJars.in(List.of(a, b), "x.jar", SHA_OF_B, null));
        assertEquals(a.resolve("x.jar").toFile(), InstalledJars.in(List.of(a, b), "x.jar", null, null));
    }
}
