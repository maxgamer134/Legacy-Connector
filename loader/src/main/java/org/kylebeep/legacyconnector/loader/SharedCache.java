package org.kylebeep.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.FileVisitResult;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Optional read-through translation cache shared by several game directories or worktrees ({@code -Dlegacyconnector.sharedCache=<dir>} or the
 * environment variable {@code LEGACYCONNECTOR_SHARED_CACHE}; off by default). The per-instance cache stays the one the game loads from: on a
 * local miss the entry of the same full key is copied (hard-linked when the volume allows it) into it, and a local translation is published
 * here for the others.
 *
 * <p>An entry is a directory {@code <root>/<key>/} with the files of one translated jar (the translated jar plus its {@code .synth.txt},
 * {@code .links.txt}, {@code .risk.txt} companions) and a manifest {@code entry.txt} listing {@code part, size, sha256} of each. Entries are
 * immutable: a publisher builds the directory under a temporary name next to the others and renames it into place atomically, never replacing
 * an existing entry (the loser of a race discards its copy), and no lock is held while translating. A reader verifies size and hash of every
 * file and ignores (and logs) an entry that does not match.</p>
 *
 * <p>Publishing is off the startup path ({@link #publishLater}): one low-priority daemon thread copies and hashes the entries while the game
 * goes on loading from the local cache. After a loader rebuild every jar of a large pack gets a new key, and publishing 400 jars in line cost
 * about a minute of startup. A launch that exits before the thread is done leaves only {@code .tmp-} directories, which readers ignore; the
 * jar is published by the next launch that translates or restores it.</p>
 *
 * <p>The cache prunes itself ({@link #pruneLater}, at most once a day, on the same thread): an entry's manifest time is when it was last
 * published or read, entries unused for {@code legacyconnector.sharedCacheDays} (14) go, and past {@code legacyconnector.sharedCacheMaxGb}
 * (20) the least recently used go first. Every loader rebuild gives each jar a new key, so without this the folder only grows. An entry is
 * renamed to a {@code .del-} name before it is deleted, so a reader sees it whole or not at all; a game folder that restored it by hard
 * link keeps its own link.</p>
 */
final class SharedCache {
    private static final Logger LOG = LoggerFactory.getLogger("Legacy Connector");
    static final String MANIFEST = "entry.txt";
    /** The parts a usable entry must have; the others are optional. */
    static final List<String> REQUIRED = List.of("jar", "synth");
    /** Restore order: the part whose presence marks a local hit last. */
    private static final List<String> RESTORE_ORDER = List.of("coremod-hooks", "coremod-structure", "coremod-swaps", "coremod-state", "coremods", "links", "risk", "jar", "synth", "deps");

    /** Creates a hard link {@code link} to {@code existing}; replaceable so tests can force the copy fallback. */
    @FunctionalInterface
    interface Linker {
        void link(Path link, Path existing) throws IOException;
    }

    private final Path root;
    private final Linker linker;
    final AtomicInteger hits = new AtomicInteger();
    final AtomicInteger misses = new AtomicInteger();
    final AtomicInteger published = new AtomicInteger();
    final AtomicInteger corrupt = new AtomicInteger();
    final AtomicLong bytesSaved = new AtomicLong();
    final AtomicInteger queued = new AtomicInteger();
    private volatile ExecutorService publisher;

    SharedCache(Path root) {
        this(root, Files::createLink);
    }

    SharedCache(Path root, Linker linker) {
        this.root = root;
        this.linker = linker;
    }

    /** The configured shared cache, or null when the switch and the environment variable are both unset or blank. */
    static SharedCache configured() {
        String dir = LoaderFlags.SHARED_CACHE.get();
        if (dir == null || dir.isBlank()) dir = System.getenv("LEGACYCONNECTOR_SHARED_CACHE");
        if (dir == null || dir.isBlank()) return null;
        try {
            Path root = Path.of(dir.trim());
            Files.createDirectories(root);
            return new SharedCache(root);
        } catch (IOException | RuntimeException e) {
            LOG.warn("Legacy Connector: shared translation cache {} is not usable: {}", ArchivePaths.shown(dir), e.toString());
            return null;
        }
    }

    Path root() {
        return root;
    }

    boolean has(String key) {
        return Files.isRegularFile(root.resolve(key).resolve(MANIFEST));
    }

    /** True when the entry of {@code key} exists and its manifest lists {@code part}. */
    boolean hasPart(String key, String part) {
        Path manifest = root.resolve(key).resolve(MANIFEST);
        if (!Files.isRegularFile(manifest)) return false;
        try {
            for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
                if (line.startsWith(part + "\t")) return true;
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
        return false;
    }

    /**
     * Restores the entry of {@code key} into {@code targets} (part name to local path; parts the entry lacks or the caller does not name are
     * skipped). False on a miss or a corrupt entry; nothing is left half written under a target name.
     */
    boolean fetch(String key, Map<String, Path> targets) {
        Path dir = root.resolve(key);
        Path manifest = dir.resolve(MANIFEST);
        if (!Files.isRegularFile(manifest)) {
            misses.incrementAndGet();
            return false;
        }
        try {
            Map<String, String[]> parts = new LinkedHashMap<>();
            for (String line : Files.readAllLines(manifest, StandardCharsets.UTF_8)) {
                String[] f = line.split("\t");
                if (f.length == 3) parts.put(f[0], f);
            }
            for (String r : REQUIRED) if (!parts.containsKey(r)) throw new IOException("manifest lacks " + r);
            long total = 0;
            for (var e : parts.entrySet()) {
                Path file = dir.resolve(e.getKey());
                long size = Long.parseLong(e.getValue()[1]);
                if (!Files.isRegularFile(file) || Files.size(file) != size) throw new IOException(e.getKey() + ": size differs from the manifest");
                if (!hash(file).equals(e.getValue()[2])) throw new IOException(e.getKey() + ": content hash differs from the manifest");
                total += size;
            }
            // what says the old files belong together goes first and comes back last: a start broken off in between must not find it beside the new jar
            for (String name : List.of("deps", "synth")) if (targets.get(name) != null) Files.deleteIfExists(targets.get(name));
            for (String name : RESTORE_ORDER) {
                Path target = targets.get(name);
                if (target == null) continue;
                // a part the entry lacks must not stay behind from another translation (a stale dependency file would vouch for this one)
                if (!parts.containsKey(name)) Files.deleteIfExists(target);
                else restore(dir.resolve(name), target);
            }
            try {
                Files.setLastModifiedTime(manifest, FileTime.fromMillis(System.currentTimeMillis())); // last use, for pruning
            } catch (IOException | RuntimeException ignored) {
                // a read-only cache is still usable; it is only pruned by age of publishing
            }
            hits.incrementAndGet();
            bytesSaved.addAndGet(total);
            return true;
        } catch (IOException | RuntimeException e) {
            corrupt.incrementAndGet();
            LOG.warn("Legacy Connector: ignoring corrupt shared cache entry {} ({})", key, e.getMessage());
            return false;
        }
    }

    private void restore(Path source, Path target) throws IOException {
        Path tmp = target.resolveSibling(target.getFileName() + ".shared-" + UUID.randomUUID().toString().substring(0, 8) + ".tmp");
        try {
            try {
                linker.link(tmp, source);
            } catch (IOException | UnsupportedOperationException | SecurityException e) {
                Files.copy(source, tmp, StandardCopyOption.REPLACE_EXISTING);
            }
            move(tmp, target);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Publishes the files of one translation (part name to existing local file) as the entry of {@code key}. Does nothing when the entry exists
     * already; when another process wins the rename its entry stays and this copy is discarded. Never throws: a shared cache that cannot be
     * written must not fail a translation.
     */
    boolean publish(String key, Map<String, Path> sources) {
        Path finalDir = root.resolve(key);
        if (has(key)) return false;
        for (String r : REQUIRED) if (sources.get(r) == null || !Files.isRegularFile(sources.get(r))) return false;
        Path tmp = root.resolve(".tmp-" + UUID.randomUUID());
        try {
            Files.createDirectories(tmp);
            StringBuilder manifest = new StringBuilder();
            for (var e : sources.entrySet()) {
                if (e.getValue() == null || !Files.isRegularFile(e.getValue())) continue;
                Path copy = tmp.resolve(e.getKey());
                Files.copy(e.getValue(), copy);
                manifest.append(e.getKey()).append('\t').append(Files.size(copy)).append('\t').append(hash(copy)).append('\n');
            }
            Files.writeString(tmp.resolve(MANIFEST), manifest, StandardCharsets.UTF_8);
            try {
                try {
                    Files.move(tmp, finalDir, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, finalDir);
                }
            } catch (IOException e) {
                if (has(key)) return false; // another process published the same key first
                throw e;
            }
            published.incrementAndGet();
            return true;
        } catch (IOException | RuntimeException e) {
            LOG.warn("Legacy Connector: could not publish {} to the shared cache: {}", key, e.toString());
            return false;
        } finally {
            deleteTree(tmp);
        }
    }

    /**
     * Queues {@link #publish} on the background publisher and returns at once. The sources must stay unchanged for the rest of the launch (the
     * local cache files are: they are what the game loads). {@code onPublished} runs on the publisher thread when the entry was written.
     */
    void publishLater(String key, Map<String, Path> sources, Runnable onPublished) {
        if (has(key)) return;
        Map<String, Path> copy = new LinkedHashMap<>(sources);
        queued.incrementAndGet();
        publisher().execute(() -> {
            try {
                if (publish(key, copy) && onPublished != null) onPublished.run();
            } finally {
                queued.decrementAndGet();
            }
        });
    }

    private ExecutorService publisher() {
        ExecutorService p = publisher;
        if (p != null) return p;
        synchronized (this) {
            if (publisher == null) {
                publisher = Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "legacyconnector-shared-cache-publish");
                    t.setDaemon(true);
                    t.setPriority(Thread.MIN_PRIORITY);
                    return t;
                });
            }
            return publisher;
        }
    }

    static final String PRUNE_MARK = ".last-prune";

    /** Queues {@link #prune} behind the queued publishes when the last prune is more than a day old. */
    void pruneLater() {
        long days = LoaderFlags.SHARED_CACHE_DAYS.getLong(14), gb = LoaderFlags.SHARED_CACHE_MAX_GB.getLong(20);
        if (days <= 0 && gb <= 0) return;
        Path mark = root.resolve(PRUNE_MARK);
        try {
            if (Files.exists(mark) && System.currentTimeMillis() - Files.getLastModifiedTime(mark).toMillis() < 86_400_000L) return;
        } catch (IOException | RuntimeException e) {
            return;
        }
        publisher().execute(() -> {
            try {
                Files.writeString(mark, String.valueOf(System.currentTimeMillis()), StandardCharsets.UTF_8);
                long[] r = prune(days * 86_400_000L, gb << 30, System.currentTimeMillis());
                if (r[0] > 0) LOG.info("Legacy Connector: shared cache {}: pruned {} entr{} ({} MiB); {} left ({} MiB)", ArchivePaths.shown(root), r[0], r[0] == 1 ? "y" : "ies", r[1] >> 20, r[2], r[3] >> 20);
            } catch (IOException | RuntimeException e) {
                LOG.warn("Legacy Connector: could not prune the shared cache {}: {}", ArchivePaths.shown(root), e.toString());
            }
        });
    }

    /**
     * Removes entries last used more than {@code maxAgeMillis} before {@code now} (0 = no age limit), then the least recently used until the
     * rest fits in 90% of {@code maxBytes} (0 = no cap), and leftover {@code .tmp-}/{@code .del-} folders older than a day. Entries used in the
     * last hour are never removed (this launch, or another process, may be restoring them). Returns removed count and bytes, kept count and bytes.
     */
    long[] prune(long maxAgeMillis, long maxBytes, long now) throws IOException {
        record Entry(Path dir, long used, long bytes) {}
        List<Entry> entries = new ArrayList<>();
        List<Path> leftovers = new ArrayList<>();
        Files.walkFileTree(root, java.util.EnumSet.noneOf(java.nio.file.FileVisitOption.class), 2, new SimpleFileVisitor<>() {
            Path dir;
            long bytes, used;
            @Override
            public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) {
                if (d.equals(root)) return FileVisitResult.CONTINUE;
                String n = d.getFileName().toString();
                if (n.startsWith(".")) {
                    if ((n.startsWith(".tmp-") || n.startsWith(".del-")) && now - a.lastModifiedTime().toMillis() > 86_400_000L) leftovers.add(d);
                    return FileVisitResult.SKIP_SUBTREE;
                }
                dir = d;
                bytes = 0;
                used = -1;
                return FileVisitResult.CONTINUE;
            }
            @Override
            public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                if (dir == null || !f.getParent().equals(dir)) return FileVisitResult.CONTINUE;
                bytes += a.size();
                if (f.getFileName().toString().equals(MANIFEST)) used = a.lastModifiedTime().toMillis();
                return FileVisitResult.CONTINUE;
            }
            @Override
            public FileVisitResult visitFileFailed(Path f, IOException e) {
                return FileVisitResult.CONTINUE;
            }
            @Override
            public FileVisitResult postVisitDirectory(Path d, IOException e) {
                if (d.equals(dir)) {
                    // no manifest: an entry another process is still renaming into place, or a broken one; a day-old one is dropped
                    entries.add(new Entry(d, used >= 0 ? used : (now - 86_400_000L * 365), bytes));
                    dir = null;
                }
                return FileVisitResult.CONTINUE;
            }
        });
        entries.sort(java.util.Comparator.comparingLong(Entry::used));
        long total = 0;
        for (Entry e : entries) total += e.bytes();
        long removed = 0, removedBytes = 0, kept = entries.size();
        long target = maxBytes > 0 ? maxBytes / 10 * 9 : Long.MAX_VALUE;
        for (Entry e : entries) {
            if (now - e.used() < 3_600_000L) break; // sorted: every later entry is newer still
            boolean old = maxAgeMillis > 0 && now - e.used() > maxAgeMillis;
            boolean over = maxBytes > 0 && total > target;
            if (!old && !over) break;
            if (!remove(e.dir())) continue;
            removed++;
            removedBytes += e.bytes();
            total -= e.bytes();
            kept--;
        }
        for (Path p : leftovers) deleteTree(p);
        return new long[] {removed, removedBytes, kept, total};
    }

    /** Renames the entry out of the key namespace first, so a reader sees it whole or not at all, then deletes it. */
    private boolean remove(Path dir) {
        Path gone = root.resolve(".del-" + UUID.randomUUID());
        try {
            Files.move(dir, gone, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException | RuntimeException e) {
            return false; // in use (Windows) or already gone
        }
        deleteTree(gone);
        return true;
    }

    /** Waits for the queued publishes (tests and tools; the game never waits). */
    boolean awaitPublished(long millis) throws InterruptedException {
        ExecutorService p = publisher;
        if (p == null) return true;
        p.shutdown();
        boolean done = p.awaitTermination(millis, TimeUnit.MILLISECONDS);
        synchronized (this) {
            if (publisher == p) publisher = null;
        }
        return done;
    }

    String summary() {
        return "shared cache " + root + ": " + hits + " hit(s), " + misses + " miss(es), " + published + " published" + (queued.get() > 0 ? " (" + queued + " more publishing in the background)" : "")
                + (corrupt.get() > 0 ? ", " + corrupt + " corrupt entr" + (corrupt.get() == 1 ? "y" : "ies") + " ignored" : "")
                + ", " + (bytesSaved.get() / 1024) + " KiB of translated output reused";
    }

    static String hash(Path file) throws IOException {
        MessageDigest md = SplitPackageResolver.sha256();
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buf = new byte[1 << 16];
            for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
        }
        return HexFormat.of().formatHex(md.digest());
    }

    private static void deleteTree(Path dir) {
        if (!Files.exists(dir)) return;
        try (Stream<Path> s = Files.walk(dir)) {
            List<Path> all = new ArrayList<>(s.toList());
            for (int i = all.size() - 1; i >= 0; i--) Files.deleteIfExists(all.get(i));
        } catch (IOException | RuntimeException ignored) {
            // a leftover .tmp- directory is harmless: readers only look at <key>/entry.txt
        }
    }
}
