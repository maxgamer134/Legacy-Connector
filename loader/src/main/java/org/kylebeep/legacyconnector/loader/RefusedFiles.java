package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipFile;

/**
 * Which left-out files of the mods folders the player is told about on screen, and the text. NeoForge says nothing about a .zip or about a file in
 * {@code mods/<version>/}, so without this a download dropped in as it came did nothing without a word. What a working pack holds on purpose (a .jar
 * that another loader takes from mods/, API jars, a ModLoader or Forge download this layer stands in for, resource packs) stays in the log and the report only.
 */
final class RefusedFiles {
    private static final int SHOWN = 8;

    private RefusedFiles() {}

    /**
     * Whether a file left out for {@code reason} ({@link LeftOutJars}) belongs on the screen. {@code contents} is the file itself, or what was unpacked
     * from it; the player and NeoForge know only {@code file}.
     */
    static boolean worthTelling(Path file, Path contents, boolean versionFolder, String reason) {
        if (reason.startsWith("a Forge or FML distribution") || reason.startsWith("a copy of Legacy Connector")) return false;
        // a .jar in mods/ itself: NeoForge has its own line for one it does not know, or another loader (Sinytra Connector) takes it
        if (!versionFolder && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")) return false;
        return !ApiOnlyArchive.test(contents) && !isPack(contents);
    }

    /** The line for a LaunchWrapper tweaker with no Forge mod in it; {@code engine} is what is known of it, or null. */
    static String tweakerLine(String file, String tweaker, LibraryBridges.EngineMod engine) {
        String line = file + ": a LaunchWrapper tweaker (" + tweaker + "), not a Forge mod; not loaded";
        if (engine == null) return line;
        return line + ": " + engine.reason() + (engine.replacement() == null || engine.replacement().isBlank() ? "" : " (use " + engine.replacement() + ")");
    }

    /** The line for a Forge language provider; {@code replaced}: its NeoForge 1.21.1 build is installed, so nothing is missing. */
    static String providerLine(String file, boolean replaced) {
        return file + ": Forge language provider (FMLModType LANGPROVIDER); NeoForge 1.21.1 cannot load it, so it is not loaded. "
                + (replaced ? "Its NeoForge 1.21.1 build is installed and used instead" : "Install its NeoForge 1.21.1 build for the mods that need it");
    }

    /** The line for a jar out of a translation cache. */
    static String translatedCopyLine(String file) {
        return file + ": a copy of a mod that Legacy Connector already translated, not the original; not loaded. Put the original mod in mods/ instead.";
    }

    /** A resource, data or shader pack: no code, and the folders of a pack at its top. */
    private static boolean isPack(Path archive) {
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            boolean pack = false;
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (n.endsWith(".class")) return false;
                pack |= n.equals("pack.mcmeta") || n.startsWith("assets/") || n.startsWith("data/") || n.startsWith("shaders/");
            }
            return pack;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /** The text of the one warning; {@code lines} are "file: reason", as in the report. */
    static String screenText(List<String> lines) {
        StringBuilder text = new StringBuilder("Legacy Connector did not load ").append(lines.size()).append(" file(s) from the mods folder:");
        for (String line : lines.subList(0, Math.min(SHOWN, lines.size()))) text.append('\n').append(line);
        if (lines.size() > SHOWN) text.append('\n').append("and ").append(lines.size() - SHOWN).append(" more");
        return text.append('\n').append("The whole list is in logs/legacyconnector-report.txt (warnings.refusedFiles=false in config/legacyconnector.properties turns this message off).").toString();
    }
}
