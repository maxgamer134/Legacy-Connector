package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Whether a mod's settings files were used by its build for another Minecraft version before (the record the loader keeps,
 * {@code loader.ConfigCopies}): an old mod may stop at an entry only the other build knows, as it would have in the old game with that file.
 */
final class EarlierBuild {
    private EarlierBuild() {}

    /** What a failure while loading may come from, as a sentence to put behind it; empty when no other build ran in this folder before. */
    static String hint(LegacyModRecord mod, String phase, Throwable cause) {
        if (!phase.equals("construction") && !phase.equals("preInit") && !phase.equals("init") && !phase.equals("postInit")) return "";
        // a missing class or method is no matter of settings
        for (Throwable t = cause; t != null && t.getCause() != t; t = t.getCause()) if (t instanceof LinkageError || t instanceof ClassNotFoundException) return "";
        return hint(Path.of(System.getProperty("user.dir"), ".legacyconnector"), mod.legacyId, mod.minecraftVersion());
    }

    /** {@code version}: the Minecraft version the build that failed was written for; it may have run beside the other. */
    static String hint(Path layer, String modId, String version) {
        Path record = layer.resolve("config-users.tsv");
        if (!Files.isRegularFile(record)) return "";
        String key = modId.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        try {
            for (String line : Files.readAllLines(record, StandardCharsets.UTF_8)) {
                String[] parts = line.split("\t", -1);
                if (parts.length != 4 || !parts[0].equals(key) || parts[2].isEmpty()) continue;
                java.util.List<String> before = java.util.Arrays.stream(parts[2].split(",")).filter(v -> !v.equals(version)).toList();
                if (before.isEmpty()) return "";
                return ". The Minecraft " + String.join(" and ", before) + " build of this mod used the same config folder before: if this one cannot read a file it left there, close the game and"
                        + " move that file away, and the mod writes its own (.legacyconnector/config-before/" + before.get(0) + " has a copy)";
            }
        } catch (IOException | RuntimeException e) {
            // no hint then
        }
        return "";
    }
}
