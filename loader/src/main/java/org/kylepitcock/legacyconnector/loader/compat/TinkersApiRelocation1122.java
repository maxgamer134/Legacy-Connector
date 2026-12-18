package org.kylepitcock.legacyconnector.loader.compat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import org.kylepitcock.legacyconnector.loader.LegacyJar;
import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.kylepitcock.legacyconnector.loader.LibraryBridges;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2 Tinkers' Construct next to a modern one (Modern Foundry, or Neo Tinkers' which keeps the id {@code tconstruct}). The original mod is not run: its jar is taken out of the list of
 * mods to translate and, where it is (the pack's files are never moved), serves add-ons as an API-only library (see the wiki, "Original 1.12.2
 * APIs alongside a native replacement"). Next to Tinkers' Construct 1.7.10 both run side by side (the 1.12.2 copy keeps the id, the newer
 * version wins). Labelled, isolated and easy to remove; keyed by mod id.
 */
public final class TinkersApiRelocation1122 {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String LEGACY_ID = "tconstruct";
    private static final String FOUNDRY_ID = "modernfoundry";
    private static final String MANTLE_ID = "mantle";

    private TinkersApiRelocation1122() {}

    /** Removes a 1.12.2 Tinkers' Construct jar from {@code legacy} when the modern successor is installed and serves it as the API library. */
    public static void apply(Path modsDir, List<LegacyJar> legacy, Set<String> modernIds) {
        if (modernIds == null) return;
        boolean foundry = modernIds.contains(FOUNDRY_ID);
        if (!foundry && !modernIds.contains(LEGACY_ID)) return;
        String name = foundry ? "Modern Foundry" : "Neo Tinkers'";
        Path apiDir = modsDir.resolve("1.12.2").resolve("api");
        boolean moved = move(apiDir, legacy, LEGACY_ID, "Tinkers' Construct", name);
        // also on later launches, when the jar already sits in the api folder: the add-ons' dependency and the API library need the alias
        if (foundry && (moved || holds(apiDir, LEGACY_ID))) LibraryBridges.addDefaultAlias(LEGACY_ID, FOUNDRY_ID);
        // The old Tinkers API is built on the old Mantle's classes, which a modern Mantle (same mod id) no longer has
        if (modernIds.contains(MANTLE_ID)) {
            move(apiDir, legacy, MANTLE_ID, "Mantle", "a modern Mantle");
            if (holds(apiDir, "tconstruct") && !holds(apiDir, MANTLE_ID)) {
                LOG.warn("Legacy Connector: Tinkers' add-ons also need the 1.12.2 Mantle jar: put it into {}", apiDir);
            }
        }
    }

    /** Takes the 1.12.2 jars of a mod id out of the mods to translate; they serve as API libraries where they are. True when there was one. */
    private static boolean move(Path apiDir, List<LegacyJar> legacy, String id, String title, String replacement) {
        boolean found = false;
        for (LegacyJar jar : List.copyOf(legacy)) {
            if (jar.version != LegacyVersion.V1_12_2 || !jar.hasMods() || jar.mods.stream().noneMatch(m -> id.equals(m.modernId()))) continue;
            Path path = jar.path;
            if (path == null || path.getParent() != null && path.getParent().equals(apiDir)) continue;
            found = true;
            legacy.remove(jar);
            // a copy the user already put into the api folder serves; this one is only kept from running
            if (!Files.exists(apiDir.resolve(path.getFileName()))) org.kylepitcock.legacyconnector.loader.LegacyApiLibraries1122.addInPlace(path);
            LOG.info("Legacy Connector: {} 1.12.2 is not loaded because {} is installed; {} serves as its API library", title, replacement, path.getFileName());
        }
        return found;
    }

    private static boolean holds(Path apiDir, String namePart) {
        if (org.kylepitcock.legacyconnector.loader.LegacyApiLibraries1122.holdsInPlace(namePart)
                || namePart.equals(LEGACY_ID) && org.kylepitcock.legacyconnector.loader.LegacyApiLibraries1122.holdsInPlace("tinkers")) return true;
        if (!Files.isDirectory(apiDir)) return false;
        try (var files = Files.list(apiDir)) {
            return files.anyMatch(f -> {
                String file = f.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
                return file.endsWith(".jar") && (file.contains(namePart) || namePart.equals(LEGACY_ID) && file.contains("tinkers"));
            });
        } catch (IOException e) {
            return false;
        }
    }
}
