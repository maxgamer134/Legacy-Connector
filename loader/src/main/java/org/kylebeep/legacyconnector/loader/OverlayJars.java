package org.kylebeep.legacyconnector.loader;

import cpw.mods.jarhandling.JarContents;
import cpw.mods.jarhandling.JarContentsBuilder;
import cpw.mods.niofs.union.UnionFileSystemProvider;
import cpw.mods.niofs.union.UnionPathFilter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * Class-only translation cache (docs/wiki/Development.md, "Class-only cache"). A translated legacy jar keeps what the layer wrote: every
 * class, every file it generated or changed, and all of {@code META-INF}. The files it took over byte for byte from the user's jar are left
 * out and listed in {@link #INDEX}; the game reads the mod from both files, the translated one first, and of the user's jar only the listed
 * files ({@link #contents}). The user's jar is only read: never modified, moved or copied.
 *
 * <p>A listed file stays in the translated jar when the original cannot be relied on to serve it the same way: a file in a folder that holds
 * classes (data files a package reads next to its classes; {@code SplitPackageResolver} moves them with the package), a name the zip
 * filesystem would spell differently, a name the original holds twice. A jar whose code asks for its own file
 * ({@link #findsOwnJar}) is kept whole, because it may open that file as a zip and expect every entry in it.
 *
 * <p>A file the translation only renamed (1.7.10's asset folders, written in lower case) is matched by content: the index names the
 * original's file, and {@link RenamedFiles} shows it under the new name.
 *
 * <p>Validity: the cache key already holds the original's content digest; {@link #matches} also checks each listed file's size and CRC in
 * the original's central directory, so an original that changed without the digest store noticing makes the entry stale, as before.
 */
public final class OverlayJars {
    /**
     * The list of files the original serves, inside the translated jar: a header line, then {@code crc32-hex TAB size TAB name} per file,
     * followed by {@code TAB original-name} when the original holds it under another name.
     */
    public static final String INDEX = "META-INF/legacyconnector/original-files.tsv";
    private static final String HEADER = "legacyconnector-original-files\t2";
    private static final String HEADER_V1 = "legacyconnector-original-files\t1";
    /** Below this many bytes taken from the original the jar is written whole (a second archive per mod is not worth it). */
    static final long MIN_SAVING = 64 * 1024;

    private OverlayJars() {}

    /** The switch: {@code perf.classOnlyCache} in the config file (default on); {@code -Dlegacyconnector.classOnlyCache} overrides it. */
    public static boolean enabled(Path modsDir) {
        String property = LoaderFlags.CLASS_ONLY_CACHE.get();
        if (property != null && !property.isBlank()) return !"false".equalsIgnoreCase(property.trim());
        try {
            return !"false".equalsIgnoreCase(LibraryBridges.readConfig(modsDir).getProperty("perf.classOnlyCache", "true").trim());
        } catch (RuntimeException e) {
            return true;
        }
    }

    /** A file of the translated jar that the original serves: its CRC and the original's name for it (the same name unless renamed). */
    public record Served(long crc, String source) {}

    /**
     * Which of the translated jar's {@code resources} the original serves unchanged, in the order written; empty when the jar must be
     * written whole. {@code classes} are the translated classes (they always stay in the translated jar). A file the original holds under
     * the same name is served from there; otherwise a file of the original with the same bytes (one whose name differs only in case first).
     */
    public static Map<String, Served> servedByOriginal(Path original, Map<String, byte[]> classes, Map<String, byte[]> resources) throws IOException {
        if (original == null || !Files.isRegularFile(original) || findsOwnJar(classes)) return Map.of();
        Set<String> classDirs = new HashSet<>();
        for (String n : classes.keySet()) classDirs.add(dirOf(n));
        for (String n : resources.keySet()) if (n.endsWith(".class")) classDirs.add(dirOf(n));
        Map<String, Served> served = new LinkedHashMap<>();
        long bytes = 0;
        try (ZipFile zip = new ZipFile(original.toFile())) {
            Set<String> seen = new HashSet<>(), twice = new HashSet<>();
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                String n = en.nextElement().getName();
                if (!seen.add(n)) twice.add(n);
            }
            // the original's servable files by CRC and size, for files the translation renamed
            Map<String, List<ZipEntry>> byContent = new HashMap<>();
            for (var en = zip.entries(); en.hasMoreElements(); ) {
                ZipEntry entry = en.nextElement();
                if (entry.isDirectory() || entry.getSize() < 0 || !servable(entry.getName()) || twice.contains(entry.getName())) continue;
                byContent.computeIfAbsent(contentKey(entry.getCrc(), entry.getSize()), k -> new ArrayList<>()).add(entry);
            }
            for (var e : resources.entrySet()) {
                String name = e.getKey();
                if (!servable(name) || classDirs.contains(dirOf(name))) continue;
                byte[] data = DeferredAssets.bytes(e.getValue());
                CRC32 crc = new CRC32();
                crc.update(data);
                String source = null;
                ZipEntry entry = twice.contains(name) ? null : zip.getEntry(name);
                if (entry != null && !entry.isDirectory() && entry.getName().equals(name) && entry.getSize() == data.length
                        && entry.getCrc() == crc.getValue() && sameBytes(zip, entry, data)) {
                    source = name;
                } else {
                    List<ZipEntry> candidates = byContent.get(contentKey(crc.getValue(), data.length));
                    if (candidates != null) {
                        List<ZipEntry> ordered = new ArrayList<>(candidates);
                        ordered.sort(java.util.Comparator.comparing(c -> !c.getName().equalsIgnoreCase(name)));
                        for (ZipEntry c : ordered) {
                            if (sameBytes(zip, c, data)) {
                                source = c.getName();
                                break;
                            }
                        }
                    }
                }
                if (source == null) continue;
                served.put(name, new Served(crc.getValue(), source));
                bytes += data.length;
            }
        }
        return bytes < MIN_SAVING ? Map.of() : served;
    }

    private static String contentKey(long crc, long size) {
        return Long.toHexString(crc) + ":" + size;
    }

    private static boolean sameBytes(ZipFile zip, ZipEntry entry, byte[] data) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            return Arrays.equals(in.readAllBytes(), data);
        }
    }

    /** The {@link #INDEX} entry for {@code served} ({@code resources} gives the sizes). */
    public static byte[] index(Map<String, Served> served, Map<String, byte[]> resources) {
        StringBuilder sb = new StringBuilder(HEADER).append('\n');
        for (var e : served.entrySet()) {
            sb.append(Long.toHexString(e.getValue().crc())).append('\t').append(DeferredAssets.length(resources.get(e.getKey()))).append('\t').append(e.getKey());
            if (!e.getValue().source().equals(e.getKey())) sb.append('\t').append(e.getValue().source());
            sb.append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** A name the zip filesystem of the union reads back exactly as {@link ZipFile} does, outside META-INF, not a class or folder. */
    public static boolean servable(String name) {
        if (name.isEmpty() || name.endsWith("/") || name.endsWith(".class") || name.startsWith("META-INF/") || name.startsWith("/")
                || name.indexOf('\\') >= 0 || name.indexOf('\0') >= 0 || name.indexOf('\t') >= 0 || name.indexOf('\n') >= 0 || name.indexOf('\r') >= 0) {
            return false;
        }
        for (String part : name.split("/", -1)) if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        return true;
    }

    private static String dirOf(String name) {
        int slash = name.lastIndexOf('/');
        return slash < 0 ? "" : name.substring(0, slash);
    }

    /**
     * Whether the jar's code asks for its own file (it may open it as a zip and list or read entries the translated file no longer holds):
     * the legacy {@code ModContainer.getSource()}, {@code FMLPreInitializationEvent.getSourceFile()}, {@code ModCandidate.getModContainer()},
     * {@code ProtectionDomain.getCodeSource()}, the modern {@code IModFile}/{@code ModFile.getFilePath()} and {@code SecureJar.getPrimaryPath()},
     * and Guava's {@code ClassPath.from} (a scan of the jars' entries). Matched by method name and the owner's simple name, any package.
     */
    public static boolean findsOwnJar(Map<String, byte[]> classes) {
        for (byte[] bytes : classes.values()) {
            if (!mentionsAny(bytes)) continue;
            boolean[] found = {false};
            try {
                new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                        return new MethodVisitor(Opcodes.ASM9) {
                            @Override
                            public void visitMethodInsn(int opcode, String owner, String method, String descriptor, boolean itf) {
                                if (ownJarCall(owner, method) || listsByUrl(owner, method, descriptor)) found[0] = true;
                            }
                        };
                    }
                }, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            } catch (RuntimeException e) {
                return true; // unreadable: keep the jar whole
            }
            if (found[0]) return true;
        }
        return false;
    }

    static boolean ownJarCall(String owner, String method) {
        String simple = owner.substring(owner.lastIndexOf('/') + 1);
        return switch (method) {
            case "getSource" -> simple.endsWith("ModContainer");
            case "getSourceFile" -> simple.equals("FMLPreInitializationEvent");
            case "getModContainer" -> simple.equals("ModCandidate");
            case "getCodeSource" -> owner.equals("java/security/ProtectionDomain");
            case "getFilePath" -> simple.equals("IModFile") || simple.equals("ModFile");
            case "getPrimaryPath" -> simple.equals("SecureJar") || simple.equals("JarContents");
            case "from", "classPathFrom" -> owner.equals("com/google/common/reflect/ClassPath") || simple.equals("GuavaCompat");
            default -> false;
        };
    }

    /**
     * Code that opens a resource's URL with {@code FileSystems} by URI (also as the redirect to {@code ModJarFiles}). It may go on with
     * {@code Paths.get(uri)}, which the JDK answers from the one file the URL names, so that file must hold everything.
     * {@code JarURLConnection.getJarFile()} needs no whole jar: {@code ModJarFiles} answers the joined one.
     */
    static boolean listsByUrl(String owner, String method, String descriptor) {
        return (owner.equals("java/nio/file/FileSystems") || owner.endsWith("/ModJarFiles"))
                && (method.equals("newFileSystem") || method.equals("getFileSystem")) && descriptor.startsWith("(Ljava/net/URI;");
    }

    private static final byte[][] MARKERS = {
        "newFileSystem".getBytes(StandardCharsets.UTF_8),
        "getFileSystem".getBytes(StandardCharsets.UTF_8),
        "getSource".getBytes(StandardCharsets.UTF_8), "getModContainer".getBytes(StandardCharsets.UTF_8),
        "getCodeSource".getBytes(StandardCharsets.UTF_8), "getFilePath".getBytes(StandardCharsets.UTF_8),
        "getPrimaryPath".getBytes(StandardCharsets.UTF_8), "ClassPath".getBytes(StandardCharsets.UTF_8),
    };

    /** A cheap pre-check on the constant pool bytes before the class is parsed. */
    private static boolean mentionsAny(byte[] bytes) {
        for (byte[] marker : MARKERS) if (indexOf(bytes, marker) >= 0) return true;
        return false;
    }

    private static int indexOf(byte[] data, byte[] marker) {
        outer:
        for (int i = 0, last = data.length - marker.length; i <= last; i++) {
            if (data[i] != marker[0]) continue;
            for (int j = 1; j < marker.length; j++) if (data[i + j] != marker[j]) continue outer;
            return i;
        }
        return -1;
    }

    // ---- reading -------------------------------------------------------------------------------------------------------------

    /** One line of the index: CRC and size of the file, and the original's name for it. */
    public record Listed(long crc, long size, String source) {}

    /** The files the original serves, by their name in the translated jar; null when {@code translated} is a whole jar (no index). */
    public static Map<String, Listed> served(Path translated) {
        try (ZipFile zip = new ZipFile(translated.toFile())) {
            return served(zip);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static Map<String, Listed> served(ZipFile translated) throws IOException {
        ZipEntry entry = translated.getEntry(INDEX);
        if (entry == null) return null;
        String text;
        try (InputStream in = translated.getInputStream(entry)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String[] lines = text.split("\n");
        if (lines.length == 0 || !lines[0].equals(HEADER) && !lines[0].equals(HEADER_V1)) throw new IOException("unknown original-files list in " + translated.getName());
        Map<String, Listed> out = new HashMap<>(lines.length * 2);
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isEmpty()) continue;
            String[] f = lines[i].split("\t", -1);
            if (f.length < 3 || f.length > 4) throw new IOException("bad original-files line in " + translated.getName());
            out.put(f[2], new Listed(Long.parseLong(f[0], 16), Long.parseLong(f[1]), f.length == 4 ? f[3] : f[2]));
        }
        return out;
    }

    /** Whether {@code translated} was written without the original's unchanged files. */
    public static boolean isOverlay(Path translated) {
        try (ZipFile zip = new ZipFile(translated.toFile())) {
            return zip.getEntry(INDEX) != null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Whether the cached {@code translated} jar can be used with {@code original}: true for a whole jar; for an overlay, the original exists
     * and holds every listed file with the listed size and CRC (central directory only, nothing is inflated).
     */
    public static boolean matches(Path translated, Path original) {
        Map<String, Listed> served = served(translated);
        if (served == null) return true;
        if (original == null || !Files.isRegularFile(original)) return false;
        try (ZipFile zip = new ZipFile(original.toFile())) {
            for (Listed l : served.values()) {
                ZipEntry entry = zip.getEntry(l.source());
                if (entry == null || entry.isDirectory() || entry.getCrc() != l.crc() || entry.getSize() != l.size()) return false;
            }
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * One mod read from both files: {@code translated} first, then the files of {@code original} its index lists (and their folders), nothing
     * else of the original (its classes, manifest and signature files stay hidden), then the files it lists under another name
     * ({@link RenamedFiles}). Lookups are hash-set and hash-map checks.
     */
    public static JarContents contents(Path translated, Path original) throws IOException {
        Map<String, Listed> served = served(translated);
        if (served == null) throw new IOException(translated + " is not a class-only translation");
        Set<String> inPlace = new HashSet<>();
        Map<String, String> renamed = new HashMap<>();
        served.forEach((name, l) -> {
            if (l.source().equals(name)) inPlace.add(name);
            else renamed.put(name, l.source());
        });
        JarContentsBuilder builder = new JarContentsBuilder().pathFilter(new Filter(original, inPlace));
        // always last: the view also serves the translation's manifest, which securejarhandler reads from the last base path (RenamedFiles.root)
        builder.paths(translated, original, RenamedFiles.root(original, renamed, translated));
        return builder.build();
    }

    /**
     * The files of {@link #contents} as a new filesystem of their own, for legacy code that opens a hosted mod's file by path
     * ({@code FileSystems.newFileSystem(modFile.getFilePath())}: Patchouli 1.16 reading every mod's books; runtime {@code ModJarFiles}). The
     * translated jar comes first, so its manifest answers; the caller may close it, which closes only this view.
     */
    public static FileSystem fileSystem(Path translated, Path original) throws IOException {
        Map<String, Listed> served = served(translated);
        if (served == null) throw new IOException(translated + " is not a class-only translation");
        Set<String> inPlace = new HashSet<>();
        Map<String, String> renamed = new HashMap<>();
        served.forEach((name, l) -> {
            if (l.source().equals(name)) inPlace.add(name);
            else renamed.put(name, l.source());
        });
        Path[] paths = renamed.isEmpty() ? new Path[] {translated, original}
                : new Path[] {translated, original, RenamedFiles.root(original, renamed)};
        return unionProvider().newFileSystem(new Filter(original, inPlace), paths);
    }

    private static volatile UnionFileSystemProvider union;

    /** The provider of {@link #fileSystem} views ({@link ZipLikeUnion}). */
    private static UnionFileSystemProvider unionProvider() {
        UnionFileSystemProvider p = union;
        if (p == null) union = p = new ZipLikeUnion();
        return p;
    }

    /**
     * The union filesystem as legacy code expects a jar's filesystem to behave (the JDK's zip filesystem): listing an absolute folder gives
     * absolute paths. The union lists the children of {@code /data} as {@code data/x} where the zip filesystem gives {@code /data/x}, and
     * code that takes {@code path.toString().indexOf("/data")} (Patchouli 1.16's book scan) then fails. Only these views use it; the game's
     * own unions are left as they are.
     */
    static final class ZipLikeUnion extends UnionFileSystemProvider {
        @Override
        public java.nio.file.DirectoryStream<Path> newDirectoryStream(Path dir, java.nio.file.DirectoryStream.Filter<? super Path> filter)
                throws IOException {
            if (!dir.isAbsolute()) return super.newDirectoryStream(dir, filter);
            java.nio.file.DirectoryStream<Path> in = super.newDirectoryStream(dir, p -> true);
            return new java.nio.file.DirectoryStream<>() {
                @Override
                public java.util.Iterator<Path> iterator() {
                    java.util.Iterator<Path> it = in.iterator();
                    return new java.util.Iterator<>() {
                        private Path next = advance();

                        private Path advance() {
                            while (it.hasNext()) {
                                Path p = it.next();
                                Path child = p.isAbsolute() || p.getFileName() == null ? p : dir.resolve(p.getFileName().toString());
                                try {
                                    if (filter.accept(child)) return child;
                                } catch (IOException e) {
                                    throw new java.io.UncheckedIOException(e);
                                }
                            }
                            return null;
                        }

                        @Override
                        public boolean hasNext() {
                            return next != null;
                        }

                        @Override
                        public Path next() {
                            if (next == null) throw new java.util.NoSuchElementException();
                            Path out = next;
                            next = advance();
                            return out;
                        }
                    };
                }

                @Override
                public void close() throws IOException {
                    in.close();
                }
            };
        }
    }

    /** Hides every entry of the original that the translated jar's index does not list; the translated jar passes unfiltered. */
    public static final class Filter implements UnionPathFilter {
        private final Path original;
        private final Set<String> files;
        private final Set<String> dirs = new HashSet<>();

        Filter(Path original, Set<String> files) {
            this.original = original;
            this.files = Set.copyOf(files);
            dirs.add("/");
            dirs.add("");
            for (String f : files) {
                for (int i = f.indexOf('/'); i >= 0; i = f.indexOf('/', i + 1)) dirs.add(f.substring(0, i + 1));
            }
        }

        @Override
        public boolean test(String entry, Path basePath) {
            if (!original.equals(basePath)) return true;
            return entry.endsWith("/") ? dirs.contains(entry) : files.contains(entry);
        }

        /** The user's jar this view reads from. */
        public Path original() {
            return original;
        }
    }

    /** Lines {@code translated TAB original} for the runtime ({@link LoaderFlags#OVERLAY_ORIGINALS}). */
    static String describe(Map<Path, Path> pairs) {
        StringBuilder sb = new StringBuilder();
        pairs.forEach((t, o) -> sb.append(t.toAbsolutePath().normalize()).append('\t').append(o.toAbsolutePath().normalize()).append('\n'));
        return sb.toString();
    }
}
