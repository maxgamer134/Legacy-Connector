package org.kylebeep.legacyconnector.loader.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyApiLibraries1122;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyModDecl;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

class TinkersApiRelocation1122Test {
    private static LegacyJar jar(Path path, String id, LegacyVersion version) throws IOException {
        Files.writeString(path, "x");
        LegacyJar jar = new LegacyJar(path);
        jar.version = version;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = id;
        jar.mods.add(mod);
        return jar;
    }

    @Test
    void servesTheOriginalJarInPlaceWhenModernFoundryIsInstalled(@TempDir Path mods) throws IOException {
        LegacyApiLibraries1122.clearInPlace();
        LegacyJar tinkers = jar(mods.resolve("TConstruct-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
        LegacyJar other = jar(mods.resolve("Other.jar"), "other", LegacyVersion.V1_12_2);
        List<LegacyJar> legacy = new ArrayList<>(List.of(tinkers, other));

        TinkersApiRelocation1122.apply(mods, legacy, Set.of("modernfoundry"));

        assertEquals(List.of(other), legacy);
        // the pack's files stay as they are: the jar serves as the API library from where it is
        assertTrue(Files.exists(mods.resolve("TConstruct-1.12.2.jar")));
        assertFalse(Files.exists(mods.resolve("1.12.2/api")));
        assertTrue(LegacyApiLibraries1122.holdsInPlace("tconstruct"));
        LegacyApiLibraries1122.clearInPlace();
    }

    @Test
    void laterLaunchesStillAliasTheApiToModernFoundry(@TempDir Path mods) throws Exception {
        // the first launch moved the jar; on the next one it is already in the api folder and no longer among the legacy jars
        Files.createDirectories(mods.resolve("1.12.2/api"));
        Files.writeString(mods.resolve("1.12.2/api/TConstruct-1.12.2.jar"), "api");
        var aliases = org.kylebeep.legacyconnector.loader.LibraryBridges.class.getDeclaredField("userAliases");
        aliases.setAccessible(true);
        Object before = aliases.get(null);
        aliases.set(null, java.util.Map.of());
        try {
            TinkersApiRelocation1122.apply(mods, new ArrayList<>(), Set.of("modernfoundry"));
            assertEquals("modernfoundry", org.kylebeep.legacyconnector.loader.LibraryBridges.alias("tconstruct"));
        } finally {
            aliases.set(null, before);
        }
    }

    @Test
    void leavesTheJarAloneWithoutModernFoundryOrTinkers1710(@TempDir Path mods) throws IOException {
        LegacyJar tinkers = jar(mods.resolve("TConstruct-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
        LegacyJar other = jar(mods.resolve("Other-1.7.10.jar"), "other", LegacyVersion.V1_7_10);
        List<LegacyJar> legacy = new ArrayList<>(List.of(tinkers, other));

        TinkersApiRelocation1122.apply(mods, legacy, Set.of());

        assertEquals(2, legacy.size());
        assertTrue(Files.exists(mods.resolve("TConstruct-1.12.2.jar")));
    }

    @Test
    void bothTinkersVersionsRunSideBySide(@TempDir Path mods) throws IOException {
        // since 9d9986d2c both versions load next to each other (one smeltery for both); only Modern Foundry replaces the 1.12.2 jar
        LegacyJar tinkers = jar(mods.resolve("TConstruct-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
        LegacyJar old = jar(mods.resolve("TConstruct-1.7.10.jar"), "TConstruct", LegacyVersion.V1_7_10);
        List<LegacyJar> legacy = new ArrayList<>(List.of(tinkers, old));

        TinkersApiRelocation1122.apply(mods, legacy, Set.of());

        assertEquals(List.of(tinkers, old), legacy);
        assertTrue(Files.exists(mods.resolve("TConstruct-1.12.2.jar")));
        assertFalse(Files.exists(mods.resolve("1.12.2/api/TConstruct-1.12.2.jar")));
        assertTrue(Files.exists(mods.resolve("TConstruct-1.7.10.jar")));
    }

    @Test
    void keepsAnExistingApiCopyAndStillSkipsTheJar(@TempDir Path mods) throws IOException {
        Files.createDirectories(mods.resolve("1.12.2/api"));
        Files.writeString(mods.resolve("1.12.2/api/TConstruct-1.12.2.jar"), "api");
        LegacyJar tinkers = jar(mods.resolve("TConstruct-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
        List<LegacyJar> legacy = new ArrayList<>(List.of(tinkers));

        TinkersApiRelocation1122.apply(mods, legacy, Set.of("modernfoundry"));

        assertTrue(legacy.isEmpty());
        assertEquals("api", Files.readString(mods.resolve("1.12.2/api/TConstruct-1.12.2.jar")));
    }

    @Test
    void servesTheOldMantleToo_whenAModernMantleAndTinkersAreInstalled(@TempDir Path mods) throws IOException {
        LegacyApiLibraries1122.clearInPlace();
        LegacyJar tinkers = jar(mods.resolve("TConstruct-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
        LegacyJar mantle = jar(mods.resolve("Mantle-1.12.jar"), "mantle", LegacyVersion.V1_12_2);
        LegacyJar mantleOld = jar(mods.resolve("Mantle-1.7.10.jar"), "mantle", LegacyVersion.V1_7_10);
        List<LegacyJar> legacy = new ArrayList<>(List.of(tinkers, mantle, mantleOld));

        TinkersApiRelocation1122.apply(mods, legacy, Set.of("tconstruct", "mantle"));

        assertEquals(List.of(mantleOld), legacy);
        assertTrue(Files.exists(mods.resolve("Mantle-1.12.jar")));
        assertTrue(LegacyApiLibraries1122.holdsInPlace("mantle-1.12"));
        assertTrue(Files.exists(mods.resolve("Mantle-1.7.10.jar")));
        LegacyApiLibraries1122.clearInPlace();
    }

    @Test
    void servesTheOriginalOrAntiqueBesideTinkersClassic(@TempDir Path mods) throws Exception {
        LegacyApiLibraries1122.clearInPlace();
        var aliases = org.kylebeep.legacyconnector.loader.LibraryBridges.class.getDeclaredField("userAliases");
        aliases.setAccessible(true);
        Object before = aliases.get(null);
        aliases.set(null, java.util.Map.of());
        try {
            // Tinkers' Antique keeps the mod id of the original
            LegacyJar antique = jar(mods.resolve("TinkersAntique-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
            List<LegacyJar> legacy = new ArrayList<>(List.of(antique));

            TinkersApiRelocation1122.apply(mods, legacy, Set.of("tinkersclassic"));

            assertTrue(legacy.isEmpty());
            assertTrue(LegacyApiLibraries1122.holdsInPlace("tinkersantique"));
            assertEquals("tinkersclassic", org.kylebeep.legacyconnector.loader.LibraryBridges.alias("tconstruct"));
            assertFalse(TinkersApiRelocation1122.lacksLibrary(mods, Set.of("tinkersclassic")));
        } finally {
            aliases.set(null, before);
            LegacyApiLibraries1122.clearInPlace();
        }
    }

    @Test
    void aTinkers1710ComesBeforeTinkersClassic_andTheOtherNativesToo(@TempDir Path mods) throws IOException {
        LegacyJar tinkers = jar(mods.resolve("TConstruct-1.12.2.jar"), "tconstruct", LegacyVersion.V1_12_2);
        LegacyJar old = jar(mods.resolve("TConstruct-1.7.10.jar"), "TConstruct", LegacyVersion.V1_7_10);
        List<LegacyJar> legacy = new ArrayList<>(List.of(tinkers, old));

        TinkersApiRelocation1122.apply(mods, legacy, Set.of("tinkersclassic"));

        assertEquals(List.of(tinkers, old), legacy);
        assertFalse(TinkersApiRelocation1122.classic(List.of(), Set.of("tinkersclassic", "modernfoundry")));
        assertFalse(TinkersApiRelocation1122.classic(List.of(), Set.of("tinkersclassic", "tconstruct")));
        assertTrue(TinkersApiRelocation1122.classic(List.of(tinkers), Set.of("tinkersclassic")));
    }
}
