package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassReader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * An archive from before Minecraft 1.3 that holds the client's and the server's build of a mod side by side, for the player to copy one of them by hand: each in a
 * folder of its own ({@code minecraft/mod_X.class} and {@code server/mod_X.class}), or one as an archive inside ({@code Client/place in mods/x.zip} beside
 * {@code Server/mod_X.class}). Read as one jar the two builds' classes, which have the same names, replaced each other. Each build becomes a jar here;
 * {@link LegacyModLocator#otherSideBuilds} keeps the one for the running side.
 */
public final class TwoBuildArchive {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");

    private TwoBuildArchive() {}

    /**
     * One jar per build, or none when {@code archive} is no such archive: a class that lies where its name says ends the look at once. A folder of classes without a
     * ModLoader entry class (an optional edit of the game: "Experimental Nanosuit File/gs.class") was a choice of the player's and goes into no build.
     */
    public static List<Path> split(Path archive, Path nestedDir) {
        String lower = archive.getFileName().toString().toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".zip") && !lower.endsWith(".jar")) return List.of();
        try (ZipFile zip = new ZipFile(archive.toFile())) {
            Map<String, Set<String>> folders = new LinkedHashMap<>(); // class folder -> its ModLoader entry classes
            List<ZipEntry> inner = new ArrayList<>();
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry e = en.nextElement();
                String n = e.getName();
                if (e.isDirectory() || n.startsWith("__MACOSX/")) continue;
                if (isArchive(n)) inner.add(e);
                if (!n.endsWith(".class")) continue;
                if (n.startsWith("META-INF/")) return List.of();
                String name = className(zip, e);
                if (name == null || !n.endsWith("/" + name + ".class")) return List.of();
                Set<String> mods = folders.computeIfAbsent(n.substring(0, n.length() - name.length() - ".class".length()), k -> new HashSet<>());
                if (isEntryName(name)) mods.add(name);
            }
            List<String> builds = folders.keySet().stream().filter(f -> !folders.get(f).isEmpty()).toList();
            if (builds.isEmpty()) return List.of();
            Set<String> mods = new HashSet<>();
            for (String b : builds) mods.addAll(folders.get(b));
            inner.removeIf(e -> !holdsOneOf(zip, e, mods));
            if (folders.size() + inner.size() < 2) return List.of(); // one folder: LegacyModLocator.unwrapRootFolder

            for (String left : leftOut(folders)) {
                LOG.warn("Legacy Connector: {} also holds classes in \"{}\", without a ModLoader mod class (mod_*) among them; they are not loaded", archive.getFileName(),
                        ArchivePaths.shown(left));
            }
            Files.createDirectories(nestedDir);
            String base = archive.getFileName().toString().replaceAll("(?i)[.](zip|jar)$", "");
            ArchiveBudget budget = new ArchiveBudget();
            List<Path> out = new ArrayList<>();
            for (String b : builds) {
                Path target = target(nestedDir, base, out.size());
                repack(zip, archive, b, folders.keySet(), target, budget);
                out.add(target);
            }
            for (ZipEntry e : inner) {
                Path target = target(nestedDir, base, out.size());
                try (InputStream in = zip.getInputStream(e)) {
                    budget.copyTo(in, target);
                }
                out.add(target);
            }
            LOG.info("Legacy Connector: {} holds {} builds of {}", archive.getFileName(), out.size(), mods);
            return out;
        } catch (ArchiveBudget.LimitException e) {
            LOG.warn("Legacy Connector: {} is not unpacked: {}", archive.getFileName(), e.getMessage());
            return List.of();
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not look for a mod's builds in {}", archive, e);
            return List.of();
        }
    }

    /** The class folders that go into no build. */
    static List<String> leftOut(Map<String, Set<String>> folders) {
        return folders.keySet().stream().filter(f -> folders.get(f).isEmpty()).sorted().toList();
    }

    /** What {@link #split} and {@code LegacyModLocator.unwrapRootFolder} put behind an archive's name; a mod's shown name goes without it. */
    static String withoutSuffix(String stem) {
        return stem.replaceAll("-(build\\d+|unwrapped)$", "");
    }

    private static Path target(Path nestedDir, String base, int n) {
        return nestedDir.resolve(base + "-build" + (n + 1) + ".jar");
    }

    private static boolean isArchive(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".zip") || lower.endsWith(".jar");
    }

    /** ModLoader took {@code mod_*} classes at the root of an archive, or in {@code net/minecraft/src} (a Bukkit port's in {@code net/minecraft/server} is none). */
    private static boolean isEntryName(String name) {
        String simple = name.startsWith("net/minecraft/src/") ? name.substring("net/minecraft/src/".length()) : name;
        return simple.startsWith("mod_") && simple.indexOf('/') < 0 && simple.indexOf('$') < 0;
    }

    private static String className(ZipFile zip, ZipEntry e) throws IOException {
        try (InputStream in = zip.getInputStream(e)) {
            return new ClassReader(in.readAllBytes()).getClassName();
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    /** Whether the archive inside is a build of the same mod; an add-on that lies beside it is not. */
    private static boolean holdsOneOf(ZipFile zip, ZipEntry inner, Set<String> mods) {
        try (var in = new java.util.zip.ZipInputStream(zip.getInputStream(inner))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                String n = e.getName();
                if (n.endsWith(".class") && mods.contains(n.substring(0, n.length() - ".class".length()))) return true;
            }
        } catch (IOException | RuntimeException e) {
            LOG.debug("Legacy Connector: could not read {} in {}", inner.getName(), zip.getName(), e);
        }
        return false;
    }

    /** The build's folder with its name taken off, and what lies in no build's folder (sounds, settings). */
    private static void repack(ZipFile zip, Path archive, String folder, Set<String> folders, Path target, ArchiveBudget budget) throws IOException {
        Path tmp = Files.createTempFile(target.toAbsolutePath().getParent(), "build-", ".tmp");
        try {
            try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tmp))) {
                Set<String> written = new HashSet<>();
                for (boolean own : new boolean[] {true, false}) { // the build's own file wins
                    for (var en = zip.entries(); en.hasMoreElements(); ) {
                        ZipEntry e = en.nextElement();
                        String n = e.getName();
                        if (e.isDirectory() || n.startsWith("__MACOSX/") || n.endsWith(".DS_Store") || n.startsWith(folder) != own) continue;
                        if (!own && (isArchive(n) || folders.stream().anyMatch(n::startsWith))) continue;
                        String rel = own ? n.substring(folder.length()) : n;
                        if (!written.add(rel)) continue;
                        if (!ArchivePaths.staysInside(rel)) {
                            LOG.warn("Legacy Connector: {} holds a file \"{}\", which is not a usable name; it is left out", archive.getFileName(), ArchivePaths.shown(n));
                            continue;
                        }
                        ZipEntry copy = new ZipEntry(rel);
                        if (e.getTimeLocal() != null) copy.setTimeLocal(e.getTimeLocal()); // the same bytes each start: the translation is cached by content
                        out.putNextEntry(copy);
                        try (InputStream in = zip.getInputStream(e)) {
                            budget.copy(in, new OutputStream[] {out});
                        }
                        out.closeEntry();
                    }
                }
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
