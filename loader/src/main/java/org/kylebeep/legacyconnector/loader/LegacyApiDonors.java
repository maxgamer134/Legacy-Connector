package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Classes a provider ({@link LegacyApiProviders}: a native mod that backs a legacy mod's API with another mod) takes from the user's own copy of
 * the legacy mod, so the provider's jar holds only its own code. The provider lists them in {@code META-INF/legacyconnector/legacy-classes.txt},
 * one pattern per line ({@code com/example/api/**}{@code /*.class}, {@code com/example/Name*.class}; {@code *} stays inside one folder, {@code **} spans
 * folders, {@code #} starts a comment). The user puts the legacy mod's jar in {@code mods/<version>/api/}; it is never loaded as a mod. Each
 * launch it is translated like any legacy jar, and the matching classes of the translation are added to a copy of the provider jar in the cache,
 * which loads in place of the provider (the provider's own classes win over a donor class of the same name). Add-ons are linked as before:
 * they never see a native jar's classes.
 *
 * <p>When the pack holds the legacy mod itself (outside {@code api/}), the provider is kept out ({@link LegacyApiProviders#standDown}) and
 * nothing here applies.
 */
public final class LegacyApiDonors {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    static final String LIST = "META-INF/legacyconnector/legacy-classes.txt";
    private static final String[] VERSION_FOLDERS = {"1.12.2", "1.7.10", "1.6.4", "1.5.2", "1.4.7"};

    private LegacyApiDonors() {}

    /** A provider and the legacy jar its classes come from ({@code source} null: the jar is missing). */
    public record Donor(Path provider, String legacyId, List<Pattern> patterns, LegacyJar source, String missing) {}

    /** The providers among {@code nativeArchives} that list legacy classes, each with its source jar from {@code mods/<version>/api/}. */
    public static List<Donor> find(Path modsDir, List<Path> nativeArchives) {
        List<Donor> out = new ArrayList<>();
        for (Path provider : nativeArchives) {
            List<String> lines = readList(provider);
            if (lines == null) continue;
            String id = LegacyApiProviders.providedFor(provider);
            if (id == null) {
                LOG.warn("Legacy Connector: {} lists legacy classes but names no legacy mod ({} = \"<legacy mod id>\" in its neoforge.mods.toml); the list is ignored",
                        provider.getFileName(), LegacyApiProviders.KEY);
                continue;
            }
            List<Pattern> patterns = lines.stream().map(LegacyApiDonors::glob).toList();
            LegacyJar source = sourceJar(modsDir, id);
            String missing = source != null ? null
                    : provider.getFileName() + " takes classes from the legacy mod '" + id + "', but no jar of that mod is in mods/<version>/api/ (mods/1.12.2/api/ for a 1.12.2 mod). "
                    + "Put your own copy of the mod there; it is read for those classes and not loaded as a mod.";
            out.add(new Donor(provider, id, patterns, source, missing));
        }
        return out;
    }

    /** The lines of the provider's class list, or null when it has none. */
    static List<String> readList(Path provider) {
        try (ZipFile zip = new ZipFile(provider.toFile())) {
            ZipEntry e = zip.getEntry(LIST);
            if (e == null) return null;
            try (InputStream in = zip.getInputStream(e)) {
                return parseList(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static List<String> parseList(String text) {
        List<String> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            int hash = line.indexOf('#');
            String t = (hash >= 0 ? line.substring(0, hash) : line).strip();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** A pattern of the list as a regular expression over jar entry names. */
    static Pattern glob(String pattern) {
        StringBuilder re = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++) {
            char c = pattern.charAt(i);
            if (c == '*' && i + 1 < pattern.length() && pattern.charAt(i + 1) == '*') {
                boolean slash = i + 2 < pattern.length() && pattern.charAt(i + 2) == '/';
                re.append(slash ? "(?:.*/)?" : ".*");
                i += slash ? 2 : 1;
            } else if (c == '*') {
                re.append("[^/]*");
            } else if (c == '?') {
                re.append("[^/]");
            } else {
                re.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return Pattern.compile(re.toString());
    }

    static boolean matches(List<Pattern> patterns, String entry) {
        for (Pattern p : patterns) if (p.matcher(entry).matches()) return true;
        return false;
    }

    /** The first jar of {@code mods/<version>/api/} that declares the legacy mod. */
    private static LegacyJar sourceJar(Path modsDir, String legacyId) {
        for (String v : VERSION_FOLDERS) {
            Path dir = modsDir.resolve(v).resolve("api");
            if (!Files.isDirectory(dir)) continue;
            try (Stream<Path> files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.getFileName().toString().toLowerCase().endsWith(".jar")).sorted().toList()) {
                    try {
                        LegacyJar jar = LegacyJarInspector.inspect(p);
                        if (jar == null || jar.version == null) continue;
                        for (LegacyModDecl m : jar.mods) {
                            if (m.legacyId != null && (m.legacyId.equalsIgnoreCase(legacyId) || m.modernId().equalsIgnoreCase(legacyId))) return jar;
                        }
                    } catch (IOException | RuntimeException e) {
                        LOG.debug("Legacy Connector: could not inspect {}", p, e);
                    }
                }
            } catch (IOException e) {
                LOG.debug("Legacy Connector: could not list {}", dir, e);
            }
        }
        return null;
    }

    /** The source jars of the donors: {@code mods/<version>/api/} also serves other API libraries, which must leave these alone. */
    public static Set<Path> sources(List<Donor> donors) {
        Set<Path> out = new HashSet<>();
        for (Donor d : donors) if (d.source() != null) out.add(d.source().path.toAbsolutePath().normalize());
        return out;
    }

    /**
     * A copy of the provider jar with the listed classes of {@code translated} (the source jar's translation) added, in {@code cacheDir}; the
     * provider's own entries win. Reused while the provider and the translation are unchanged.
     */
    public static Path merge(Donor donor, Path translated, Path cacheDir) throws IOException {
        MessageDigest md = SplitPackageResolver.sha256();
        md.update(Files.readAllBytes(donor.provider()));
        md.update(translated.getFileName().toString().getBytes(StandardCharsets.UTF_8));
        md.update(Long.toString(Files.size(translated)).getBytes(StandardCharsets.UTF_8));
        String stem = donor.provider().getFileName().toString().replaceAll("[^A-Za-z0-9._-]", "_").replaceAll("\\.jar$", "");
        Path target = cacheDir.resolve("provider-" + stem + "-" + HexFormat.of().formatHex(md.digest()).substring(0, 16) + ".jar");
        if (Files.exists(target)) return target;
        Path tmp = Files.createTempFile(cacheDir, "provider-", ".tmp");
        int added = 0;
        try {
            try (ZipFile own = new ZipFile(donor.provider().toFile()); ZipFile from = new ZipFile(translated.toFile());
                    ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(tmp))) {
                Set<String> written = new HashSet<>();
                for (ZipEntry e : own.stream().toList()) {
                    if (!written.add(e.getName())) continue;
                    copy(own, e, out);
                }
                for (ZipEntry e : from.stream().toList()) {
                    if (e.isDirectory() || e.getName().startsWith("META-INF/") || !matches(donor.patterns(), e.getName()) || !written.add(e.getName())) continue;
                    copy(from, e, out);
                    added++;
                }
            }
            FileReplace.replace(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
        LOG.info("Legacy Connector: {} gets {} class(es) of your {} ({})", donor.provider().getFileName(), added, donor.source().fileName(), donor.legacyId());
        return target;
    }

    /**
     * Library mode (every version but 1.12.2): the listed classes of {@code translated} as a jar of their own in {@code cacheDir}, a game library
     * (a module the legacy mods and the provider both read), and the provider jar stays as it is. Added to a native provider's module, the
     * classes were invisible to the 1.7.10 add-ons ({@code NoClassDefFoundError: thaumcraft.api.aspects.AspectList}); legacy mods see game
     * libraries, as they see the synthesized API jar.
     */
    public static Path library(Donor donor, Path translated, Path cacheDir) throws IOException {
        MessageDigest md = SplitPackageResolver.sha256();
        md.update(Files.readAllBytes(donor.provider()));
        md.update(translated.getFileName().toString().getBytes(StandardCharsets.UTF_8));
        md.update(Long.toString(Files.size(translated)).getBytes(StandardCharsets.UTF_8));
        String id = donor.legacyId().toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
        Path target = cacheDir.resolve("apilib-" + id + "-" + HexFormat.of().formatHex(md.digest()).substring(0, 16) + ".jar");
        if (Files.exists(target)) return target;
        Path tmp = Files.createTempFile(cacheDir, "apilib-", ".tmp");
        int added = 0;
        try {
            java.util.jar.Manifest m = new java.util.jar.Manifest();
            m.getMainAttributes().put(java.util.jar.Attributes.Name.MANIFEST_VERSION, "1.0");
            m.getMainAttributes().putValue("FMLModType", "GAMELIBRARY");
            m.getMainAttributes().putValue("Automatic-Module-Name", "legacyconnector.api." + id);
            try (ZipFile from = new ZipFile(translated.toFile()); java.util.jar.JarOutputStream out = new java.util.jar.JarOutputStream(Files.newOutputStream(tmp), m)) {
                for (ZipEntry e : from.stream().toList()) {
                    if (e.isDirectory() || e.getName().startsWith("META-INF/") || !matches(donor.patterns(), e.getName())) continue;
                    copy(from, e, out);
                    added++;
                }
            }
            FileReplace.replace(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
        LOG.info("Legacy Connector: {} classes of your {} ({}) are a library for the add-ons of {}", added, donor.source().fileName(), donor.legacyId(), donor.provider().getFileName());
        return target;
    }

    private static void copy(ZipFile zip, ZipEntry e, ZipOutputStream out) throws IOException {
        ZipEntry n = new ZipEntry(e.getName());
        n.setTime(0L);
        out.putNextEntry(n);
        if (!e.isDirectory()) {
            try (InputStream in = zip.getInputStream(e)) {
                in.transferTo(out);
            }
        }
        out.closeEntry();
    }
}
