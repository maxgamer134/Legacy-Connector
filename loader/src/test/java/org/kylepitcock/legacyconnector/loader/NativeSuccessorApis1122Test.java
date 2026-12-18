package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NativeSuccessorApis1122Test {
    private static LegacyJar jar(Path path, String id) throws IOException {
        Files.writeString(path, "x");
        LegacyJar jar = new LegacyJar(path);
        jar.version = LegacyVersion.V1_12_2;
        LegacyModDecl mod = new LegacyModDecl();
        mod.legacyId = id;
        jar.mods.add(mod);
        return jar;
    }

    private static Path mods(Path root, String config) throws IOException {
        Path mods = Files.createDirectories(root.resolve("mods"));
        if (config != null) {
            Files.createDirectories(root.resolve("config"));
            Files.writeString(root.resolve("config/legacyconnector.properties"), config);
        }
        return mods;
    }

    @AfterEach
    void forget() {
        LegacyApiLibraries1122.clearInPlace();
    }

    @Test
    void onByDefault_theJarServesAsTheApiLibraryWhereItIs(@TempDir Path root) throws IOException {
        Path mods = mods(root, null);
        LegacyJar forest = jar(mods.resolve("twilightforest-1.12.2.jar"), "twilightforest");
        List<LegacyJar> legacy = new ArrayList<>(List.of(forest));

        NativeSuccessorApis1122.apply(mods, legacy, Set.of("twilightforest"), List.of());

        assertTrue(NativeSuccessorApis1122.enabled());
        assertTrue(legacy.isEmpty());
        assertEquals("x", Files.readString(mods.resolve("twilightforest-1.12.2.jar")));
        assertFalse(Files.exists(mods.resolve("1.12.2")));
        assertTrue(LegacyApiLibraries1122.holdsInPlace("twilightforest"));
    }

    @Test
    void switchedOff_theOriginalJarRunsAndNoFileIsTouched(@TempDir Path root) throws IOException {
        Path mods = mods(root, "experimental.nativeApiLibraries = false\n");
        LegacyJar forest = jar(mods.resolve("twilightforest-1.12.2.jar"), "twilightforest");
        List<LegacyJar> legacy = new ArrayList<>(List.of(forest));

        NativeSuccessorApis1122.apply(mods, legacy, Set.of("twilightforest"), List.of());

        assertFalse(NativeSuccessorApis1122.enabled());
        assertEquals(List.of(forest), legacy);
        assertEquals("x", Files.readString(mods.resolve("twilightforest-1.12.2.jar")));
        assertFalse(Files.exists(mods.resolve("1.12.2")));
        assertFalse(LegacyApiLibraries1122.holdsInPlace("twilightforest"));
    }

    @Test
    void switchedOnExplicitly_theJarServesAsTheApiLibraryWhereItIs(@TempDir Path root) throws IOException {
        Path mods = mods(root, "experimental.nativeApiLibraries = true\n");
        LegacyJar forest = jar(mods.resolve("twilightforest-1.12.2.jar"), "twilightforest");
        LegacyJar addon = jar(mods.resolve("addon.jar"), "addon");
        List<LegacyJar> legacy = new ArrayList<>(List.of(forest, addon));

        NativeSuccessorApis1122.apply(mods, legacy, Set.of("twilightforest"), List.of());

        assertTrue(NativeSuccessorApis1122.enabled());
        assertEquals(List.of(addon), legacy);
        assertEquals("x", Files.readString(mods.resolve("twilightforest-1.12.2.jar")));
        assertFalse(Files.exists(mods.resolve("1.12.2")));
        assertTrue(LegacyApiLibraries1122.holdsInPlace("twilightforest"));
    }

    @Test
    void excludedIdsKeepRunning(@TempDir Path root) throws IOException {
        Path mods = mods(root, "experimental.nativeApiLibraries = true\nmods.nativeApi.exclude = twilightforest\n");
        LegacyJar forest = jar(mods.resolve("twilightforest-1.12.2.jar"), "twilightforest");
        List<LegacyJar> legacy = new ArrayList<>(List.of(forest));

        NativeSuccessorApis1122.apply(mods, legacy, Set.of("twilightforest"), List.of());

        assertEquals(List.of(forest), legacy);
        assertFalse(LegacyApiLibraries1122.holdsInPlace("twilightforest"));
    }
}
