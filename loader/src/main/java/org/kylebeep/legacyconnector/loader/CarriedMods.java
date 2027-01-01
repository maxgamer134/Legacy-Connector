package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The mod inside a native jar that is only its wrapping: such a jar brings a mod locator of its own, declares the mod's id, and carries the jar with the
 * mod's classes in a folder only that locator knows ({@code META-INF/<name>/mod/<jar>}, not {@code jarjar}). The game gets the inner jar's classes, so
 * a translated mod that builds on that mod must be linked against them: read from the outer jar, every one of them was "not in 1.21.1" and the translated mod
 * got stand-ins that throw, for classes that are there.
 *
 * <p>Only where both jars declare the same mod id in {@code neoforge.mods.toml}. A wrapping without a file of its own is left alone: it may carry several
 * mods, or builds for several versions of the game, and its locator alone decides which of them loads.
 */
public final class CarriedMods {
    private CarriedMods() {}

    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    private static final String TOML = "META-INF/neoforge.mods.toml";
    private static final List<String> LOCATORS = List.of("META-INF/services/net.neoforged.neoforgespi.locating.IModFileCandidateLocator",
            "META-INF/services/net.neoforged.neoforgespi.locating.IDependencyLocator");
    /** What {@link #real} found, by outer jar with its size and time ({@code outer -> outer}: a jar that holds its own classes). */
    private static final ConcurrentHashMap<String, Path> KNOWN = new ConcurrentHashMap<>();
    /** The jars whose inner jar cannot be read, by path, with the line for the report. */
    private static final Map<Path, String> DAMAGED = new ConcurrentHashMap<>();

    /** One line for each jar whose inner jar cannot be read (the report lists them). */
    static List<String> damaged() {
        return DAMAGED.values().stream().sorted().toList();
    }

    /** The folder the inner jars are unpacked to, for the mods folder of a game. */
    public static Path store(Path modsDir) {
        return modsDir.toAbsolutePath().resolveSibling(".legacyconnector").resolve("carried-mods");
    }

    /** Each jar, or the jar with its mod's classes where it is only the wrapping. */
    public static List<Path> real(List<Path> jars, Path store) {
        List<Path> out = new ArrayList<>(jars.size());
        for (Path jar : jars) out.add(real(jar, store));
        return out;
    }

    /** {@code jar}, or the jar with its mod's classes (unpacked to {@code store}) where it is only the wrapping. */
    public static Path real(Path jar, Path store) {
        String key;
        try {
            key = jar.toAbsolutePath() + "|" + Files.size(jar) + "|" + Files.getLastModifiedTime(jar).toMillis() + "|" + store.toAbsolutePath();
        } catch (IOException e) {
            return jar; // not there or not readable: FML reports it
        }
        Path known = KNOWN.get(key);
        if (known != null && Files.exists(known)) return known;
        Path found = jar;
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            ZipEntry inner = entry(zip);
            if (inner != null) found = unpack(zip, inner, store);
        } catch (InnerJarException e) {
            noteDamaged(jar, e);
            return jar; // the jar around it still declares the mod; nothing remembered, so the next question tries again
        } catch (IOException | RuntimeException e) {
            return jar; // read as it is, as before; nothing remembered, so the next question tries again
        }
        DAMAGED.remove(jar.toAbsolutePath());
        KNOWN.put(key, found);
        return found;
    }

    /** The jar inside another one that cannot be read: its name and why. */
    private static final class InnerJarException extends ZipException {
        private final String entry;

        InnerJarException(ZipEntry entry, Exception cause) {
            super(cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage());
            this.entry = entry.getName();
            initCause(cause);
        }
    }

    private static void noteDamaged(Path jar, InnerJarException e) {
        String line = jar.getFileName() + ": the jar inside it, " + e.entry + ", cannot be read (" + e.getMessage() + "). The classes of that jar are unknown to the translated "
                + "mods that use them. Download " + jar.getFileName() + " again.";
        // asked several times in one start, said once
        if (!line.equals(DAMAGED.put(jar.toAbsolutePath(), line))) LOG.warn("Legacy Connector: {}", line);
    }

    /** The entry of {@code zip} that is the mod the jar declares, or null when the jar is no wrapping. */
    static ZipEntry entry(ZipFile zip) throws IOException {
        ZipEntry toml = zip.getEntry(TOML);
        if (toml == null || LOCATORS.stream().allMatch(l -> zip.getEntry(l) == null)) return null;
        List<? extends ZipEntry> jars = zip.stream().filter(e -> e.getName().startsWith("META-INF/") && e.getName().endsWith(".jar")
                && !e.getName().startsWith("META-INF/jarjar/") && !e.getName().startsWith("META-INF/jars/")).sorted(Comparator.comparing(ZipEntry::getName)).toList();
        if (jars.isEmpty()) return null;
        Set<String> outer;
        try (InputStream in = zip.getInputStream(toml)) {
            outer = new HashSet<>(ModsToml.modIds(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        }
        ZipEntry found = null;
        for (ZipEntry jar : jars) {
            Set<String> ids = ids(zip, jar);
            ids.retainAll(outer);
            if (ids.isEmpty()) continue;
            if (found != null) return null; // two builds of it: which one loads is the locator's choice
            found = jar;
        }
        return found;
    }

    private static Set<String> ids(ZipFile zip, ZipEntry jar) throws IOException {
        try (var in = new java.util.zip.ZipInputStream(zip.getInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                if (e.getName().equals(TOML)) return new HashSet<>(ModsToml.modIds(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            }
        } catch (IOException | RuntimeException e) {
            throw new InnerJarException(jar, e);
        }
        return new HashSet<>();
    }

    private static Path unpack(ZipFile zip, ZipEntry inner, Path store) throws IOException {
        String name = inner.getName().substring(inner.getName().lastIndexOf('/') + 1);
        // the content's checksum and size are in the name: the name is part of the key of every translation made against the jar
        Path target = store.resolve(name.substring(0, name.length() - 4) + "-" + Long.toHexString(inner.getCrc()) + "-" + Long.toHexString(inner.getSize()) + ".jar");
        if (Files.isRegularFile(target) && Files.size(target) == inner.getSize() && unreadable(target) == null) return target;
        Files.createDirectories(store);
        Path tmp = Files.createTempFile(store, "carried", ".tmp");
        try {
            try (InputStream in = zip.getInputStream(inner); OutputStream out = Files.newOutputStream(tmp)) {
                new ArchiveBudget().copy(in, out);
            }
            // the metadata was read from the front of the jar; its table of contents is at the end, and a jar cut off in between has none
            IOException damage = unreadable(tmp);
            if (damage != null) throw new InnerJarException(inner, damage);
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(tmp);
        }
        return target;
    }

    /** Why {@code jar} cannot be opened as an archive, or null when it can. */
    private static IOException unreadable(Path jar) {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            return null;
        } catch (IOException e) {
            return e;
        }
    }

    /** Deletes what {@code store} holds of jars that are no longer installed. */
    static void prune(Path store, Set<Path> used) {
        if (!Files.isDirectory(store)) return;
        try (Stream<Path> files = Files.list(store)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".jar") && !used.contains(p)).toList()) Files.deleteIfExists(f);
        } catch (IOException e) {
            // in use by another program: the next start tries again
        }
    }
}
