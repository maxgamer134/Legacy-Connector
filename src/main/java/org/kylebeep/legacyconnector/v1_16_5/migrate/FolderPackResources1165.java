package org.kylebeep.legacyconnector.v1_16_5.migrate;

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
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyAbstractPackResources1192;

/**
 * 1.16's {@code FolderPackResources} (forward stage A1, mc-classes.tsv; 1.19.3 renamed it {@code PathPackResources} and changed its constructor): a pack
 * read from a folder. Mods build it for their own pack finders and extend it (reading {@code file}, {@code getRelativePath}, {@code logWarning}); it is
 * a {@link LegacyAbstractPackResources1192}, which answers 1.21.1's pack methods from these. Its 1.18 members are here too ({@code getFile},
 * the depth-limited {@code getResources} and its {@code listResources} walk) and 1.19.2's walk (the location-filtered {@code listResources}): legacy
 * mixins of the class inject into and shadow them, and the
 * 1.19.2 listing goes through the 1.18 one so their changes reach 1.21.1's reads. Pack folders the game finds open as this class when such a mixin
 * applied ({@link LegacyFolderPacks1182}).
 */
public class FolderPackResources1165 extends LegacyAbstractPackResources1192 implements org.kylebeep.legacyconnector.v1_19_2.migrate.PackResources1192.Listing1182 {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector/FolderPack");

    public FolderPackResources1165(File file) {
        super(file);
    }

    /** A pack folder the game found ({@link LegacyFolderPacks1182}). */
    public FolderPackResources1165(net.minecraft.server.packs.PackLocationInfo location, File file) {
        super(location, file);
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

    /** 1.18 {@code getFile(path)}: the pack's file at that path, if it is one (its real path ends with the asked one). */
    private File getFile(String path) {
        if (path.contains("..")) return null;
        try {
            File f = new File(file, path);
            if (f.isFile() && validatePath(f, path)) return f;
        } catch (IOException e) {
            // not a file of the pack
        }
        return null;
    }

    @Override
    protected InputStream getResource(String path) throws IOException {
        File f = getFile(path);
        if (f == null) throw new ResourcePackFileNotFound1165(file, path);
        return new FileInputStream(f);
    }

    @Override
    protected boolean hasResource(String path) {
        return getFile(path) != null;
    }

    /** 1.18 {@code getResources(type, namespace, path, maxDepth, filter)}: the files below a folder, the filter on their names. */
    @Override
    public Collection<Identifier> getResources(PackType type, String namespace, String path, int maxDepth, Predicate<String> filter) {
        File root = new File(file, type.getDirectory());
        List<Identifier> out = new ArrayList<>();
        listResources(new File(new File(root, namespace), path), maxDepth, namespace, out, path + "/", filter);
        return out;
    }

    /** 1.18 {@code listResources(dir, maxDepth, namespace, out, prefix, filter)}: the walk of {@link #getResources(PackType, String, String, int, Predicate)}. */
    private void listResources(File dir, int maxDepth, String namespace, List<Identifier> out, String prefix, Predicate<String> filter) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                if (maxDepth > 0) listResources(f, maxDepth - 1, namespace, out, prefix + f.getName() + "/", filter);
            } else if (!f.getName().endsWith(".mcmeta") && filter.test(f.getName())) {
                Identifier id = Identifier.tryBuild(namespace, prefix + f.getName());
                if (id != null) out.add(id);
                else LOGGER.error("Invalid path in pack: {}:{}, ignoring", namespace, prefix + f.getName());
            }
        }
    }

    /**
     * 1.19.2 {@code listResources(dir, namespace, out, prefix, filter)}: the walk of 1.19.2's listing at any depth, the filter on the location. Legacy
     * mixins of the class shadow it to list another folder the same way (a library adds a pack's overrides folder to the listing).
     */
    private void listResources(File dir, String namespace, List<Identifier> out, String prefix, Predicate<Identifier> filter) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                listResources(f, namespace, out, prefix + f.getName() + "/", filter);
            } else if (!f.getName().endsWith(".mcmeta")) {
                Identifier id = Identifier.tryBuild(namespace, prefix + f.getName());
                if (id == null) LOGGER.warn("Invalid path in pack: {}:{}, ignoring", namespace, prefix + f.getName());
                else if (filter.test(id)) out.add(id);
            }
        }
    }

    /** 1.19.2's listing: the 1.18 one at any depth, filtered by id. */
    @Override
    public Collection<Identifier> getResources(PackType type, String namespace, String path, Predicate<Identifier> filter) {
        List<Identifier> out = new ArrayList<>();
        for (Identifier id : getResources(type, namespace, path, Integer.MAX_VALUE, name -> true)) if (filter.test(id)) out.add(id);
        return out;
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
