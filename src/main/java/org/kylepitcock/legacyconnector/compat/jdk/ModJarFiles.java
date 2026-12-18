package org.kylepitcock.legacyconnector.compat.jdk;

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
import org.kylepitcock.legacyconnector.core.TranslatedJars;

/**
 * Legacy code opening a hosted mod's file by path ({@code ModFile.getFilePath()}, {@code IModFile.getFilePath()},
 * {@code SecureJar.getPrimaryPath()}, a {@code CodeSource} location) as a zip. With the class-only cache that file is the translated jar, which
 * holds only what the translation wrote; the mod's unchanged files are served from the user's jar. These stand in for
 * {@code FileSystems.newFileSystem}, {@code new ZipFile} and {@code new JarFile} (loader {@code JavaCompatRedirects} and the 1.20.1 tables'
 * {@code java/} rows) and open such a file as the game reads it ({@link TranslatedJars}): Patchouli 1.16 walking every mod's
 * {@code data/<id>/patchouli_books}. Any other file opens as before. A jar whose own code reads its own file stays whole anyway
 * ({@code OverlayJars.findsOwnJar}); this is for libraries reading other mods' files.
 */
public final class ModJarFiles {
    private ModJarFiles() {}

    // FileSystems.newFileSystem

    public static FileSystem newFileSystem(Path path) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return view != null ? view : FileSystems.newFileSystem(path);
    }

    public static FileSystem newFileSystem(Path path, ClassLoader loader) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return view != null ? view : FileSystems.newFileSystem(path, loader);
    }

    public static FileSystem newFileSystem(Path path, Map<String, ?> env) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return view != null ? view : FileSystems.newFileSystem(path, env);
    }

    public static FileSystem newFileSystem(Path path, Map<String, ?> env, ClassLoader loader) throws IOException {
        FileSystem view = TranslatedJars.unionView(path);
        return view != null ? view : FileSystems.newFileSystem(path, env, loader);
    }

    public static FileSystem newFileSystem(URI uri, Map<String, ?> env) throws IOException {
        Path jar = jarOf(uri);
        FileSystem view = jar == null ? null : TranslatedJars.unionView(jar);
        return view != null ? view : FileSystems.newFileSystem(uri, env);
    }

    public static FileSystem newFileSystem(URI uri, Map<String, ?> env, ClassLoader loader) throws IOException {
        Path jar = jarOf(uri);
        FileSystem view = jar == null ? null : TranslatedJars.unionView(jar);
        return view != null ? view : FileSystems.newFileSystem(uri, env, loader);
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

    // new ZipFile(...)

    public static ZipFile zipFile(String name) throws IOException {
        return zipFile(new File(name));
    }

    public static ZipFile zipFile(File file) throws IOException {
        return TranslatedJars.open(file);
    }

    public static ZipFile zipFile(File file, int mode) throws IOException {
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.open(file) : new ZipFile(file, mode);
    }

    public static ZipFile zipFile(String name, Charset charset) throws IOException {
        return zipFile(new File(name), charset);
    }

    public static ZipFile zipFile(File file, Charset charset) throws IOException {
        return TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.open(file) : new ZipFile(file, charset);
    }

    public static ZipFile zipFile(File file, int mode, Charset charset) throws IOException {
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.open(file) : new ZipFile(file, mode, charset);
    }

    // new JarFile(...)

    public static JarFile jarFile(String name) throws IOException {
        return TranslatedJars.openJar(Path.of(name), true);
    }

    public static JarFile jarFile(String name, boolean verify) throws IOException {
        return TranslatedJars.openJar(Path.of(name), verify);
    }

    public static JarFile jarFile(File file) throws IOException {
        return TranslatedJars.openJar(file.toPath(), true);
    }

    public static JarFile jarFile(File file, boolean verify) throws IOException {
        return TranslatedJars.openJar(file.toPath(), verify);
    }

    public static JarFile jarFile(File file, boolean verify, int mode) throws IOException {
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.openJar(file.toPath(), verify)
                : new JarFile(file, verify, mode);
    }

    public static JarFile jarFile(File file, boolean verify, int mode, Runtime.Version version) throws IOException {
        return mode == ZipFile.OPEN_READ && TranslatedJars.originalOf(file.toPath()) != null ? TranslatedJars.openJar(file.toPath(), verify)
                : new JarFile(file, verify, mode, version);
    }
}
