package org.kylebeep.legacyconnector.loader.compat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.loader.LegacyJar;
import org.kylebeep.legacyconnector.loader.LegacyVersion;

/**
 * Startup notices for 1.12.2 mods whose content for another mod gets lost because the native mod that took its place is installed without the original
 * jar, whose classes they register with. The mods are told that the original is not there and leave the content out without a word, so the
 * player sees only that a recipe is missing (#799). Mod-specific: Tinkers' Construct.
 */
public final class LibraryNotices1122 {
    private static final String REGISTRY = "slimeknights/tconstruct/library/TinkerRegistry";
    /** {0} is the list of mods. No apostrophes: the loading screen reads it as a message format. */
    static final String TINKERS = "The original Tinkers Construct for 1.12.2 is not installed, so the materials and smeltery recipes of these mods do not reach the 1.21.1 one: {0}. "
            + "Put the 1.12.2 jars of Tinkers Construct and Mantle into mods/1.12.2 (they are only used as a library).";

    private LibraryNotices1122() {}

    /** The notices, each with the names of the mods it is about. */
    public static Map<String, List<String>> find(Path modsDir, Set<String> modern, List<LegacyJar> jars) {
        Map<String, List<String>> out = new LinkedHashMap<>();
        if (!TinkersApiRelocation1122.lacksLibrary(modsDir, modern)) return out;
        // with only Tinkers' Classic beside a Tinkers' Construct 1.7.10, the old mod takes the add-ons' registrations
        if (modern.contains("tinkersclassic") && !modern.contains("modernfoundry") && !modern.contains("tconstruct")
                && !TinkersApiRelocation1122.classic(jars, modern)) return out;
        for (LegacyJar jar : jars) {
            if (jar.version != LegacyVersion.V1_12_2 || jar.mods.isEmpty() || !names(jar.path, REGISTRY)) continue;
            var mod = jar.mods.get(0);
            out.computeIfAbsent(TINKERS, k -> new ArrayList<>()).add(mod.name != null && !mod.name.isBlank() ? mod.name : mod.legacyId);
        }
        return out;
    }

    /** Whether a class of the jar names {@code type}; a jar that cannot be read does not. */
    static boolean names(Path jar, String type) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            for (var entries = zip.entries(); entries.hasMoreElements();) {
                var entry = entries.nextElement();
                if (!entry.getName().endsWith(".class")) continue;
                try (var in = zip.getInputStream(entry)) {
                    if (new String(in.readAllBytes(), StandardCharsets.ISO_8859_1).contains(type)) return true;
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }
}
