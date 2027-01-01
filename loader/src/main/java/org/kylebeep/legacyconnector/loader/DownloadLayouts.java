package org.kylebeep.legacyconnector.loader;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The layouts of a mod's own download that holds several archives: whether they are one mod's (not a zipped modpack), and which of its builds a player
 * would have installed. Both go by the file names alone, and by general words only.
 */
final class DownloadLayouts {
    /** More archives than this is a collection of mods whatever it is called. */
    private static final int MAX_DOWNLOAD_ARCHIVES = 16;
    /** Words of a file name that say nothing about which mod it is. */
    private static final Set<String> NOISE = Set.of("mc", "minecraft", "for", "mod", "mods");
    /** Words that say which build of a mod an archive is. */
    private static final Set<String> BUILD = Set.of("client", "server", "universal", "standalone", "forge", "modloader", "modloadermp", "bukkit", "spigot",
            "mcpc", "cauldron", "or", "and");
    /** Words of a file or folder name for what a mod's download brings for other modders. */
    private static final Set<String> FOR_MODDERS = Set.of("dev", "development", "deobf", "src", "sources", "javadoc", "javadocs");

    private DownloadLayouts() {}

    /**
     * The words of a file or entry name: extension off, lower case, letters only, no single letters and no noise. Of its folders only the words that say
     * which build it is, after the name ({@code client/Name.zip}).
     */
    static List<String> words(String name) {
        String n = name.substring(name.lastIndexOf('/') + 1).replaceAll("(?i)[.](zip|jar)$", "").toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String w : n.split("[^a-z]+")) if (w.length() > 1 && !NOISE.contains(w)) out.add(w);
        for (String w : folderWords(name)) if (BUILD.contains(w) && !out.contains(w)) out.add(w);
        return out;
    }

    private static String[] folderWords(String name) {
        return name.substring(0, name.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT).split("[^a-z]+");
    }

    /** The archives a player would install: without the sources and the copies for a development environment, unless there is nothing else. */
    static List<String> forPlayers(List<String> archives) {
        List<String> out = archives.stream().filter(a -> java.util.Collections.disjoint(words(a), FOR_MODDERS)
                && java.util.Arrays.stream(folderWords(a)).noneMatch(FOR_MODDERS::contains)).toList();
        return out.isEmpty() ? archives : out;
    }

    /**
     * Whether more than a handful of archives are still one mod's download: every one carries the download's name (builds or modules of one mod), or
     * they are laid out as the folders to copy into the game ({@code mods/} and {@code coremods/}) and one carries the name. A modpack has neither: its
     * archives are named after many mods, and it usually brings {@code config/}.
     */
    static boolean oneModsDownload(String downloadName, List<String> archives, Collection<String> entries) {
        if (archives.size() > MAX_DOWNLOAD_ARCHIVES) return false;
        for (String e : entries) if (("/" + e.toLowerCase(Locale.ROOT)).contains("/config/")) return false;
        String key = String.join("", words(downloadName));
        if (key.length() < 5) return false;
        long named = archives.stream().filter(a -> String.join("", words(a)).startsWith(key)).count();
        if (named == archives.size()) return true;
        return named > 0 && archives.stream().allMatch(a -> a.matches("(?i)(.*/)?(core)?mods/[^/]+"))
                && archives.stream().anyMatch(a -> a.matches("(?i)(.*/)?coremods/[^/]+"));
    }

    /**
     * Of a download's archives that are all named after one mod, those that are another build of it than the one for this side and for a mod loader
     * ({@code Client}/{@code Server}, a server platform, a "Standalone" copy for minecraft.jar), with the reason. Empty when the names do not say so.
     * {@code side} is "CLIENT" or "SERVER".
     */
    static Map<String, String> otherBuilds(List<String> mods, String side) {
        Map<String, String> dropped = new LinkedHashMap<>();
        if (mods.size() < 2) return dropped;
        List<List<String>> words = mods.stream().map(DownloadLayouts::words).toList();
        int common = 0;
        int shortest = words.stream().mapToInt(List::size).min().orElse(0);
        while (common < shortest) {
            int at = common;
            if (!words.stream().allMatch(w -> w.get(at).equals(words.get(0).get(at)))) break;
            common++;
        }
        if (common == 0 || String.join("", words.get(0).subList(0, common)).length() < 5) return dropped;
        Map<String, Set<String>> left = new LinkedHashMap<>(); // what each name says beyond the mod's
        Map<String, Map<String, Set<String>>> modules = new LinkedHashMap<>(); // the builds of each module: the words before the first build word name it
        for (int i = 0; i < mods.size(); i++) {
            List<String> rest = words.get(i).subList(common, words.get(i).size());
            left.put(mods.get(i), Set.copyOf(rest));
            int build = 0;
            while (build < rest.size() && !BUILD.contains(rest.get(build))) build++;
            // a name without a build word is a module for every side, never another build
            if (build < rest.size()) modules.computeIfAbsent(String.join(" ", rest.subList(0, build)), k -> new LinkedHashMap<>()).put(mods.get(i), Set.copyOf(rest));
        }
        drop(left, dropped, DownloadLayouts::forAServerPlatform, "a build for a server platform that is not this one");
        for (Map<String, Set<String>> builds : modules.values()) {
            builds.keySet().removeAll(dropped.keySet());
            dropOtherBuilds(builds, dropped, side);
        }
        return dropped;
    }

    /** Of the builds of one module, those that are not for this side or not for a mod loader. */
    private static void dropOtherBuilds(Map<String, Set<String>> left, Map<String, String> dropped, String side) {
        if (left.values().stream().anyMatch(r -> r.contains("forge") || r.contains("modloader"))) {
            drop(left, dropped, r -> r.contains("standalone"), "the build to copy into minecraft.jar; the one for a mod loader is loaded");
        }
        if (left.values().stream().anyMatch(r -> r.contains("forge"))) {
            drop(left, dropped, r -> r.contains("modloadermp") && !r.contains("forge"), "the ModLoaderMp build; the one for Forge is loaded");
        }
        boolean clientOnly = left.values().stream().anyMatch(r -> r.contains("client") && !r.contains("server"));
        boolean serverOnly = left.values().stream().anyMatch(r -> r.contains("server") && !r.contains("client"));
        if (!clientOnly || !serverOnly) return;
        String mine = "SERVER".equals(side) ? "server" : "client", other = mine.equals("server") ? "client" : "server";
        drop(left, dropped, r -> r.contains(other) && !r.contains(mine), "the " + other + " build");
        if (left.values().stream().anyMatch(r -> r.contains(mine))) {
            drop(left, dropped, r -> !r.contains(mine) && !r.contains("universal") && BUILD.containsAll(r), "the " + mine + " build is loaded");
        }
    }

    private static boolean forAServerPlatform(Set<String> rest) {
        if (rest.contains("bukkit") || rest.contains("spigot")) return true;
        return (rest.contains("mcpc") || rest.contains("cauldron")) && !rest.contains("forge") && !rest.contains("modloader") && !rest.contains("universal");
    }

    /** Moves the matching names from {@code left} to {@code dropped}, unless that would leave nothing. */
    private static void drop(Map<String, Set<String>> left, Map<String, String> dropped, java.util.function.Predicate<Set<String>> which, String reason) {
        List<String> out = left.entrySet().stream().filter(e -> which.test(e.getValue())).map(Map.Entry::getKey).toList();
        if (out.size() == left.size()) return;
        for (String name : out) {
            left.remove(name);
            dropped.put(name, reason);
        }
    }
}
