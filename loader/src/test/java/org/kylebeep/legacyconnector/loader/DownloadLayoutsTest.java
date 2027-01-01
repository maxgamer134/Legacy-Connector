package org.kylebeep.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.kylebeep.legacyconnector.loader.StandInArchives.mod;
import static org.kylebeep.legacyconnector.loader.StandInArchives.text;
import static org.kylebeep.legacyconnector.loader.StandInArchives.write;
import static org.kylebeep.legacyconnector.loader.StandInArchives.zip;

import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** One mod's download with many archives in it, or with several builds of the mod. Uses only what the locator had before. */
class DownloadLayoutsTest {
    @Test
    void modsAndCoremodsFoldersOfOneDownloadAreUnpacked(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("readme.txt", text("copy the coremods and mods folders"));
        f.put("coremods/lagoon.jar", zip(Map.of("META-INF/MANIFEST.MF", text("Manifest-Version: 1.0\r\nFMLCorePlugin: lagoon.Plugin\r\n\r\n"))));
        for (String m : List.of("mod_Config", "mod_Ai", "mod_Render", "mod_Build", "mod_Weather")) f.put("mods/" + m + ".zip", mod(m));
        f.put("mods/Lagoon v5.0a for MC v1.4.7.zip", mod("mod_Lagoon"));
        Path outer = write(dir.resolve("lagoon-5.0.0a.zip"), f);
        assertEquals(0, LegacyModLocator.modpackArchiveSize(outer));
        List<String> names = LegacyModLocator.bundledMods(outer, dir.resolve("nested")).stream().map(p -> p.getFileName().toString()).toList();
        assertTrue(names.contains("lagoon-5.0.0a-mod_Ai.zip") && names.contains("lagoon-5.0.0a-Lagoon v5.0a for MC v1.4.7.zip"), names.toString());
    }

    @Test
    void ofADownloadsBuildsTheClientOneForTheLoaderIsKept(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        for (String build : List.of("Client Standalone ab-cd", "Client Standalone ef-gh", "Client for ModLoader or Minecraft Forge",
                "Server Standalone ij", "Server for Minecraft Forge or MCPC+")) {
            f.put("Swift Climbing " + build + ".zip", mod("mod_Swift" + f.size()));
        }
        f.put("Swift Climbing Server for Bukkit.zip", zip(Map.of("SwiftClimbing.jar", new byte[0])));
        Path outer = write(dir.resolve("MC 1.4.7 - Swift Climbing 12.5.zip"), f);
        assertEquals(0, LegacyModLocator.modpackArchiveSize(outer));
        List<String> names = LegacyModLocator.bundledMods(outer, dir.resolve("nested")).stream().map(p -> p.getFileName().toString()).toList();
        assertEquals(List.of("MC 1.4.7 - Swift Climbing 12.5-Swift Climbing Client for ModLoader or Minecraft Forge.zip"), names);
    }

    @Test
    void theCopiesForModdersAreLeftOut(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        for (String m : List.of("SwiftClimbing", "SwiftRender")) {
            f.put(m + "-1.7.10-15.6.jar", mod("mod_" + m));
            f.put("development/" + m + "-dev-1.7.10-15.6.jar", mod("mod_" + m + "Dev"));
            f.put("development/" + m + "-src-1.7.10-15.6.zip", mod("mod_" + m + "Src"));
        }
        Path outer = write(dir.resolve("Swift Climbing 15.6.zip"), f);
        assertEquals(0, LegacyModLocator.modpackArchiveSize(outer));
        List<String> names = LegacyModLocator.bundledMods(outer, dir.resolve("nested")).stream().map(p -> p.getFileName().toString()).toList();
        assertEquals(List.of("Swift Climbing 15.6-SwiftClimbing-1.7.10-15.6.jar", "Swift Climbing 15.6-SwiftRender-1.7.10-15.6.jar"), names);
    }

    @Test
    void filesOfOneNameInTwoFoldersAreTwoFiles(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("apples/Orchard.zip", mod("mod_Apples"));
        f.put("bees/Orchard.zip", mod("mod_Bees"));
        f.put("copy/Orchard.zip", f.get("bees/Orchard.zip"));
        List<Path> mods = LegacyModLocator.bundledMods(write(dir.resolve("Orchard-1.0.zip"), f), dir.resolve("nested"));
        assertEquals(2, new java.util.HashSet<>(mods).size(), mods.toString());
        assertEquals(2, mods.size(), mods.toString());
    }

    @Test
    void aPacksConfigFolderCountsInAnySpelling(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("Config/a.cfg", text("a"));
        f.put("CoreMods/core.jar", mod("mod_Core"));
        for (int i = 0; i < 6; i++) f.put("Mods/other" + (char) ('a' + i) + ".jar", mod("mod_Other" + i));
        f.put("Mods/Lagoon.jar", mod("mod_Lagoon"));
        assertEquals(8, LegacyModLocator.modpackArchiveSize(write(dir.resolve("Lagoon.zip"), f)));
    }

    @Test
    void aZippedModpackNamedAfterOneOfItsModsIsStillRefused(@TempDir Path dir) throws IOException {
        Map<String, byte[]> f = new LinkedHashMap<>();
        f.put("mods/Lagoon.jar", mod("mod_Lagoon"));
        for (int i = 0; i < 6; i++) f.put("mods/other" + (char) ('a' + i) + ".jar", mod("mod_" + i));
        assertEquals(7, LegacyModLocator.modpackArchiveSize(write(dir.resolve("lagoon-pack.zip"), f)), "no coremods/ folder");
        f.put("coremods/core.jar", mod("mod_Core"));
        f.put("config/lagoon.cfg", text("a=1"));
        assertEquals(8, LegacyModLocator.modpackArchiveSize(write(dir.resolve("lagoon.zip"), f)), "a pack brings its config/");
    }
}
