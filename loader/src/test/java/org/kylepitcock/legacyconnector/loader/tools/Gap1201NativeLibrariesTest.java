package org.kylepitcock.legacyconnector.loader.tools;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The gap survey leaves a 1.20.1 library jar out (as replaced by its native 1.21.1 build) the way the game decides: with {@code -Dgap.nativeMods} only when
 * that build is installed beside the set, otherwise it is translated as the fallback its callers link against.
 */
class Gap1201NativeLibrariesTest {
    @TempDir
    Path dir;

    @AfterEach
    void clear() {
        System.clearProperty("gap.nativeMods");
        System.clearProperty("gap.keepNativeLibs");
        Gap1201.targetNativeMods = java.util.List.of();
        Gap1201.surveyedMods = java.util.List.of();
    }

    private Path jar(String name, String toml, String modId) throws IOException {
        Path p = dir.resolve(name);
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(p))) {
            z.putNextEntry(new ZipEntry("META-INF/" + toml));
            OutputStream o = z;
            o.write(("modLoader=\"javafml\"\n[[mods]]\nmodId=\"" + modId + "\"\nversion=\"1\"\n").getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        return p;
    }

    @Test
    void withoutNativeModsEveryLibraryOfTheTableIsAssumedReplaced() throws IOException {
        Path legacy = jar("architectury-1.20.1.jar", "mods.toml", "architectury");
        assertTrue(Gap1201.nativeReplaced(legacy));
        System.setProperty("gap.keepNativeLibs", "true");
        assertFalse(Gap1201.nativeReplaced(legacy));
    }

    @Test
    void withNativeModsALibraryIsReplacedOnlyWhenItsNativeBuildIsInstalled() throws IOException {
        Path legacy = jar("architectury-1.20.1.jar", "mods.toml", "architectury");
        Path natives = Files.createDirectories(dir.resolve("native"));
        System.setProperty("gap.nativeMods", natives.toString());
        assertFalse(Gap1201.nativeReplaced(legacy), "no native build beside the set: translated as the fallback");

        Path other = Files.createDirectories(dir.resolve("native2"));
        Files.move(jar("architectury-neoforge-1.21.1.jar", "neoforge.mods.toml", "architectury"), other.resolve("architectury-neoforge-1.21.1.jar"));
        System.setProperty("gap.nativeMods", other.toString());
        assertTrue(Gap1201.nativeReplaced(legacy), "native build installed: left out");
    }

    @Test
    void aJarThatIsNoLibraryOfTheTableIsNeverReplaced() throws IOException {
        assertFalse(Gap1201.nativeReplaced(jar("somemod-1.20.1.jar", "mods.toml", "somecontentmod")));
    }

    @Test
    void inAPackLayoutTheNativesOfTheParentFolderAreFoundByThemselves() throws IOException {
        Path mods = Files.createDirectories(dir.resolve("mods"));
        Path legacyDir = Files.createDirectories(mods.resolve("1.20.1"));
        Path legacy = Files.move(jar("architectury-1.20.1.jar", "mods.toml", "architectury"), legacyDir.resolve("architectury-1.20.1.jar"));
        Path other = Files.move(jar("geckolib-1.20.1.jar", "mods.toml", "geckolib"), legacyDir.resolve("geckolib-1.20.1.jar"));
        Files.move(jar("architectury-neoforge.jar", "neoforge.mods.toml", "architectury"), mods.resolve("architectury-neoforge.jar"));
        Gap1201.surveyedMods = java.util.List.of(legacy, other);
        assertTrue(Gap1201.nativeReplaced(legacy), "its native build sits in mods/");
        assertFalse(Gap1201.nativeReplaced(other), "no native build: translated as the fallback");
    }

    @Test
    void nativeModJarsAmongTheTargetsCount() throws IOException {
        Path legacy = jar("geckolib-1.20.1.jar", "mods.toml", "geckolib");
        Path legacy2 = jar("architectury-1.20.1.jar", "mods.toml", "architectury");
        Gap1201.targetNativeMods = java.util.List.of(jar("geckolib-neoforge.jar", "neoforge.mods.toml", "geckolib"));
        Gap1201.surveyedMods = java.util.List.of(legacy, legacy2);
        assertTrue(Gap1201.nativeReplaced(legacy));
        assertFalse(Gap1201.nativeReplaced(legacy2));
    }

    @Test
    void aModsDashVersionFolderTakesTheNativesOfItsSiblingModsFolder() throws IOException {
        Path legacyDir = Files.createDirectories(dir.resolve("mods-1.19.2"));
        Path mods = Files.createDirectories(dir.resolve("mods"));
        assertTrue(mods.equals(Gap1201.nativeFolderOf(legacyDir)));
        Path lone = Files.createDirectories(dir.resolve("x").resolve("mods-1.18.2"));
        assertTrue(dir.resolve("x").equals(Gap1201.nativeFolderOf(lone)), "no sibling mods/: the parent folder");
        assertTrue(Gap1201.nativeFolderOf(Files.createDirectories(dir.resolve("plain"))) == null);
        assertTrue(dir.resolve("mods").equals(Gap1201.nativeFolderOf(Files.createDirectories(dir.resolve("mods").resolve("1.20.1")))));
    }

    @Test
    void aNestedLibraryIsLeftOutOnlyWhenItsNativeBuildIsInstalled() throws IOException {
        byte[] nested = Files.readAllBytes(jar("architectury-nested.jar", "mods.toml", "architectury"));
        Path empty = Files.createDirectories(dir.resolve("none"));
        System.setProperty("gap.nativeMods", empty.toString());
        assertFalse(Gap1201.nestedIsNativeLibrary(nested), "no native build: the game loads the nested copy, so its classes are present");

        Path natives = Files.createDirectories(dir.resolve("natives"));
        Files.move(jar("architectury-neoforge-1.21.1.jar", "neoforge.mods.toml", "architectury"), natives.resolve("architectury-neoforge-1.21.1.jar"));
        System.setProperty("gap.nativeMods", natives.toString());
        assertTrue(Gap1201.nestedIsNativeLibrary(nested), "native build installed: the nested copy is replaced");
        assertFalse(Gap1201.nestedIsNativeLibrary(Files.readAllBytes(jar("content-nested.jar", "mods.toml", "somecontentmod"))));
    }

    @Test
    void aLibraryJarWithAnFmlModTypeIsANativeJarButALegacyLibraryIsNot() throws IOException {
        Path lib = dir.resolve("scala-library.jar");
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(lib))) {
            z.putNextEntry(new ZipEntry("META-INF/MANIFEST.MF"));
            z.write("Manifest-Version: 1.0\r\nFMLModType: LIBRARY\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
        }
        assertTrue(Gap1201.isNativeJar(lib));
        assertFalse(Gap1201.isNativeJar(jar("legacy-lib-1.20.1.jar", "mods.toml", "somelib")), "a Forge 1.20.1 jar is part of the set, not beside it");
        assertTrue(Gap1201.isNativeJar(jar("native-1.21.1.jar", "neoforge.mods.toml", "somemod")));
    }
}
