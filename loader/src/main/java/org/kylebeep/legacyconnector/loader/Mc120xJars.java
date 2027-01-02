package org.kylebeep.legacyconnector.loader;

import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

/**
 * Minecraft 1.20.2 to 1.20.6 jars, Forge (48 to 50) and NeoForge (20.2 to 20.6): the releases between the 1.20.1 the layer translates and its 1.21.1
 * host. Such a jar is hosted by the same in-place chain as a 1.20.1 one ({@link LegacyJar#version}) and carries its release in {@link LegacyJar#release},
 * which selects its forward stage ({@code transform.ForwardStage}): the 1.20.1 tables, minus what had changed by that release, plus what NeoForge and
 * Forge changed after it. Toggle {@code versions.minecraft120<n>} per release. docs/wiki/In-Between-Versions.md.
 */
public final class Mc120xJars {
    /** Oldest first; each also names the folder {@code mods/<release>/}. */
    public static final List<String> RELEASES = List.of("1.20.2", "1.20.3", "1.20.4", "1.20.5", "1.20.6");

    private static volatile List<String> off = List.of();

    private Mc120xJars() {}

    /** {@code versions.minecraft1202} ... {@code versions.minecraft1206}. */
    public static String configKey(String release) {
        return "versions.minecraft" + release.replace(".", "");
    }

    /** Reads the toggles from the layer's config; called once per startup by the locator. */
    public static void configure(Properties config) {
        off = RELEASES.stream().filter(r -> "false".equalsIgnoreCase(config.getProperty(configKey(r), "").trim())).toList();
    }

    public static boolean isRelease(String release) {
        return release != null && RELEASES.contains(release);
    }

    public static boolean enabled(String release) {
        return !off.contains(release);
    }

    /**
     * The release of a jar made for 1.20.2 to 1.20.6, or null for every other jar (also when its release is switched off).
     *
     * @param mc            the {@code minecraft} dependency range, or null
     * @param forgeMajor    the lower bound of the {@code forge} dependency or the loader version (-1: none)
     * @param neoForgeRange the {@code neoforge} dependency range, or null
     */
    static String release(Path path, String mc, int forgeMajor, String neoForgeRange) {
        String found = detect(path, mc, forgeMajor, neoForgeRange);
        return found != null && enabled(found) ? found : null;
    }

    /** Classes Minecraft had from a release on; only those whose older form the layer translates differently. */
    private static final java.util.Map<String, List<String>> FIRST_IN = java.util.Map.of("1.20.3", List.of("net/minecraft/client/gui/components/Checkbox$Builder",
            "net/minecraft/world/scores/ScoreHolder", "net/minecraft/world/scores/ScoreAccess"));

    /**
     * The release {@code found}, or a later one of the stated range whose classes the jar names: a metadata range that starts at a release older than the
     * one the jar was built with (a template's lower bound) would otherwise choose the older release's tables. A version folder keeps its say.
     */
    static String byClasses(java.util.zip.ZipFile zip, Path path, String mc, String found) {
        if (folderOf(path) != null || mc == null) return found;
        String later = found;
        for (var marker : FIRST_IN.entrySet()) {
            if (marker.getKey().compareTo(later) <= 0 || !holds(mc, marker.getKey()) || !enabled(marker.getKey()) || !names(zip, marker.getValue())) continue;
            later = marker.getKey();
        }
        return later;
    }

    /** Whether a class of the jar names one of {@code classes} (they stand in its constant pool as they are written). */
    private static boolean names(java.util.zip.ZipFile zip, List<String> classes) {
        for (var entries = zip.entries(); entries.hasMoreElements();) {
            var entry = entries.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            try (var in = zip.getInputStream(entry)) {
                String bytes = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1);
                if (classes.stream().anyMatch(bytes::contains)) return true;
            } catch (java.io.IOException e) {
                return false; // the translation reports a jar it cannot read
            }
        }
        return false;
    }

    /**
     * The release of a jar whose {@code mods.toml} needs {@code neoforge} and not {@code forge}, though its Minecraft range also holds 1.20.1 (a template's
     * lower bound): NeoForge 1.20.1 still went by the name {@code forge}, so this is a 1.20.2 or later build, and hosted as 1.20.1 it misses the classes
     * NeoForge had by then. Null for every other jar.
     */
    static String byNeoForge(Path path, String mc, String forgeRange, String neoForgeRange) {
        if (neoForgeRange == null || forgeRange != null) return null;
        String folder = folderOf(path), neo = fromNeoForge(neoForgeRange);
        if (mc != null && !mc.contains("${") && !LegacyJarInspector.namesNoVersion(mc) && RELEASES.stream().noneMatch(r -> holds(mc, r))) return null;
        String release = folder != null ? folder : neo != null ? neo : "1.20.4";
        return enabled(release) ? release : null;
    }

    private static final java.util.regex.Pattern SRG_ID = java.util.regex.Pattern.compile("[mf]_\\d+_");

    /**
     * 1.20.4 for a Forge jar that states no Minecraft version and names an SRG id 1.20.1 does not have ({@code newerIds}): it was compiled against a later
     * game, and taken for a 1.20.1 one it keeps those names unmapped, so calls fail and overrides are never called. Null otherwise.
     */
    static String bySrgIds(java.util.zip.ZipFile zip, Path path, String mc, java.util.function.Supplier<java.util.Set<String>> newerIds) {
        if (mc != null && !mc.isBlank() && !mc.contains("${") && !LegacyJarInspector.namesNoVersion(mc)) return null;
        // a version folder says which release: it is honoured here even beside a Forge bound too low to name one
        String release = folderOf(path) != null ? folderOf(path) : "1.20.4";
        if (!enabled(release)) return null;
        java.util.Set<String> ids = null;
        for (var entries = zip.entries(); entries.hasMoreElements();) {
            var entry = entries.nextElement();
            if (!entry.getName().endsWith(".class")) continue;
            try (var in = zip.getInputStream(entry)) {
                var found = SRG_ID.matcher(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.ISO_8859_1));
                while (found.find()) {
                    if (ids == null) ids = newerIds.get();
                    if (ids.contains(found.group())) return release;
                }
            } catch (java.io.IOException e) {
                return null; // the translation reports a jar it cannot read
            }
        }
        return null;
    }

    private static String detect(Path path, String mc, int forgeMajor, String neoForgeRange) {
        String folder = folderOf(path);
        boolean stated = mc != null && !mc.isBlank() && !mc.contains("${") && !LegacyJarInspector.namesNoVersion(mc);
        if (stated) {
            // 1.20 and 1.20.1 belong to the 1.20.1 handling, whatever else the range holds
            if (LegacyJarInspector.rangeContains(mc, new int[] {1, 20, 1}) || LegacyJarInspector.rangeContains(mc, new int[] {1, 20})) return null;
            if (folder != null && holds(mc, folder)) return folder;
            // the oldest release the range holds: its API is the one the jar was built against
            return RELEASES.stream().filter(r -> holds(mc, r)).findFirst().orElse(null);
        }
        String neo = fromNeoForge(neoForgeRange);
        if (neo != null) return folder != null ? folder : neo;
        // Forge 48 is 1.20.2, 49 is 1.20.3 and 1.20.4, 50 is 1.20.6 (none was made for 1.20.5)
        String forge = forgeMajor == 48 ? "1.20.2" : forgeMajor == 49 ? "1.20.4" : forgeMajor == 50 ? "1.20.6" : null;
        if (forge != null) return folder != null ? folder : forge;
        return forgeMajor < 0 && neoForgeRange == null ? folder : null;
    }

    private static boolean holds(String range, String release) {
        return LegacyJarInspector.rangeContains(range, new int[] {1, 20, Integer.parseInt(release.substring(5))}) || range.strip().equals(release);
    }

    /** NeoForge 20.N is Minecraft 1.20.N; null for another NeoForge line. */
    private static String fromNeoForge(String range) {
        if (range == null) return null;
        var m = java.util.regex.Pattern.compile("[\\[(]?\\s*20\\.([2-6])(?![0-9])").matcher(range);
        return m.find() ? "1.20." + m.group(1) : null;
    }

    static String folderOf(Path path) {
        if (path == null || path.getParent() == null || path.getParent().getFileName() == null) return null;
        String folder = path.getParent().getFileName().toString();
        return RELEASES.contains(folder) ? folder : null;
    }
}
