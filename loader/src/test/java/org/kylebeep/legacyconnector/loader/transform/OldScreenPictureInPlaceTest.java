package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.*;

import cpw.mods.jarhandling.JarContents;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.kylebeep.legacyconnector.loader.OverlayJars;
import org.kylebeep.legacyconnector.loader.RenamedFiles;
import org.kylebeep.legacyconnector.loader.shim.ShimIndex;

/** An old smithing picture of an in-place jar, read the way the game reads a class-only translation: both jars as one (#934). */
class OldScreenPictureInPlaceTest {
    private static final String PICTURE = "assets/minecraft/textures/gui/container/smithing.png";
    private static final String MOVED = "assets/minecraft/textures/legacyconnector_old/in/gui/container/smithing.png";

    /** A Fabric jar's chain is named by its folder ({@code fabric-1.18.2}), which is not a version number. */
    @Test
    void aFabricJarsOldPictureMovesToo(@TempDir Path dir) throws Exception {
        Path input = dir.resolve("in.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry(PICTURE));
            out.write(new byte[] {0, 'P'});
        }
        LegacyJar jar = new LegacyJar(input);
        jar.version = LegacyVersion.V1_20_1;
        Path translated = dir.resolve("out.jar");
        new Forge1201Transformer(ShimIndex.empty()).source("fabric-1.18.2").transform(jar, translated);
        try (var zip = new java.util.zip.ZipFile(translated.toFile())) {
            assertNull(zip.getEntry(PICTURE));
            assertNotNull(zip.getEntry(MOVED));
        }
    }

    @Test
    void theOldPictureLeavesTheGamesNameAndTheOriginalDoesNotPutItBack(@TempDir Path dir) throws Exception {
        byte[] picture = new byte[90_000]; // large enough to be read from the user's jar
        new java.util.Random(1).nextBytes(picture);
        picture[1] = 'P';
        Path input = dir.resolve("in.jar");
        try (var out = new JarOutputStream(Files.newOutputStream(input))) {
            out.putNextEntry(new JarEntry(PICTURE));
            out.write(picture);
        }
        LegacyJar jar = new LegacyJar(input);
        jar.version = LegacyVersion.V1_20_1;
        jar.sourceVersion = LegacyVersion.V1_18_2;
        Path translated = dir.resolve("cache/in.jar");
        Files.createDirectories(translated.getParent());
        new Forge1201Transformer(ShimIndex.empty()).overlayOriginal(input).transform(jar, translated);
        assertTrue(OverlayJars.isOverlay(translated), "the picture is not stored twice");
        try (JarContents contents = OverlayJars.contents(translated, input)) {
            assertTrue(contents.findFile(PICTURE).isEmpty(), "the game's smithing table keeps its own picture");
            assertArrayEquals(picture, Files.readAllBytes(Path.of(contents.findFile(MOVED).orElseThrow())), "the mod's screens still find theirs");
        } finally {
            RenamedFiles.closeAll();
        }
    }
}
