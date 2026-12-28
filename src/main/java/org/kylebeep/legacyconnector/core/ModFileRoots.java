package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import net.neoforged.neoforgespi.locating.IModFile;

/**
 * A mod file's contents as one folder. FancyModLoader 11 answers single files only ({@code IModFile.getContents()}); hosted mods and the
 * layer's own scans list folders through {@code java.nio.file}, as the older loaders' mod files allowed. A jar is opened as a filesystem once
 * and stays open while the game runs; a class-only translation joins the files its original serves ({@link TranslatedJars#unionView}).
 */
public final class ModFileRoots {
    private static final Map<IModFile, Path> ROOTS = Collections.synchronizedMap(new IdentityHashMap<>());

    private ModFileRoots() {}

    /** The root folder of {@code file}'s contents. */
    public static Path of(IModFile file) {
        Path root = ROOTS.get(file);
        if (root != null) return root;
        synchronized (ROOTS) {
            root = ROOTS.get(file);
            if (root != null) return root;
            try {
                root = open(file);
            } catch (IOException e) {
                throw new UncheckedIOException("cannot list the files of " + file.getFileName(), e);
            }
            ROOTS.put(file, root);
            return root;
        }
    }

    private static Path open(IModFile file) throws IOException {
        Path primary = file.getFilePath();
        if (Files.isDirectory(primary)) {
            // a development build is several folders (classes, resources): the one with the mod's metadata holds what is listed by path
            for (Path folder : file.getContents().getContentRoots()) {
                if (Files.exists(folder.resolve("META-INF/neoforge.mods.toml"))) return folder;
            }
            return primary;
        }
        FileSystem joined = TranslatedJars.unionView(primary);
        FileSystem files = joined != null ? joined : FileSystems.newFileSystem(primary, (ClassLoader) null);
        return files.getRootDirectories().iterator().next();
    }
}
