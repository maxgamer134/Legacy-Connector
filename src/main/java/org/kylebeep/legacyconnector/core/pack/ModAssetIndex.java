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

    /**
     * The mod files in the order an old mod's lookup finds a file two of them have. Up to 1.12.2 every mod was a resource pack over the game's own, a mod
     * loaded later over one loaded before it, so an old mod's file in the game's namespace stood in place of the game's. The mods of today follow in the order
     * of the mod list, as before, and the game comes last. Only what old mods read goes by this: the game's packs keep their own order.
     */
    static <T> java.util.List<T> order(java.util.List<T> files, java.util.function.Predicate<T> old, java.util.function.Predicate<T> game) {
        java.util.List<T> first = new java.util.ArrayList<>(), others = new java.util.ArrayList<>(), last = new java.util.ArrayList<>();
        for (T file : files) (old.test(file) ? first : game.test(file) ? last : others).add(file);
        java.util.Collections.reverse(first);
        first.addAll(others);
        first.addAll(last);
        return java.util.List.copyOf(first);
    }

    /** The order for one mod list, and which of its files are of 1.12.2 or older. */
    private record Ordered(java.util.List<net.neoforged.neoforgespi.language.IModFileInfo> of, java.util.List<net.neoforged.neoforgespi.language.IModFileInfo> files,
            Map<net.neoforged.neoforgespi.language.IModFileInfo, String> old) {}

    private static final Ordered NONE = new Ordered(java.util.List.of(), java.util.List.of(), Map.of());
    private static volatile Ordered ordered;

    private static Ordered ordered() {
        var list = net.neoforged.fml.ModList.get();
        if (list == null) return NONE; // asked before the mods are known: not kept
        var files = list.getModFiles();
        Ordered known = ordered;
        if (known != null && known.of() == files) return known;
        Map<net.neoforged.neoforgespi.language.IModFileInfo, String> old = new java.util.IdentityHashMap<>();
        for (var info : files) {
            String version = hostedAs(info);
            if (version != null) old.put(info, version);
        }
        known = new Ordered(files, order(files, old::containsKey, ModAssetIndex::isGame), old);
        ordered = known;
        return known;
    }

    private static String hostedAs(net.neoforged.neoforgespi.language.IModFileInfo info) {
        try {
            return OldModPacks.hostedAs(info.getFile().getSecureJar().getRootPath());
        } catch (RuntimeException e) {
            return null; // a file without a jar of its own
        }
    }

    /** The loaded mod files as old mods' lookups go through them ({@link #order}). */
    public static java.util.List<net.neoforged.neoforgespi.language.IModFileInfo> inOldOrder() {
        return ordered().files();
    }

    /** Whether this is the game's own file. */
    public static boolean isGame(net.neoforged.neoforgespi.language.IModFileInfo info) {
        return info.getMods().stream().anyMatch(m -> m.getModId().equals("minecraft"));
    }

    /** The files {@code assets/<namespace>/<path>} of the jars hosted as {@code version}, in the order they were loaded: the last one stood in 1.12.2. */
    public static java.util.List<Path> ofOldMods(String version, String namespace, String path) {
        java.util.List<Path> out = new java.util.ArrayList<>();
        Ordered o = ordered();
        for (var info : o.of()) {
            if (!version.equals(o.old().get(info))) continue;
            Path p = info.getFile().findResource("assets", namespace, path);
            if (p != null && Files.isRegularFile(p)) out.add(p);
        }
        return out;
    }

    /** The files mods of 1.12.2 or older have in the game's namespace, by their path below {@code assets/minecraft/}. */
    public static Set<String> ofOldModsInTheGamesNamespace() {
        Index i = index();
        if (i == null || ordered().old().isEmpty()) return Set.of();
        return oldFiles(i, ordered().old().size());
    }

    static Set<String> oldFiles(Index i, int oldMods) {
        Set<String> out = new java.util.HashSet<>();
        String prefix = "assets/minecraft/";
        i.files().forEach((path, entry) -> {
            if (entry.rank() < oldMods && path.startsWith(prefix)) out.add(path.substring(prefix.length()));
        });
        return out;
    }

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
                index = build(inOldOrder().stream().map(info -> new Root(info.getFile().getFileName(), info.getFile().findResource("assets"))).toList());
                return index;
            } catch (RuntimeException | LinkageError e) {
                failed = true;
                return null;
            }
        }
    }

    /** Lists the roots, given in the order they are asked. */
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
     * The asset {@code assets/<namespace>/<path>} of the first mod file, in the order of {@link #inOldOrder}, that has it under {@code path} or, in the same
     * file, under {@code normalized} (old names are case sensitive, translated ones are lower case); null when no mod file has either.
     */
    public static Held first(String namespace, String path, String normalized) {
        Index i = plain(namespace) && plain(path) && plain(normalized) ? index() : null;
        return i == null ? walk(namespace, path, normalized) : first(i, namespace, path, normalized);
    }

    /**
     * The file {@code assets/<namespace>/<path>} as its mod wrote it, when the first mod file that has it kept one: the loader rewrites the models, block
     * states and .mcmeta files of a legacy jar for the game and puts the originals under {@code legacyconnector_raw/} or {@code legacyconnector_written/}. Null for anything else.
     */
    public static Held original(String namespace, String path) {
        boolean model = path.endsWith(".json") && (path.startsWith("models/") || path.startsWith("blockstates/") || path.startsWith("lang/"));
        if (!model && !path.endsWith(".mcmeta") && !org.kylebeep.legacyconnector.compat.jdk.ResourceCompat.otherPicture(path) || !plain(namespace) || !plain(path)) return null;
        for (var info : inOldOrder()) {
            for (String root : KEPT) {
                Path p = info.getFile().findResource(root, "assets", namespace, path);
                if (p != null && Files.isRegularFile(p)) return new Held(p, metaOf(p), info.getFile().getFileName());
            }
            Path unchanged = info.getFile().findResource("assets", namespace, path);
            if (unchanged != null && Files.isRegularFile(unchanged)) return null;
        }
        return null;
    }

    /** The .mcmeta file beside a mod's file, for the mod's own code: see {@link #sections}. */
    public static byte[] sections(Held held, String namespace, String normalized) throws IOException {
        String below = "legacyconnector_written/assets/" + namespace + "/" + normalized + ".mcmeta";
        Path root = held.path();
        for (int up = 2 + normalized.split("/").length; up > 0 && root != null; up--) root = root.getParent();
        return sections(root == null ? held.path().getFileSystem().getPath(below) : root.resolve(below), held.meta());
    }

    /**
     * What a mod's code reads of a file's sections: the file as the mod wrote it (an animation's {@code width}, which the game's copy leaves out), as long
     * as it can be read, else the game's copy. Null without either.
     */
    public static byte[] sections(Path written, Path game) throws IOException {
        if (written != null && Files.isRegularFile(written)) {
            byte[] bytes = Files.readAllBytes(written);
            try {
                if (com.google.gson.JsonParser.parseString(new String(bytes, java.nio.charset.StandardCharsets.UTF_8)).isJsonObject()) return bytes;
            } catch (RuntimeException e) {
                // text after the end, a file cut off: the game's copy was mended
            }
        }
        return game != null && Files.isRegularFile(game) ? Files.readAllBytes(game) : null;
    }

    private static final String[] KEPT = {"legacyconnector_raw", "legacyconnector_written"};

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
        for (var info : inOldOrder()) {
            Path p = info.getFile().findResource("assets", namespace, path);
            if (p == null || !Files.isRegularFile(p)) p = info.getFile().findResource("assets", namespace, normalized);
            if (p != null && Files.isRegularFile(p)) return new Held(p, metaOf(p), info.getFile().getFileName());
        }
        return null;
    }
}
