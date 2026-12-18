package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.LegacyAbstractPackResources1192;

/**
 * 1.16's {@code FolderPackResources} (forward stage A1, mc-classes.tsv; 1.19.3 renamed it {@code PathPackResources} and changed its constructor): a pack
 * read from a folder. Mods build it for their own pack finders and extend it (reading {@code file}, {@code getRelativePath}, {@code logWarning}); it is
 * a {@link LegacyAbstractPackResources1192}, which answers 1.21.1's pack methods from these.
 */
public class FolderPackResources1165 extends LegacyAbstractPackResources1192 {
    public FolderPackResources1165(File file) {
        super(file);
    }

    /** 1.16's {@code getRelativePath(base, file)}: the path of a file below a folder, with forward slashes. */
    public static String getRelativePath(File base, File file) {
        return base.toURI().relativize(file.toURI()).getPath();
    }

    /** 1.16's {@code validatePath(file, path)}: the file's real path ends with the asked path (case-exact on case-insensitive file systems). */
    public static boolean validatePath(File file, String path) throws IOException {
        String real = file.getCanonicalPath();
        if (File.separatorChar == '/') return real.endsWith(path);
        return real.replace(File.separatorChar, '/').endsWith(path);
    }

    private File child(String path) {
        if (path.contains("..")) return null;
        File f = new File(file, path);
        return f.isFile() ? f : null;
    }

    @Override
    protected InputStream getResource(String path) throws IOException {
        File f = child(path);
        if (f == null) throw new java.io.FileNotFoundException(path + " in " + file);
        return new FileInputStream(f);
    }

    @Override
    protected boolean hasResource(String path) {
        return child(path) != null;
    }

    @Override
    public Collection<ResourceLocation> getResources(PackType type, String namespace, String path, Predicate<ResourceLocation> filter) {
        File root = new File(file, type.getDirectory() + "/" + namespace);
        List<ResourceLocation> out = new ArrayList<>();
        list(root, new File(root, path), namespace, filter, out);
        return out;
    }

    private static void list(File root, File dir, String namespace, Predicate<ResourceLocation> filter, List<ResourceLocation> out) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                list(root, f, namespace, filter, out);
            } else if (!f.getName().endsWith(".mcmeta")) {
                ResourceLocation id = ResourceLocation.tryBuild(namespace, getRelativePath(root, f));
                if (id != null && filter.test(id)) out.add(id);
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        Set<String> out = new HashSet<>();
        File[] dirs = new File(file, type.getDirectory()).listFiles(File::isDirectory);
        if (dirs == null) return out;
        for (File d : dirs) {
            String name = getRelativePath(new File(file, type.getDirectory()), d);
            if (name.endsWith("/")) name = name.substring(0, name.length() - 1);
            if (name.equals(name.toLowerCase(java.util.Locale.ROOT))) out.add(name);
            else logWarning(name);
        }
        return out;
    }

    @Override
    public void close() {
    }
}
