package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Which of 1.20.2 to 1.20.6 a jar is for: its Minecraft range, else its NeoForge or Forge bound, and the version folder. */
class Mc120xJarsTest {
    private static final Path IN_MODS = Path.of("mods", "a.jar");

    @AfterEach
    void togglesOn() {
        Mc120xJars.configure(new Properties());
    }

    @Test
    void rangeThenLoaderBound() {
        assertEquals("1.20.5", Mc120xJars.release(IN_MODS, "[1.20.5,1.21)", -1, null));
        assertEquals("1.20.4", Mc120xJars.release(IN_MODS, null, -1, "[20.4.80,)"));
        assertEquals("1.20.2", Mc120xJars.release(IN_MODS, "*", -1, "[20.2,)"));
        assertEquals("1.20.2", Mc120xJars.release(IN_MODS, null, 48, null));
        assertEquals("1.20.4", Mc120xJars.release(IN_MODS, null, 49, null));
        assertEquals("1.20.6", Mc120xJars.release(IN_MODS, "${minecraft_version_range}", 50, null));
        assertNull(Mc120xJars.release(IN_MODS, null, 47, null));
        assertNull(Mc120xJars.release(IN_MODS, null, 51, null));
        assertNull(Mc120xJars.release(IN_MODS, null, -1, "[21.0,)"));
        assertNull(Mc120xJars.release(IN_MODS, "[1.20,1.21)", 49, null));
    }

    @Test
    void theFolderPicksWithinTheRange() {
        Path folder = Path.of("mods", "1.20.6", "a.jar");
        assertEquals("1.20.6", Mc120xJars.release(folder, "[1.20.4,1.21)", -1, null));
        assertEquals("1.20.4", Mc120xJars.release(folder, "[1.20.4]", -1, null));
        assertEquals("1.20.6", Mc120xJars.release(folder, null, -1, null));
    }

    @Test
    void aClassOfALaterReleaseOfTheRangeRaisesIt(@org.junit.jupiter.api.io.TempDir Path dir) throws Exception {
        Path jar = dir.resolve("a.jar");
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(jar))) {
            out.putNextEntry(new java.util.zip.ZipEntry("a/B.class"));
            out.write("..net/minecraft/client/gui/components/Checkbox$Builder..".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            out.closeEntry();
        }
        try (var zip = new java.util.zip.ZipFile(jar.toFile())) {
            assertEquals("1.20.3", Mc120xJars.byClasses(zip, IN_MODS, "[1.20.2,1.21)", "1.20.2"));
            assertEquals("1.20.4", Mc120xJars.byClasses(zip, IN_MODS, "[1.20.2,1.21)", "1.20.4"));
            assertEquals("1.20.2", Mc120xJars.byClasses(zip, IN_MODS, "[1.20.2]", "1.20.2"));
            assertEquals("1.20.2", Mc120xJars.byClasses(zip, Path.of("mods", "1.20.2", "a.jar"), "[1.20.2,1.21)", "1.20.2"));
        }
    }

    @Test
    void aJarOfNoStatedVersionWithNewerSrgIdsIsA1204One() throws java.io.IOException {
        Path file = java.nio.file.Files.createTempFile("srg", ".jar");
        try (var out = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(file))) {
            out.putNextEntry(new java.util.zip.ZipEntry("a/B.class"));
            out.write("...m_308003_...".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        try (var zip = new java.util.zip.ZipFile(file.toFile())) {
            java.util.function.Supplier<java.util.Set<String>> newer = () -> java.util.Set.of("m_308003_");
            assertEquals("1.20.4", Mc120xJars.bySrgIds(zip, IN_MODS, null, newer));
            assertEquals("1.20.3", Mc120xJars.bySrgIds(zip, Path.of("mods", "1.20.3", "a.jar"), null, newer));
            assertNull(Mc120xJars.bySrgIds(zip, IN_MODS, "[1.20.1]", newer));
            assertNull(Mc120xJars.bySrgIds(zip, IN_MODS, null, java.util.Set::of));
        } finally {
            java.nio.file.Files.delete(file);
        }
    }

    @Test
    void aModsTomlThatNeedsNeoForgeAndNotForgeIsAfter1201() {
        assertEquals("1.20.4", Mc120xJars.byNeoForge(IN_MODS, "[1.20,)", null, "[20,)"));
        assertEquals("1.20.2", Mc120xJars.byNeoForge(IN_MODS, "[1.20,1.21)", null, "[20.2,)"));
        assertNull(Mc120xJars.byNeoForge(IN_MODS, "[1.20.1]", null, "[1,)"));
        assertNull(Mc120xJars.byNeoForge(IN_MODS, "[1.20,)", "[47,)", "[20,)"));
        assertNull(Mc120xJars.byNeoForge(IN_MODS, "[1.20,)", null, null));
    }

    @Test
    void eachReleaseHasAToggle() {
        Properties off = new Properties();
        off.setProperty("versions.minecraft1204", "false");
        Mc120xJars.configure(off);
        assertNull(Mc120xJars.release(IN_MODS, "[1.20.4]", -1, null));
        assertEquals("1.20.6", Mc120xJars.release(IN_MODS, "[1.20.6]", -1, null));
    }
}
