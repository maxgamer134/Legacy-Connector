package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.core.flags.Flags;

/** Runtime code that opens a translated jar as a zip sees the class-only translation joined with the files its original serves. */
class TranslatedJarsTest {
    private static final byte[] TEXTURE = "png bytes of the unchanged texture".getBytes(StandardCharsets.UTF_8);
    private static final String TEXTURE_NAME = "assets/examplemod/textures/blocks/ore.png";

    @AfterEach
    void reset() {
        Flags.OVERLAY_ORIGINALS.clear();
        TranslatedJars.forget();
    }

    @Test
    void aTranslatedJarReadsTheUnchangedTextureFromTheOriginalAndTheClassFromItself(@TempDir Path dir) throws Exception {
        Path original = dir.resolve("mods/example.jar");
        zip(original, Map.of(TEXTURE_NAME, TEXTURE, "examplemod/ExampleMod.class", bytes("legacy class"), "assets/examplemod/hidden.txt", bytes("not listed")));
        CRC32 crc = new CRC32();
        crc.update(TEXTURE);
        Path translated = dir.resolve(".legacyconnector/cache/example.jar");
        zip(translated, Map.of("examplemod/ExampleMod.class", bytes("translated class"),
                TranslatedJars.INDEX, bytes("legacyconnector-original-files\t1\n" + Long.toHexString(crc.getValue()) + "\t" + TEXTURE.length + "\t" + TEXTURE_NAME + "\n")));
        Flags.OVERLAY_ORIGINALS.set(translated.toAbsolutePath().normalize() + "\t" + original.toAbsolutePath().normalize() + "\n");
        TranslatedJars.forget();

        assertEquals(original.toAbsolutePath().normalize(), TranslatedJars.originalOf(translated));
        try (ZipFile zip = TranslatedJars.open(translated)) {
            assertArrayEquals(TEXTURE, read(zip, TEXTURE_NAME), "texture from the installed jar");
            assertArrayEquals(bytes("translated class"), read(zip, "examplemod/ExampleMod.class"), "class from the translation");
            assertNull(zip.getEntry("assets/examplemod/hidden.txt"), "what the index does not list stays hidden");
            Set<String> names = new TreeSet<>();
            zip.stream().forEach(e -> names.add(e.getName()));
            assertEquals(Set.of(TEXTURE_NAME, "examplemod/ExampleMod.class", TranslatedJars.INDEX), names);
            assertEquals(3, zip.size());
        }
        assertArrayEquals(TEXTURE, Files.readAllBytes(TranslatedJars.entryPath(translated, TEXTURE_NAME)));
        assertArrayEquals(bytes("translated class"), Files.readAllBytes(TranslatedJars.entryPath(translated, "examplemod/ExampleMod.class")));
    }

    /** FalsePatternLib reads its tables through an address it makes from the place its classes come from. */
    @Test
    void anAddressInTheTranslatedJarOpensAFileTheOriginalServes(@TempDir Path dir) throws Exception {
        Path original = dir.resolve("my mods/example.jar");
        zip(original, Map.of("a table.csv", TEXTURE, "hidden.csv", TEXTURE));
        Path translated = dir.resolve("cache/example.jar");
        zip(translated, Map.of("own.txt", bytes("own"), TranslatedJars.INDEX, bytes("legacyconnector-original-files\t1\n0\t" + TEXTURE.length + "\ta table.csv\n")));
        Flags.OVERLAY_ORIGINALS.set(translated.toAbsolutePath().normalize() + "\t" + original.toAbsolutePath().normalize() + "\n");
        TranslatedJars.forget();
        String jar = "jar:" + translated.toUri() + "!/";
        try (InputStream in = org.kylebeep.legacyconnector.compat.jdk.NetCompat.openStream(java.net.URI.create(jar + "a%20table.csv").toURL())) {
            assertArrayEquals(TEXTURE, in.readAllBytes());
        }
        for (String same : new String[] {jar + "own.txt", jar + "hidden.csv", "jar:" + original.toUri() + "!/hidden.csv", "https://example.com/a!/b"}) {
            java.net.URL url = java.net.URI.create(same).toURL();
            assertEquals(url, TranslatedJars.address(url));
        }
    }

    @Test
    void aRenamedFileIsSeenUnderItsNewName(@TempDir Path dir) throws Exception {
        String oldName = "assets/ExampleMod/textures/items/Gem.png";
        String newName = "assets/examplemod/textures/items/gem.png";
        Path original = dir.resolve("mods/example.jar");
        zip(original, Map.of(oldName, TEXTURE));
        CRC32 crc = new CRC32();
        crc.update(TEXTURE);
        Path translated = dir.resolve(".legacyconnector/cache/example.jar");
        zip(translated, Map.of(TranslatedJars.INDEX, bytes("legacyconnector-original-files\t2\n" + Long.toHexString(crc.getValue()) + "\t" + TEXTURE.length
                + "\t" + newName + "\t" + oldName + "\n")));
        Flags.OVERLAY_ORIGINALS.set(translated.toAbsolutePath().normalize() + "\t" + original.toAbsolutePath().normalize() + "\n");
        TranslatedJars.forget();
        try (ZipFile zip = TranslatedJars.open(translated)) {
            assertArrayEquals(TEXTURE, read(zip, newName));
            assertNull(zip.getEntry(oldName), "the old name stays hidden");
            Set<String> names = new TreeSet<>();
            zip.stream().forEach(e -> names.add(e.getName()));
            assertEquals(Set.of(newName, TranslatedJars.INDEX), names);
        }
        assertArrayEquals(TEXTURE, Files.readAllBytes(TranslatedJars.entryPath(translated, newName)));
    }

    @Test
    void anyOtherJarOpensAsItIs(@TempDir Path dir) throws Exception {
        Path jar = dir.resolve("plain.jar");
        zip(jar, Map.of(TEXTURE_NAME, TEXTURE));
        assertNull(TranslatedJars.originalOf(jar));
        try (ZipFile zip = TranslatedJars.open(jar)) {
            assertEquals(ZipFile.class, zip.getClass());
            assertNotNull(zip.getEntry(TEXTURE_NAME));
        }
    }

    private static byte[] read(ZipFile zip, String name) throws IOException {
        ZipEntry e = zip.getEntry(name);
        assertNotNull(e, name);
        try (InputStream in = zip.getInputStream(e)) {
            return in.readAllBytes();
        }
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static void zip(Path jar, Map<String, byte[]> entries) throws IOException {
        Files.createDirectories(jar.getParent());
        try (OutputStream os = Files.newOutputStream(jar); ZipOutputStream zip = new ZipOutputStream(os)) {
            for (var e : new LinkedHashMap<>(entries).entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
    }
}
