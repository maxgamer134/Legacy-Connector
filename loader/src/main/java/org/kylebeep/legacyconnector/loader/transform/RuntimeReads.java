package org.kylebeep.legacyconnector.loader.transform;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The runtime's class files a translation looked at. Translation sees the runtime through the shim index (classes, members,
 * hierarchy), which is part of the cache key, and nowhere else, except that legacy coremods run against the runtime's shim classes
 * ({@code LegacyCoreModTransformers.ShimLoader}: FML/Forge classes their plugins extend and call, class files their frame computation
 * reads). Those entries are recorded here; a development run keys its cache on their content instead of on every runtime file, so a
 * rebuilt runtime whose index and coremod-visible classes are unchanged keeps its translations. The old game's world generation classes a mod's generators
 * build on are read as well ({@link GenerationTable}).
 */
public final class RuntimeReads {
    /** Entries relative to the runtime root; existence checks are prefixed with {@code ?}. */
    private static final Set<String> ENTRIES = ConcurrentHashMap.newKeySet();

    private RuntimeReads() {}

    private static volatile java.nio.file.Path source;

    /** @param runtime the runtime jar, or (development) its classes directory; null where there is none (offline tools: the class path) */
    public static void from(java.nio.file.Path runtime) {
        source = runtime;
    }

    /** A file of the runtime, or null. */
    static byte[] bytes(String entry) {
        java.nio.file.Path from = source;
        try {
            if (from == null) {
                try (java.io.InputStream in = RuntimeReads.class.getClassLoader().getResourceAsStream(entry)) {
                    return in == null ? null : in.readAllBytes();
                }
            }
            read(entry);
            if (java.nio.file.Files.isDirectory(from)) {
                java.nio.file.Path file = from.resolve(entry);
                return java.nio.file.Files.isRegularFile(file) ? java.nio.file.Files.readAllBytes(file) : null;
            }
            try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(from.toFile())) {
                var e = zip.getEntry(entry);
                if (e == null) return null;
                try (java.io.InputStream in = zip.getInputStream(e)) {
                    return in.readAllBytes();
                }
            }
        } catch (java.io.IOException e) {
            return null;
        }
    }

    static void read(String entry) {
        ENTRIES.add(entry);
    }

    static void probe(String entry) {
        ENTRIES.add("?" + entry);
    }

    /** What this launch's translations read (empty when no coremod ran). */
    public static Set<String> entries() {
        return Collections.unmodifiableSet(ENTRIES);
    }
}
