package org.kylebeep.legacyconnector.compat.jdk;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.Charset;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.util.Map;
import java.util.jar.JarFile;
import java.util.zip.ZipFile;
import org.kylebeep.legacyconnector.core.TranslatedJars;

/**
 * Legacy code opening a hosted mod's file by path ({@code ModFile.getFilePath()}, {@code IModFile.getFilePath()},
 * {@code SecureJar.getPrimaryPath()}, a {@code CodeSource} location) as a zip. With the class-only cache that file is the translated jar, which
 * holds only what the translation wrote; the mod's unchanged files are served from the user's jar. These stand in for
 * {@code FileSystems.newFileSystem}, {@code new ZipFile} and {@code new JarFile} (loader {@code JavaCompatRedirects} and the 1.20.1 tables'
 * {@code java/} rows) and open such a file as the game reads it ({@link TranslatedJars}): Patchouli 1.16 walking every mod's
 * {@code data/<id>/patchouli_books}. The jar of a mod for 1.12.2 or older opens as the user installed it: such code lists its own jar and looks for the names
 * it shipped, folders included, which the translation changed ({@link #shipped}). Any other file opens as before. A jar whose own code reads its own file stays whole anyway
 * ({@code OverlayJars.findsOwnJar}); this is for libraries reading other mods' files.
 */
public final class ModJarFiles {
    private ModJarFiles() {}

    // FileSystems.newFileSystem

    public static FileSystem newFileSystem(Path path) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return opened(view != null ? view : FileSystems.newFileSystem(path), path);
    }

    public static FileSystem newFileSystem(Path path, ClassLoader loader) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return opened(view != null ? view : FileSystems.newFileSystem(path, loader), path);
    }

    public static FileSystem newFileSystem(Path path, Map<String, ?> env) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return opened(view != null ? view : FileSystems.newFileSystem(path, env), path);
    }

    public static FileSystem newFileSystem(Path path, Map<String, ?> env, ClassLoader loader) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return opened(view != null ? view : FileSystems.newFileSystem(path, env, loader), path);
    }

    public static FileSystem newFileSystem(URI uri, Map<String, ?> env) throws IOException {
        Path jar = jarOf(uri);
        FileSystem view = jar == null ? null : TranslatedJars.unionView(jar);
        return opened(view != null ? view : FileSystems.newFileSystem(uri, env), jar);
    }

    public static FileSystem newFileSystem(URI uri, Map<String, ?> env, ClassLoader loader) throws IOException {
        Path jar = jarOf(uri);
        FileSystem view = jar == null ? null : TranslatedJars.unionView(jar);
        return opened(view != null ? view : FileSystems.newFileSystem(uri, env, loader), jar);
    }

    /** The jar the user installed, by the filesystem legacy code opened of its translation. */
    private static final Map<FileSystem, Path> INSTALLED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static FileSystem opened(FileSystem view, Path jar) {
        Path installed = installed(jar);
        if (installed != null) INSTALLED.put(view, installed);
        return view;
    }

    /** The jar the user installed when {@code jar} is its translation (whole or class-only), else null. */
    private static Path installed(Path jar) {
        if (jar == null) return null;
        Path original = TranslatedJars.originalOf(jar);
        if (original != null) return original;
        try {
            var mod = ResourceCompat.recordOf(jar.toUri().toURL());
            original = mod == null ? null : mod.originalFile();
            return original == null || original.toAbsolutePath().normalize().equals(jar.toAbsolutePath().normalize()) ? null : original;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * {@code FileSystem.getPath}: a mod names its files as it shipped them, and the translation gave its assets the modern names (lower case). A
     * path that is not there answers the installed jar's own, so a folder that is copied out keeps its files' names
     * (Chocolate Quest's {@code assets/cqrepoured/defaultConfigs}).
     */
    public static Path getPath(FileSystem fs, String first, String... more) {
        Path path = fs.getPath(first, more);
        // Java 8's zip file system read a backslash as a separator (a folder put together with File.separator on Windows); today's reads it as part of a name
        if (fs != FileSystems.getDefault() && (first.indexOf('\\') >= 0 || String.join("", more).indexOf('\\') >= 0) && !java.nio.file.Files.exists(path)) {
            first = first.replace('\\', '/');
            more = java.util.Arrays.stream(more).map(part -> part.replace('\\', '/')).toArray(String[]::new);
            path = fs.getPath(first, more);
        }
        Path installed = INSTALLED.get(fs);
        if (installed == null || java.nio.file.Files.exists(path)) return path;
        try {
            Path own = TranslatedJars.fileSystem(installed).getPath(first, more);
            return java.nio.file.Files.exists(own) ? own : path;
        } catch (IOException | RuntimeException e) {
            return path;
        }
    }

    /** {@code ZipFile.getEntry} by the name the mod shipped the file under: the entry the translation made of it. */
    public static java.util.zip.ZipEntry getEntry(ZipFile zip, String name) {
        java.util.zip.ZipEntry entry = zip.getEntry(name);
        String own = entry == null && name != null ? shippedName(zip, name) : null;
        if (own != null) return zip.getEntry(own);
        String now = entry != null || name == null ? null : ResourceCompat.lowerAssets(name);
        return now == null || installed(Path.of(zip.getName())) == null ? entry : zip.getEntry(now);
    }

    /** The same call on a variable of the type {@code JarFile}. */
    public static java.util.zip.ZipEntry getEntry(JarFile jar, String name) {
        return getEntry((ZipFile) jar, name);
    }

    public static java.util.jar.JarEntry getJarEntry(JarFile jar, String name) {
        java.util.jar.JarEntry entry = jar.getJarEntry(name);
        String own = entry == null && name != null ? shippedName(jar, name) : null;
        if (own != null) return jar.getJarEntry(own);
        String now = entry != null || name == null ? null : ResourceCompat.lowerAssets(name);
        return now == null || installed(Path.of(jar.getName())) == null ? entry : jar.getJarEntry(now);
    }

    /** The file of a {@code jar:file:...!/} URI, or null. */
    static Path jarOf(URI uri) {
        if (uri == null || !"jar".equalsIgnoreCase(uri.getScheme())) return null;
        String inner = uri.getRawSchemeSpecificPart();
        int bang = inner.indexOf("!/");
        if (bang >= 0) inner = inner.substring(0, bang);
        try {
            URI file = new URI(inner);
            return "file".equalsIgnoreCase(file.getScheme()) ? Path.of(file) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Whether a mod is for 1.12.2 or older; replaced by tests, which have no record of a mod. */
    static java.util.function.Predicate<org.kylebeep.legacyconnector.core.LegacyModRecord> old =
            mod -> mod != null && !org.kylebeep.legacyconnector.core.LegacyMods.hostedInPlace(mod.version);

    /** The jar the user installed when {@code jar} is the translation of a mod for 1.12.2 or older, else null. */
    private static Path shipped(Path jar) {
        Path installed = installed(jar);
        if (installed == null) return null;
        try {
            return old.test(ResourceCompat.recordOf(jar.toUri().toURL())) ? installed : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Per jar opened as it was installed: the shipped name of each file by the name the translation gave it, for a name taken from a resource's URL. */
    private static final Map<ZipFile, Map<String, String>> SHIPPED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private static <Z extends ZipFile> Z asShipped(Z zip) {
        SHIPPED.put(zip, Map.of());
        return zip;
    }

    /** The name {@code zip}, a jar opened as it was installed, holds {@code name} under; null for any other zip and any other name. */
    private static String shippedName(ZipFile zip, String name) {
        Map<String, String> names = SHIPPED.get(zip);
        if (names == null) return null;
        if (names.isEmpty()) {
            Map<String, String> read = new java.util.HashMap<>();
            read.put("", "");
            zip.stream().map(java.util.zip.ZipEntry::getName).forEach(n -> {
                String now = ResourceCompat.lowerAssets(n);
                if (now != null) read.putIfAbsent(now, n);
            });
            SHIPPED.put(zip, names = read);
        }
        return names.get(name);
    }

    // new ZipFile(...)

    public static ZipFile zipFile(String name) throws IOException {
        return zipFile(new File(name));
    }

    public static ZipFile zipFile(File file) throws IOException {
        Path shipped = shipped(file.toPath());
        return shipped != null ? asShipped(new ZipFile(shipped.toFile())) : TranslatedJars.open(file);
    }

    public static ZipFile zipFile(File file, int mode) throws IOException {
        if (mode == ZipFile.OPEN_READ && shipped(file.toPath()) != null) return zipFile(file);
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.open(file) : new ZipFile(file, mode);
    }

    public static ZipFile zipFile(String name, Charset charset) throws IOException {
        return zipFile(new File(name), charset);
    }

    public static ZipFile zipFile(File file, Charset charset) throws IOException {
        Path shipped = shipped(file.toPath());
        if (shipped != null) return asShipped(new ZipFile(shipped.toFile(), charset));
        return TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.open(file) : new ZipFile(file, charset);
    }

    public static ZipFile zipFile(File file, int mode, Charset charset) throws IOException {
        if (mode == ZipFile.OPEN_READ && shipped(file.toPath()) != null) return zipFile(file, charset);
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.open(file) : new ZipFile(file, mode, charset);
    }

    // new JarFile(...)

    /** {@code JarURLConnection.getJarFile()}: a mod that lists its own folder through the connection of that folder's URL. */
    public static JarFile getJarFile(java.net.JarURLConnection connection) throws IOException {
        JarFile jar = connection.getJarFile();
        if (shipped(Path.of(jar.getName())) != null) return jarFile(new File(jar.getName()), true);
        return TranslatedJars.originalOf(Path.of(jar.getName())) == null ? jar : TranslatedJars.openJar(Path.of(jar.getName()), true);
    }

    // a name goes through java.io.File as JarFile(String) did: legacy code passes a URL's path ("/C:/Users/..." on Windows: Applied
    // Energistics 2 listing its recipe files), which File reads as C:\Users\... and Path.of rejects
    public static JarFile jarFile(String name) throws IOException {
        return jarFile(new File(name), true);
    }

    public static JarFile jarFile(String name, boolean verify) throws IOException {
        return jarFile(new File(name), verify);
    }

    public static JarFile jarFile(File file) throws IOException {
        return jarFile(file, true);
    }

    public static JarFile jarFile(File file, boolean verify) throws IOException {
        Path shipped = shipped(file.toPath());
        return shipped != null ? asShipped(new JarFile(shipped.toFile(), verify)) : TranslatedJars.openJar(file.toPath(), verify);
    }

    public static JarFile jarFile(File file, boolean verify, int mode) throws IOException {
        if (mode == ZipFile.OPEN_READ && shipped(file.toPath()) != null) return jarFile(file, verify);
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.openJar(file.toPath(), verify)
                : new JarFile(file, verify, mode);
    }

    public static JarFile jarFile(File file, boolean verify, int mode, Runtime.Version version) throws IOException {
        if (mode == ZipFile.OPEN_READ && shipped(file.toPath()) != null) return jarFile(file, verify);
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.openJar(file.toPath(), verify)
                : new JarFile(file, verify, mode, version);
    }
}
