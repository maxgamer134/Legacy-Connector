package org.kylepitcock.legacyconnector.loader;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.NonWritableChannelException;
import java.nio.channels.SeekableByteChannel;
import java.nio.file.AccessMode;
import java.nio.file.ClosedFileSystemException;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.ProviderMismatchException;
import java.nio.file.ReadOnlyFileSystemException;
import java.nio.file.StandardOpenOption;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Files of the user's jar under the names the translation gave them (class-only cache, docs/wiki/Development.md): a translation that only
 * renamed a file (1.7.10 asset folders written in lower case) leaves it out and lists {@code name -> original name}; this read-only
 * filesystem shows each listed file under its new name, read from the user's jar. It is the third base path of the mod's union filesystem
 * (after the translated jar and the user's jar), which treats it as a folder: resolves names against its root, lists folders and opens files.
 * Nothing is extracted or copied; the user's jar is opened read-only on the first read and kept open while the game runs.
 */
public final class RenamedFiles extends FileSystem {
    private static final String SCHEME = "legacyconnector-renamed";
    private static final List<RenamedFiles> OPEN = Collections.synchronizedList(new ArrayList<>());

    private final Provider provider = new Provider();
    private final Path original;
    private final Map<String, String> files; // new name -> name in the user's jar
    /** The translated jar whose manifest this view serves, or null (see {@link #root(Path, Map, Path)}). */
    private final Path manifestOf;
    private final Map<String, Set<String>> dirs = new HashMap<>(); // folder ("" = root) -> child names
    private final RPath root = new RPath(this, true, new String[0]);
    private volatile ZipFile zip;
    private volatile boolean open = true;

    private RenamedFiles(Path original, Map<String, String> files, Path manifestOf) {
        this.original = original;
        this.manifestOf = manifestOf;
        Map<String, String> all = new HashMap<>(files);
        if (manifestOf != null) all.put(MANIFEST, MANIFEST);
        this.files = Map.copyOf(all);
        dirs.put("", new TreeSet<>());
        for (String name : this.files.keySet()) {
            String parent = "";
            for (String part : name.split("/")) {
                String path = parent.isEmpty() ? part : parent + "/" + part;
                dirs.computeIfAbsent(parent, k -> new TreeSet<>()).add(part);
                parent = path;
            }
        }
        dirs.keySet().removeAll(this.files.keySet());
    }

    /** The root folder of a view of {@code original} that shows each of {@code files}' values under its key. */
    public static Path root(Path original, Map<String, String> files) {
        return root(original, files, null);
    }

    // --- ATM8 client gaps
    private static final String MANIFEST = "META-INF/MANIFEST.MF";

    /**
     * As {@link #root(Path, Map)}, also showing {@code manifestOf}'s manifest. Securejarhandler takes a union's manifest from its LAST base
     * path that has one, and this view is the last: without it the user's jar answered, so a translated mod read as an untranslated one
     * ({@code LegacyConnector-Legacy-Version} missing; a hosted 1.19.2 Create was taken for the modern Create, pack client run 33).
     */
    public static Path root(Path original, Map<String, String> files, Path manifestOf) {
        RenamedFiles fs = new RenamedFiles(original, files, manifestOf);
        OPEN.add(fs);
        return fs.root;
    }

    private byte[] manifestBytes() throws IOException {
        try (ZipFile z = new ZipFile(manifestOf.toFile())) {
            ZipEntry entry = z.getEntry(MANIFEST);
            if (entry == null) return new byte[0];
            try (InputStream in = z.getInputStream(entry)) {
                return in.readAllBytes();
            }
        }
    }
    // --- END ATM8 client gaps

    /** Closes every view (tests: the user's jar must not stay open). */
    public static void closeAll() {
        synchronized (OPEN) {
            for (RenamedFiles fs : OPEN) {
                try {
                    fs.close();
                } catch (IOException ignored) {
                    // nothing to do
                }
            }
            OPEN.clear();
        }
    }

    private ZipFile zip() throws IOException {
        if (!open) throw new ClosedFileSystemException();
        ZipFile z = zip;
        if (z != null) return z;
        synchronized (this) {
            if (zip == null) zip = new ZipFile(original.toFile());
            return zip;
        }
    }

    private byte[] read(String name) throws IOException {
        String source = files.get(name);
        if (source == null) throw new NoSuchFileException(name);
        if (manifestOf != null && MANIFEST.equals(name)) return manifestBytes();
        ZipFile z = zip();
        ZipEntry entry = z.getEntry(source);
        if (entry == null) throw new NoSuchFileException(original + "!/" + source);
        try (InputStream in = z.getInputStream(entry)) {
            return in.readAllBytes();
        }
    }

    private Attributes attributes(String name) throws IOException {
        if (dirs.containsKey(name)) return new Attributes(true, 0);
        String source = files.get(name);
        if (source == null) return null;
        if (manifestOf != null && MANIFEST.equals(name)) return new Attributes(false, manifestBytes().length);
        ZipEntry entry = zip().getEntry(source);
        return new Attributes(false, entry == null ? 0 : entry.getSize());
    }

    private static String rel(Path path) {
        if (!(path instanceof RPath p)) throw new ProviderMismatchException();
        return ((RPath) p.toAbsolutePath().normalize()).relative();
    }

    // ---- FileSystem ----

    @Override
    public FileSystemProvider provider() {
        return provider;
    }

    @Override
    public synchronized void close() throws IOException {
        open = false;
        ZipFile z = zip;
        zip = null;
        if (z != null) z.close();
    }

    @Override
    public boolean isOpen() {
        return open;
    }

    @Override
    public boolean isReadOnly() {
        return true;
    }

    @Override
    public String getSeparator() {
        return "/";
    }

    @Override
    public Iterable<Path> getRootDirectories() {
        return List.of(root);
    }

    @Override
    public Iterable<FileStore> getFileStores() {
        return List.of();
    }

    @Override
    public Set<String> supportedFileAttributeViews() {
        return Set.of("basic");
    }

    @Override
    public Path getPath(String first, String... more) {
        StringBuilder sb = new StringBuilder(first);
        for (String m : more) if (!m.isEmpty()) sb.append('/').append(m);
        return RPath.parse(this, sb.toString());
    }

    @Override
    public PathMatcher getPathMatcher(String syntaxAndPattern) {
        throw new UnsupportedOperationException();
    }

    @Override
    public UserPrincipalLookupService getUserPrincipalLookupService() {
        throw new UnsupportedOperationException();
    }

    @Override
    public WatchService newWatchService() {
        throw new UnsupportedOperationException();
    }

    @Override
    public String toString() {
        return SCHEME + ":" + original;
    }

    // ---- Path ----

    private static final class RPath implements Path {
        private final RenamedFiles fs;
        private final boolean absolute;
        private final String[] names;

        RPath(RenamedFiles fs, boolean absolute, String[] names) {
            this.fs = fs;
            this.absolute = absolute;
            this.names = names;
        }

        static RPath parse(RenamedFiles fs, String text) {
            boolean abs = text.startsWith("/");
            List<String> parts = new ArrayList<>();
            for (String part : text.split("/")) if (!part.isEmpty()) parts.add(part);
            return new RPath(fs, abs, parts.toArray(new String[0]));
        }

        String relative() {
            return String.join("/", names);
        }

        private RPath of(Path other) {
            if (!(other instanceof RPath p) || p.fs != fs) throw new ProviderMismatchException();
            return p;
        }

        @Override
        public FileSystem getFileSystem() {
            return fs;
        }

        @Override
        public boolean isAbsolute() {
            return absolute;
        }

        @Override
        public Path getRoot() {
            return absolute ? fs.root : null;
        }

        @Override
        public Path getFileName() {
            return names.length == 0 ? null : new RPath(fs, false, new String[] {names[names.length - 1]});
        }

        @Override
        public Path getParent() {
            if (names.length == 0) return null;
            if (names.length == 1) return absolute ? fs.root : null;
            return new RPath(fs, absolute, Arrays.copyOf(names, names.length - 1));
        }

        @Override
        public int getNameCount() {
            return names.length;
        }

        @Override
        public Path getName(int index) {
            if (index < 0 || index >= names.length) throw new IllegalArgumentException();
            return new RPath(fs, false, new String[] {names[index]});
        }

        @Override
        public Path subpath(int beginIndex, int endIndex) {
            if (beginIndex < 0 || endIndex > names.length || beginIndex >= endIndex) throw new IllegalArgumentException();
            return new RPath(fs, false, Arrays.copyOfRange(names, beginIndex, endIndex));
        }

        @Override
        public boolean startsWith(Path other) {
            RPath o = of(other);
            if (o.absolute != absolute || o.names.length > names.length) return false;
            for (int i = 0; i < o.names.length; i++) if (!o.names[i].equals(names[i])) return false;
            return true;
        }

        @Override
        public boolean endsWith(Path other) {
            RPath o = of(other);
            if (o.absolute) return equals(o);
            if (o.names.length > names.length) return false;
            for (int i = 0; i < o.names.length; i++) if (!o.names[o.names.length - 1 - i].equals(names[names.length - 1 - i])) return false;
            return true;
        }

        @Override
        public Path normalize() {
            List<String> out = new ArrayList<>();
            for (String n : names) {
                if (n.equals(".")) continue;
                if (n.equals("..")) {
                    if (!out.isEmpty() && !out.get(out.size() - 1).equals("..")) out.remove(out.size() - 1);
                    else if (!absolute) out.add(n);
                    continue;
                }
                out.add(n);
            }
            return new RPath(fs, absolute, out.toArray(new String[0]));
        }

        @Override
        public Path resolve(Path other) {
            RPath o = of(other);
            if (o.absolute) return o;
            if (o.names.length == 0) return this;
            String[] joined = Arrays.copyOf(names, names.length + o.names.length);
            System.arraycopy(o.names, 0, joined, names.length, o.names.length);
            return new RPath(fs, absolute, joined);
        }

        @Override
        public Path resolve(String other) {
            return resolve(parse(fs, other));
        }

        @Override
        public Path relativize(Path other) {
            RPath o = of(other);
            if (o.absolute != absolute) throw new IllegalArgumentException("one path is absolute, the other not");
            int common = 0;
            while (common < names.length && common < o.names.length && names[common].equals(o.names[common])) common++;
            List<String> out = new ArrayList<>();
            for (int i = common; i < names.length; i++) out.add("..");
            out.addAll(Arrays.asList(o.names).subList(common, o.names.length));
            return new RPath(fs, false, out.toArray(new String[0]));
        }

        @Override
        public URI toUri() {
            return URI.create(SCHEME + ":" + toAbsolutePath());
        }

        @Override
        public Path toAbsolutePath() {
            return absolute ? this : new RPath(fs, true, names);
        }

        @Override
        public Path toRealPath(LinkOption... options) throws IOException {
            Path real = toAbsolutePath().normalize();
            fs.provider.checkAccess(real);
            return real;
        }

        @Override
        public WatchKey register(WatchService watcher, WatchEvent.Kind<?>[] events, WatchEvent.Modifier... modifiers) {
            throw new UnsupportedOperationException();
        }

        @Override
        public int compareTo(Path other) {
            return toString().compareTo(other.toString());
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof RPath p && p.fs == fs && p.absolute == absolute && Arrays.equals(p.names, names);
        }

        @Override
        public int hashCode() {
            return Arrays.hashCode(names) * 31 + (absolute ? 1 : 0);
        }

        @Override
        public String toString() {
            return (absolute ? "/" : "") + relative();
        }
    }

    // ---- attributes and reading ----

    private record Attributes(boolean directory, long size) implements BasicFileAttributes {
        private static final FileTime EPOCH = FileTime.fromMillis(0);

        @Override
        public FileTime lastModifiedTime() {
            return EPOCH;
        }

        @Override
        public FileTime lastAccessTime() {
            return EPOCH;
        }

        @Override
        public FileTime creationTime() {
            return EPOCH;
        }

        @Override
        public boolean isRegularFile() {
            return !directory;
        }

        @Override
        public boolean isDirectory() {
            return directory;
        }

        @Override
        public boolean isSymbolicLink() {
            return false;
        }

        @Override
        public boolean isOther() {
            return false;
        }

        @Override
        public Object fileKey() {
            return null;
        }
    }

    /** A read-only channel over the bytes of one file. */
    private static final class BytesChannel implements SeekableByteChannel {
        private final byte[] data;
        private long position;
        private boolean open = true;

        BytesChannel(byte[] data) {
            this.data = data;
        }

        @Override
        public int read(ByteBuffer dst) throws IOException {
            if (!open) throw new java.nio.channels.ClosedChannelException();
            if (position >= data.length) return -1;
            int n = (int) Math.min(dst.remaining(), data.length - position);
            dst.put(data, (int) position, n);
            position += n;
            return n;
        }

        @Override
        public int write(ByteBuffer src) {
            throw new NonWritableChannelException();
        }

        @Override
        public long position() {
            return position;
        }

        @Override
        public SeekableByteChannel position(long newPosition) {
            if (newPosition < 0) throw new IllegalArgumentException();
            position = newPosition;
            return this;
        }

        @Override
        public long size() {
            return data.length;
        }

        @Override
        public SeekableByteChannel truncate(long size) {
            throw new NonWritableChannelException();
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public void close() {
            open = false;
        }
    }

    // ---- provider ----

    private final class Provider extends FileSystemProvider {
        @Override
        public String getScheme() {
            return SCHEME;
        }

        @Override
        public FileSystem newFileSystem(URI uri, Map<String, ?> env) {
            throw new UnsupportedOperationException();
        }

        @Override
        public FileSystem getFileSystem(URI uri) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Path getPath(URI uri) {
            throw new UnsupportedOperationException();
        }

        @Override
        public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options, FileAttribute<?>... attrs) throws IOException {
            for (OpenOption o : options) {
                if (o != StandardOpenOption.READ && o != LinkOption.NOFOLLOW_LINKS) throw new ReadOnlyFileSystemException();
            }
            return new BytesChannel(read(rel(path)));
        }

        @Override
        public DirectoryStream<Path> newDirectoryStream(Path dir, DirectoryStream.Filter<? super Path> filter) throws IOException {
            String name = rel(dir);
            Set<String> children = dirs.get(name);
            if (children == null) throw new java.nio.file.NotDirectoryException(dir.toString());
            List<Path> out = new ArrayList<>(children.size());
            for (String child : children) {
                Path p = dir.resolve(child);
                if (filter == null || filter.accept(p)) out.add(p);
            }
            return new DirectoryStream<>() {
                @Override
                public Iterator<Path> iterator() {
                    return out.iterator();
                }

                @Override
                public void close() {
                }
            };
        }

        @Override
        public void createDirectory(Path dir, FileAttribute<?>... attrs) {
            throw new ReadOnlyFileSystemException();
        }

        @Override
        public void delete(Path path) {
            throw new ReadOnlyFileSystemException();
        }

        @Override
        public void copy(Path source, Path target, CopyOption... options) {
            throw new ReadOnlyFileSystemException();
        }

        @Override
        public void move(Path source, Path target, CopyOption... options) {
            throw new ReadOnlyFileSystemException();
        }

        @Override
        public boolean isSameFile(Path path, Path path2) {
            return path.toAbsolutePath().normalize().equals(path2.toAbsolutePath().normalize());
        }

        @Override
        public boolean isHidden(Path path) {
            return false;
        }

        @Override
        public FileStore getFileStore(Path path) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void checkAccess(Path path, AccessMode... modes) throws IOException {
            for (AccessMode m : modes) if (m == AccessMode.WRITE) throw new ReadOnlyFileSystemException();
            String name = rel(path);
            if (!dirs.containsKey(name) && !files.containsKey(name)) throw new NoSuchFileException(path.toString());
        }

        @Override
        public <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type, LinkOption... options) {
            return null;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type, LinkOption... options) throws IOException {
            if (!type.isAssignableFrom(Attributes.class)) throw new UnsupportedOperationException(type.getName());
            Attributes a = attributes(rel(path));
            if (a == null) throw new NoSuchFileException(path.toString());
            return (A) a;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <A extends BasicFileAttributes> A readAttributesIfExists(Path path, Class<A> type, LinkOption... options) throws IOException {
            if (!type.isAssignableFrom(Attributes.class)) throw new UnsupportedOperationException(type.getName());
            return (A) attributes(rel(path));
        }

        @Override
        public Map<String, Object> readAttributes(Path path, String attributes, LinkOption... options) throws IOException {
            Attributes a = attributes(rel(path));
            if (a == null) throw new NoSuchFileException(path.toString());
            Map<String, Object> out = new HashMap<>();
            out.put("isDirectory", a.isDirectory());
            out.put("isRegularFile", a.isRegularFile());
            out.put("size", a.size());
            out.put("lastModifiedTime", a.lastModifiedTime());
            return out;
        }

        @Override
        public void setAttribute(Path path, String attribute, Object value, LinkOption... options) {
            throw new ReadOnlyFileSystemException();
        }
    }
}
