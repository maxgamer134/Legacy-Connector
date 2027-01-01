package org.kylebeep.legacyconnector.compat.jdk;

import java.io.File;
import java.io.IOException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real and canonical paths for legacy mods, remembered for a few seconds. On Windows each lookup asks the file system once per folder of the
 * path, and mods resolve the same save folder over and over: ChromatiCraft's dungeon generator resolves its noise map folder for every chunk
 * and every zone around it, and a fresh Alfheim arrival waited 18 s behind those lookups (the generator runs under its mod's lock). A path
 * that does not resolve is not remembered: it throws again, as it did. Calls are redirected here by {@code JavaCompatRedirects}.
 */
public final class FileCompat {
    private FileCompat() {}

    /** {@code new File(...)} of a legacy mod: a settings file the mod refused is its own copy ({@code OwnConfigFiles}). */
    public static File file(String path) {
        File file = new File(path);
        return org.kylebeep.legacyconnector.core.OwnConfigFiles.watching() ? org.kylebeep.legacyconnector.core.OwnConfigFiles.of(file, Reflection.getCallerClass(2)) : file;
    }

    public static File file(String parent, String child) {
        File file = new File(parent, child);
        return org.kylebeep.legacyconnector.core.OwnConfigFiles.watching() ? org.kylebeep.legacyconnector.core.OwnConfigFiles.of(file, Reflection.getCallerClass(2)) : file;
    }

    public static File file(File parent, String child) {
        File file = new File(parent, child);
        return org.kylebeep.legacyconnector.core.OwnConfigFiles.watching() ? org.kylebeep.legacyconnector.core.OwnConfigFiles.of(file, Reflection.getCallerClass(2)) : file;
    }

    private static final long TTL_NANOS = 10_000_000_000L;
    private static final int MAX = 4096;

    private record Entry(long time, Object value) {}

    private static final Map<String, Entry> CACHE = new ConcurrentHashMap<>();

    private static Object fresh(String key) {
        Entry e = CACHE.get(key);
        return e != null && System.nanoTime() - e.time() < TTL_NANOS ? e.value() : null;
    }

    private static void remember(String key, Object value) {
        if (CACHE.size() >= MAX) CACHE.clear();
        CACHE.put(key, new Entry(System.nanoTime(), value));
    }

    public static Path toRealPath(Path path, LinkOption... options) throws IOException {
        if (path == null) throw new NullPointerException();
        boolean follow = options == null || options.length == 0;
        if (!follow || path.getFileSystem() != java.nio.file.FileSystems.getDefault()) return path.toRealPath(options);
        String key = "R" + path.toAbsolutePath();
        Object known = fresh(key);
        if (known instanceof Path p) return p;
        Path real = path.toRealPath();
        remember(key, real);
        return real;
    }

    public static String getCanonicalPath(File file) throws IOException {
        if (file == null) throw new NullPointerException();
        String key = "C" + file.getAbsolutePath();
        Object known = fresh(key);
        if (known instanceof String s) return s;
        String canonical = file.getCanonicalPath();
        remember(key, canonical);
        return canonical;
    }

    public static File getCanonicalFile(File file) throws IOException {
        return new File(getCanonicalPath(file));
    }
}
