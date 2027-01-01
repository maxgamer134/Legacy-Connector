package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.core.flags.Flags;

/**
 * Reading a translated legacy jar as one archive. With the class-only cache (docs/wiki/Development.md, "Class-only cache") a translated jar
 * holds what the layer wrote and lists in {@link #INDEX} the files the user's jar serves unchanged; the game reads the mod from both through
 * its union filesystem. Code that opens the translated file itself (as a zip) goes through here to see the same entries: the translated
 * jar's, then the listed ones of the user's jar (a file the translation only renamed under its new name), nothing else of it. Any other
 * file opens as it is.
 */
public final class TranslatedJars {
    /** Same as the loader's {@code OverlayJars.INDEX}. */
    public static final String INDEX = "META-INF/legacyconnector/original-files.tsv";

    private static volatile Map<Path, Path> originals;
    private static final Map<Path, Map<String, String>> SERVED = new ConcurrentHashMap<>();
    private static final Map<Path, FileSystem> FILESYSTEMS = new ConcurrentHashMap<>();

    private TranslatedJars() {}

    /** The user's jar that serves the unchanged files of the translated {@code jar}, or null (a whole jar, or any other file). */
    public static Path originalOf(Path jar) {
        if (jar == null) return null;
        Map<Path, Path> map = originals;
        if (map == null) {
            map = new HashMap<>();
            String text = Flags.OVERLAY_ORIGINALS.get();
            if (text != null) {
                for (String line : text.split("\n")) {
                    int tab = line.indexOf('\t');
                    if (tab > 0) map.put(Path.of(line.substring(0, tab)), Path.of(line.substring(tab + 1)));
                }
            }
            originals = map;
        }
        if (map.isEmpty()) return null;
        return map.get(jar.toAbsolutePath().normalize());
    }

    /** Reads {@link Flags#OVERLAY_ORIGINALS} again (tests). */
    public static void forget() {
        originals = null;
        SERVED.clear();
    }

    /** {@code jar} as one zip: a class-only translation joined with the files its original serves, any other file as it is. */
    public static ZipFile open(Path jar) throws IOException {
        Path original = originalOf(jar);
        return original == null ? new ZipFile(jar.toFile()) : new Joined(jar, original, served(jar));
    }

    public static ZipFile open(File jar) throws IOException {
        return open(jar.toPath());
    }

    /**
     * The path of entry {@code name} of {@code jar} in a zip filesystem (opened once per file and kept): in the translated jar, or for a file
     * its original serves, in the original.
     */
    public static Path entryPath(Path jar, String name) throws IOException {
        Path in = fileSystem(jar).getPath(name);
        Path original = originalOf(jar);
        String source;
        if (original == null || Files.exists(in) || (source = served(jar).get(name)) == null) return in;
        return fileSystem(original).getPath(source);
    }

    /** {@code jar} alone as a filesystem, opened once and kept: not to be closed by the caller. */
    public static FileSystem fileSystem(Path jar) throws IOException {
        Path key = jar.toAbsolutePath().normalize();
        FileSystem fs = FILESYSTEMS.get(key);
        if (fs != null && fs.isOpen()) return fs;
        synchronized (FILESYSTEMS) {
            fs = FILESYSTEMS.get(key);
            if (fs == null || !fs.isOpen()) {
                fs = FileSystems.newFileSystem(key);
                FILESYSTEMS.put(key, fs);
            }
            return fs;
        }
    }

    /**
     * The address of a file inside a jar ({@code jar:file:...!/name}) that opens: mods make one from their own jar's place, which is the translated jar, and
     * a file its original serves is there. Any other address as it is.
     */
    public static URL address(URL url) {
        int inside;
        if (url == null || !"jar".equals(url.getProtocol()) || !url.getFile().startsWith("file:") || (inside = url.getFile().indexOf("!/")) < 0) return url;
        try {
            Path jar = Path.of(new URI(url.getFile().substring(0, inside)));
            if (originalOf(jar) == null) return url;
            String name = new URI(url.getFile().substring(inside + 1)).getPath().substring(1);
            String source = served(jar).get(name);
            if (source == null) return url;
            return new URI("jar:" + originalOf(jar).toUri() + "!" + new URI(null, null, "/" + source, null).getRawPath()).toURL();
        } catch (IOException | URISyntaxException | IllegalArgumentException e) {
            return url;
        }
    }

    /** An entry of the user's jar: the file and the name there. */
    public record OriginalEntry(Path jar, String name) {}

    /**
     * Where the user's jar holds {@code name} (a file, or a folder without its trailing slash) of the class-only translation {@code jar}, or
     * null when its original does not serve it. A file the translation renamed answers its name in the original, and so does a folder.
     */
    public static OriginalEntry originalEntry(Path jar, String name) throws IOException {
        Path original = originalOf(jar);
        if (original == null) return null;
        Map<String, String> names = served(jar);
        String source = names.get(name);
        if (source != null) return new OriginalEntry(original, source);
        String folder = name + "/";
        String found = null;
        for (var e : names.entrySet()) {
            if (!e.getKey().startsWith(folder)) continue;
            String below = e.getKey().substring(folder.length());
            String from = e.getValue();
            int at = from.length() - below.length();
            if (at < 1 || from.charAt(at - 1) != '/' || !from.regionMatches(true, at, below, 0, below.length())) continue;
            String there = from.substring(0, at - 1);
            if (there.equals(name)) return new OriginalEntry(original, name);
            if (found == null || there.compareTo(found) < 0) found = there;
        }
        return found == null ? null : new OriginalEntry(original, found);
    }

    /** The names {@code jar}'s index lists, each with the original's name for it (empty for a whole jar). */
    static Map<String, String> served(Path jar) throws IOException {
        Path key = jar.toAbsolutePath().normalize();
        Map<String, String> names = SERVED.get(key);
        if (names != null) return names;
        try (ZipFile zip = new ZipFile(key.toFile())) {
            names = served(zip);
        }
        SERVED.put(key, names);
        return names;
    }

    static Map<String, String> served(ZipFile translated) throws IOException {
        ZipEntry entry = translated.getEntry(INDEX);
        if (entry == null) return Map.of();
        String text;
        try (InputStream in = translated.getInputStream(entry)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        // crc TAB size TAB name [TAB name in the original]
        Map<String, String> names = new HashMap<>();
        String[] lines = text.split("\n");
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length == 3) names.put(f[2], f[2]);
            else if (f.length == 4) names.put(f[2], f[3]);
        }
        return Map.copyOf(names);
    }

    /** As {@link #open(Path)}, as a {@link JarFile} ({@code new JarFile(file)} of legacy code). */
    public static JarFile openJar(Path jar, boolean verify) throws IOException {
        Path original = originalOf(jar);
        return original == null ? new JarFile(jar.toFile(), verify) : new JoinedJar(jar, original, served(jar), verify);
    }

    private static volatile java.lang.reflect.Method unionViewMethod;

    /**
     * {@code jar} as a new filesystem: for a class-only translation the union the game reads the mod from (translated jar, then the files its
     * original serves, renamed ones under their new names; the loader's {@code OverlayJars.fileSystem}), null for any other file. The caller
     * owns it and may close it.
     */
    public static FileSystem unionView(Path jar) throws IOException {
        Path original = originalOf(jar);
        if (original == null) return null;
        try {
            java.lang.reflect.Method m = unionViewMethod;
            if (m == null) {
                m = Class.forName("org.kylebeep.legacyconnector.loader.OverlayJars").getMethod("fileSystem", Path.class, Path.class);
                unionViewMethod = m;
            }
            return (FileSystem) m.invoke(null, jar.toAbsolutePath().normalize(), original);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw new IOException("cannot open " + jar + " with the files of " + original, e.getCause());
        } catch (ReflectiveOperationException | LinkageError e) {
            throw new IOException("cannot open " + jar + " with the files of " + original, e);
        }
    }

    /** The files of the original that the translated jar does not hold itself, read for {@link Joined} and {@link JoinedJar}. */
    private static final class Served {
        final ZipFile original;
        final Map<String, String> names;

        Served(Path original, Map<String, String> names) throws IOException {
            this.original = new ZipFile(original.toFile());
            this.names = names;
        }

        /** The original's entry for {@code name}, under that name (a renamed file gets a copy of the entry with the new name). */
        ZipEntry entry(String name, boolean asJarEntry) {
            String source = names.get(name);
            ZipEntry there = source == null ? null : original.getEntry(source);
            if (there == null) return null;
            if (source.equals(name)) return asJarEntry ? new JarEntry(there) : there;
            ZipEntry renamed = asJarEntry ? new JarEntry(name) : new ZipEntry(name);
            renamed.setTime(there.getTime());
            if (there.getSize() >= 0) renamed.setSize(there.getSize());
            if (there.getCrc() >= 0) renamed.setCrc(there.getCrc());
            return renamed;
        }

        InputStream stream(String name) throws IOException {
            ZipEntry there = original.getEntry(names.get(name));
            return there == null ? null : original.getInputStream(there);
        }

        /** {@code own}'s entries, then those of the original not shadowed by one of them. */
        List<ZipEntry> all(Enumeration<? extends ZipEntry> own, java.util.function.Predicate<String> owned, boolean asJarEntry) {
            List<ZipEntry> out = new ArrayList<>();
            while (own.hasMoreElements()) out.add(own.nextElement());
            for (String name : new java.util.TreeSet<>(names.keySet())) {
                if (owned.test(name)) continue;
                ZipEntry entry = entry(name, asJarEntry);
                if (entry != null) out.add(entry);
            }
            return out;
        }
    }

    /** {@link Joined} as a {@link JarFile}: entries of the original are {@link JarEntry}s, so {@code getJarEntry} works on them too. */
    private static final class JoinedJar extends JarFile {
        private final Served served;

        JoinedJar(Path translated, Path original, Map<String, String> names, boolean verify) throws IOException {
            super(translated.toFile(), verify);
            try {
                this.served = new Served(original, names);
            } catch (IOException | RuntimeException e) {
                super.close();
                throw e;
            }
        }

        private boolean own(String name) {
            return super.getEntry(name) != null;
        }

        @Override
        public ZipEntry getEntry(String name) {
            ZipEntry own = super.getEntry(name);
            if (own != null || !served.names.containsKey(name)) return own;
            return served.entry(name, true);
        }

        @Override
        public JarEntry getJarEntry(String name) {
            return (JarEntry) getEntry(name);
        }

        @Override
        public synchronized InputStream getInputStream(ZipEntry entry) throws IOException {
            if (own(entry.getName()) || !served.names.containsKey(entry.getName())) return super.getInputStream(entry);
            return served.stream(entry.getName());
        }

        private List<ZipEntry> all() {
            return served.all(super.entries(), this::own, true);
        }

        @Override
        public Enumeration<JarEntry> entries() {
            List<JarEntry> out = new ArrayList<>();
            for (ZipEntry e : all()) out.add(e instanceof JarEntry j ? j : new JarEntry(e));
            return Collections.enumeration(out);
        }

        @Override
        public Stream<JarEntry> stream() {
            return Collections.list(entries()).stream();
        }

        @Override
        public int size() {
            return all().size();
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                served.original.close();
            }
        }
    }

    /** The translated jar with the listed files of its original, as one {@link ZipFile}: the translated jar's entries first. */
    private static final class Joined extends ZipFile {
        private final ZipFile original;
        private final Map<String, String> served;

        Joined(Path translated, Path original, Map<String, String> served) throws IOException {
            super(translated.toFile());
            try {
                this.original = new ZipFile(original.toFile());
            } catch (IOException | RuntimeException e) {
                super.close();
                throw e;
            }
            this.served = served;
        }

        private boolean fromOriginal(String name) {
            return super.getEntry(name) == null && served.containsKey(name);
        }

        /** The original's entry for {@code name}, under that name (a renamed file gets a copy of the entry with the new name). */
        private ZipEntry servedEntry(String name) {
            String source = served.get(name);
            ZipEntry there = source == null ? null : original.getEntry(source);
            if (there == null || source.equals(name)) return there;
            ZipEntry renamed = new ZipEntry(name);
            renamed.setTime(there.getTime());
            if (there.getSize() >= 0) renamed.setSize(there.getSize());
            if (there.getCrc() >= 0) renamed.setCrc(there.getCrc());
            return renamed;
        }

        @Override
        public ZipEntry getEntry(String name) {
            ZipEntry own = super.getEntry(name);
            if (own != null || !served.containsKey(name)) return own;
            return servedEntry(name);
        }

        @Override
        public InputStream getInputStream(ZipEntry entry) throws IOException {
            if (!fromOriginal(entry.getName())) return super.getInputStream(entry);
            ZipEntry there = original.getEntry(served.get(entry.getName()));
            return there == null ? null : original.getInputStream(there);
        }

        private List<ZipEntry> all() {
            List<ZipEntry> out = new ArrayList<>(super.size() + served.size());
            for (Enumeration<? extends ZipEntry> e = super.entries(); e.hasMoreElements(); ) out.add(e.nextElement());
            for (String name : new java.util.TreeSet<>(served.keySet())) {
                if (!fromOriginal(name)) continue;
                ZipEntry entry = servedEntry(name);
                if (entry != null) out.add(entry);
            }
            return out;
        }

        @Override
        public Enumeration<? extends ZipEntry> entries() {
            return Collections.enumeration(all());
        }

        @Override
        public Stream<? extends ZipEntry> stream() {
            return all().stream();
        }

        @Override
        public int size() {
            return all().size();
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                original.close();
            }
        }
    }
}
