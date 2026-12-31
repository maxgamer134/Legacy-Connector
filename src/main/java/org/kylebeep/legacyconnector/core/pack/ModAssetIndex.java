package org.kylebeep.legacyconnector.core.pack;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Every file under {@code assets/} of the loaded mod files, listed once. Asset translation asks the game class loader for tens of
 * thousands of {@code assets/...} paths; such a path lies in no Java package, so each lookup scans every module of the layer through
 * the union file system (the largest cost of the 1.12 asset phase at startup). Mod files do not change while the game runs, so one
 * listing answers those lookups directly.
 *
 * <p>Answers stay those of the class loader: a path held by exactly one mod file is read from it; a path two files hold, and any path
 * of a namespace no listed file has assets for (a library outside the mod list), still goes to the class loader. A namespace some
 * listed file has assets for, but not this path, is absent.
 */
public final class ModAssetIndex {
    private ModAssetIndex() {}

    /**
     * A listed file: its place in the first mod file of the mod list that holds it ({@code rank}, {@code file} its name). {@code shared}: other mod
     * files hold the path too, so for a class loader lookup only the class loader knows which one wins.
     */
    record Entry(Path path, int rank, String file, boolean shared) {
        Entry with(Entry o) {
            if (path.equals(o.path)) return rank <= o.rank ? this : o;
            Entry first = rank <= o.rank ? this : o;
            return first.shared ? first : new Entry(first.path, first.rank, first.file, true);
        }
    }

    record Index(Map<String, Entry> files, Set<String> namespaces) {}

    /** The {@code assets} folder of a mod file (null when it has none). */
    record Root(String file, Path assets) {}

    private static volatile Index index;
    private static volatile boolean failed;

    private static Index index() {
        Index i = index;
        if (i != null || failed) return i;
        synchronized (ModAssetIndex.class) {
            if (index != null || failed) return index;
            try {
                var list = net.neoforged.fml.ModList.get();
                if (list == null) return null;
                index = build(list.getModFiles().stream().map(info -> new Root(info.getFile().getFileName(), info.getFile().findResource("assets"))).toList());
                return index;
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                return null;
            }
        }
    }

    /** Lists the roots, given in the order of the mod list. */
    static Index build(java.util.List<Root> roots) {
        Map<String, Entry> files = new ConcurrentHashMap<>(1 << 17);
        Set<String> namespaces = ConcurrentHashMap.newKeySet();
        java.util.stream.IntStream.range(0, roots.size()).parallel().forEach(rank -> {
            Path root = roots.get(rank).assets();
            if (root == null || !Files.isDirectory(root)) return;
            try (var walk = Files.walk(root)) {
                walk.forEach(f -> {
                    if (f.equals(root)) return;
                    String rel = root.relativize(f).toString().replace('\\', '/');
                    if (rel.indexOf('/') < 0) {
                        namespaces.add(rel);
                        return;
                    }
                    if (!Files.isRegularFile(f)) return;
                    files.merge("assets/" + rel, new Entry(f, rank, roots.get(rank).file(), false), Entry::with);
                });
            } catch (IOException | RuntimeException e) {
                throw new IllegalStateException(e);
            }
        });
        return new Index(files, namespaces);
    }

    private static volatile Map<String, java.util.List<String>> byNamespace;

    /** Every listed path under {@code assets/<namespace>/}, for work that reads a namespace's files up front; empty when unlisted. */
    public static java.util.List<String> paths(String namespace) {
        Map<String, java.util.List<String>> by = byNamespace;
        if (by == null) {
            Index i = index();
            if (i == null) return java.util.List.of();
            synchronized (ModAssetIndex.class) {
                if (byNamespace == null) {
                    Map<String, java.util.List<String>> out = new java.util.HashMap<>();
                    for (String path : i.files().keySet()) {
                        int slash = path.indexOf('/', 7);
                        if (slash > 7) out.computeIfAbsent(path.substring(7, slash), k -> new java.util.ArrayList<>()).add(path);
                    }
                    byNamespace = out;
                }
                by = byNamespace;
            }
        }
        return by.getOrDefault(namespace, java.util.List.of());
    }

    /** True or false when the listing settles it, null when only the class loader can tell. */
    private static Boolean known(String path) {
        if (!path.startsWith("assets/")) return null;
        Index i = index();
        if (i == null) return null;
        Entry hit = i.files().get(path);
        if (hit != null) return hit.shared() ? null : Boolean.TRUE;
        int slash = path.indexOf('/', 7);
        if (slash < 0) return null;
        return i.namespaces().contains(path.substring(7, slash)) ? Boolean.FALSE : null;
    }

    /** Whether the class loader would find {@code path}. */
    public static boolean exists(String path, ClassLoader loader) {
        Boolean k = known(path);
        return k != null ? k : loader.getResource(path) != null;
    }

    /** The class loader's stream for {@code path}, or null when it has none. */
    public static InputStream open(String path, ClassLoader loader) {
        Boolean k = known(path);
        if (k == null) return loader.getResourceAsStream(path);
        if (!k) return null;
        try {
            return Files.newInputStream(index.files().get(path).path());
        } catch (IOException | RuntimeException e) {
            return loader.getResourceAsStream(path);
        }
    }

    /** An asset of a mod file: where it is, its {@code .mcmeta} neighbour (null without one) and the mod file's name. */
    public record Held(Path path, Path meta, String file) {}

    /**
     * The asset {@code assets/<namespace>/<path>} of the first mod file, in the order of the mod list, that has it under {@code path} or, in the same
     * file, under {@code normalized} (old names are case sensitive, translated ones are lower case); null when no mod file has either.
     */
    public static Held first(String namespace, String path, String normalized) {
        Index i = plain(namespace) && plain(path) && plain(normalized) ? index() : null;
        return i == null ? walk(namespace, path, normalized) : first(i, namespace, path, normalized);
    }

    /**
     * The file {@code assets/<namespace>/<path>} as its mod wrote it, of the first mod file that kept one: the loader rewrites the models and block states
     * of a legacy jar for the game and puts the originals under {@code legacyconnector_raw/}. Null for anything else.
     */
    public static Held original(String namespace, String path) {
        if (!path.endsWith(".json") || !path.startsWith("models/") && !path.startsWith("blockstates/") || !plain(namespace) || !plain(path)) return null;
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            Path p = info.getFile().findResource("legacyconnector_raw", "assets", namespace, path);
            if (p != null && Files.isRegularFile(p)) return new Held(p, metaOf(p), info.getFile().getFileName());
        }
        return null;
    }

    static Held first(Index i, String namespace, String path, String normalized) {
        String prefix = "assets/" + namespace + "/";
        Entry hit = i.files().get(prefix + path);
        String name = path;
        if (!normalized.equals(path)) {
            Entry other = i.files().get(prefix + normalized);
            if (other != null && (hit == null || other.rank() < hit.rank())) {
                hit = other;
                name = normalized;
            }
        }
        if (hit == null) return null;
        Entry meta = i.files().get(prefix + name + ".mcmeta");
        if (meta == null) return new Held(hit.path(), null, hit.file());
        // another mod file in front of this one has a file of that name: this one's own neighbour is what counts
        return new Held(hit.path(), meta.rank() == hit.rank() ? meta.path() : metaOf(hit.path()), hit.file());
    }

    /** A name the listing holds as written: no empty, "." or ".." part, no backslash. */
    static boolean plain(String path) {
        if (path.isEmpty() || path.indexOf('\\') >= 0) return false;
        for (int from = 0; ; ) {
            int to = path.indexOf('/', from);
            int end = to < 0 ? path.length() : to;
            if (end == from || path.charAt(from) == '.' && (end == from + 1 || end == from + 2 && path.charAt(from + 1) == '.')) return false;
            if (to < 0) return true;
            from = to + 1;
        }
    }

    private static Path metaOf(Path p) {
        Path meta = p.resolveSibling(p.getFileName() + ".mcmeta");
        return Files.isRegularFile(meta) ? meta : null;
    }

    private static Held walk(String namespace, String path, String normalized) {
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            Path p = info.getFile().findResource("assets", namespace, path);
            if (p == null || !Files.isRegularFile(p)) p = info.getFile().findResource("assets", namespace, normalized);
            if (p != null && Files.isRegularFile(p)) return new Held(p, metaOf(p), info.getFile().getFileName());
        }
        return null;
    }
}
