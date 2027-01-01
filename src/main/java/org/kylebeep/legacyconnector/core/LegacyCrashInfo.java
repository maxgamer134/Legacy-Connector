package org.kylebeep.legacyconnector.core;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.neoforged.fml.CrashReportCallables;
import net.neoforged.fml.ModList;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * Puts the layer into crash reports: a header that says translated legacy mods are running (so a crash in one is reported to
 * Legacy Connector first, not to the legacy mod's author, who never saw 1.21.1), and a "System Details" section listing them
 * (id, version, Minecraft version it was built for, jar). Large packs have hundreds, so the list is capped.
 */
public final class LegacyCrashInfo {
    private static final int MAX_LISTED = 300;
    private static final String ISSUES = "https://github.com/KyleBeep/Legacy-Connector/issues";

    private LegacyCrashInfo() {}

    public static void register() {
        CrashReportCallables.registerHeader(LegacyCrashInfo::header);
        CrashReportCallables.registerCrashCallable("Legacy Connector legacy mods", LegacyCrashInfo::describe, () -> !LegacyMods.isEmpty() || !inPlace().isEmpty());
    }

    static String header() {
        return header(LegacyMods.all().size() + inPlace().size());
    }

    static String header(int mods) {
        if (mods == 0) return "Legacy Connector is installed (no legacy mods loaded).";
        return "Legacy Connector is running " + mods + " translated legacy mod(s). If this crash involves one of them, report it at "
                + ISSUES + " (not to the mod's author: it was never built for this Minecraft version). Mod list below, under 'Legacy Connector legacy mods'.";
    }

    /** A mod translated in place (1.13.2 to 1.20.1, Forge or Fabric): an ordinary mod of the game's own list, so it has no {@link LegacyModRecord}. */
    record InPlace(String id, String source) {}

    /** The in-place mods by id, from the loader's lists; empty rather than a failure, as a crash report must never fail because of its own extras. */
    static List<InPlace> inPlace() {
        try {
            return inPlace(Flags.FORGE1201_MODS.get(""), Flags.FORGE1201_SOURCES.get(""), Flags.FABRIC1201_MODS.get(""));
        } catch (RuntimeException | LinkageError e) {
            return List.of();
        }
    }

    static List<InPlace> inPlace(String forge, String sources, String fabric) {
        Map<String, String> versions = new HashMap<>();
        for (String entry : sources.split(",")) {
            int eq = entry.indexOf('=');
            if (eq > 0) versions.put(entry.substring(0, eq).strip(), entry.substring(eq + 1).strip());
        }
        Map<String, InPlace> out = new TreeMap<>();
        for (String id : forge.split(",")) if (!id.isBlank()) out.put(id.strip(), new InPlace(id.strip(), versions.getOrDefault(id.strip(), "1.20.1")));
        for (String id : fabric.split(",")) if (!id.isBlank()) out.putIfAbsent(id.strip(), new InPlace(id.strip(), "Fabric"));
        return List.copyOf(out.values());
    }

    /** One line of the list; the version and the file come from the game's mod list, which does not have a mod that failed early. */
    private static String line(InPlace m) {
        String version = "";
        String jar = "";
        try {
            ModList list = ModList.get();
            var container = list == null ? null : list.getModContainerById(m.id()).orElse(null);
            if (container != null) {
                version = " " + container.getModInfo().getVersion();
                jar = " from " + container.getModInfo().getOwningFile().getFile().getFileName();
            }
        } catch (RuntimeException | LinkageError ignored) {
            // the id and its version are enough
        }
        return m.id() + version + " (built for " + m.source() + ")" + jar;
    }

    static String describe() {
        List<LegacyModRecord> mods = LegacyMods.ordered();
        List<InPlace> inPlace = inPlace();
        int total = mods.size() + inPlace.size();
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (LegacyModRecord m : mods) {
            if (shown++ >= MAX_LISTED) {
                sb.append("\n\t... and ").append(total - MAX_LISTED).append(" more");
                return sb.toString();
            }
            sb.append("\n\t").append(m.legacyId).append(' ').append(m.modVersion()).append(" (built for ").append(m.version).append(')');
            String jar = jarName(m);
            if (jar != null) sb.append(" from ").append(jar);
            if (!m.legacyId.equalsIgnoreCase(m.modernId)) sb.append(" as ").append(m.modernId);
        }
        for (InPlace m : inPlace) {
            if (shown++ >= MAX_LISTED) {
                sb.append("\n\t... and ").append(total - MAX_LISTED).append(" more");
                break;
            }
            sb.append("\n\t").append(line(m));
        }
        return sb.toString();
    }

    private static String jarName(LegacyModRecord m) {
        try {
            Path installed = m.installedFile();
            if (installed != null) return installed.getFileName().toString();
            if (m.metadata != null && m.metadata.has("sourcePath")) return Path.of(m.metadata.get("sourcePath").getAsString()).getFileName().toString();
        } catch (RuntimeException ignored) {
            // a crash report must never fail because of its own extras
        }
        return null;
    }
}
