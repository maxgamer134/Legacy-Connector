package org.kylebeep.legacyconnector.v1_16_5.client;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;

import net.minecraft.client.resources.IndexedAssetSource;
import net.minecraft.resources.Identifier;

/**
 * 1.16's {@code AssetIndex} (MCP {@code ResourceIndex}; forward stage A1, mc-classes.tsv): the launcher's asset objects by name. 1.21.1 dropped the
 * class: the game reads the same index as a link file system ({@link IndexedAssetSource#createIndexFs}), whose entries are named as 1.16's were
 * ({@code namespace/path}, root files at the top) and lead to the object files. This answers 1.16's lookups from that file system: a file of the index
 * or null when the index has none, as 1.16 did.
 */
public class AssetIndex1165 {
    /** The index as a link file system; null for an empty index. */
    private final Path root;

    /** 1.16's empty index (the development index subclassed it). */
    protected AssetIndex1165() {
        this((Path) null);
    }

    /** The index {@code index} of the launcher's asset folder {@code assetsDirectory} ({@code indexes/<index>.json}). */
    public AssetIndex1165(File assetsDirectory, String index) {
        this(open(assetsDirectory, index));
    }

    AssetIndex1165(Path root) {
        this.root = root;
    }

    private static Path open(File assetsDirectory, String index) {
        if (assetsDirectory == null || index == null) return null;
        try {
            return IndexedAssetSource.createIndexFs(assetsDirectory.toPath(), index);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The object file of {@code location}, or null when the index has none. */
    public File getFile(Identifier location) {
        return location == null ? null : file(location.getNamespace() + "/" + location.getPath());
    }

    /** The object file of a root entry ({@code pack.mcmeta}), or null when the index has none. */
    public File getRootFile(String name) {
        return name == null ? null : file(name);
    }

    /**
     * 1.16's listing: the index's resources of {@code namespace} under {@code path/} whose path passes {@code filter}, metadata files left out
     * ({@code maxDepth} was not applied by 1.16 either).
     */
    public Collection<Identifier> getFiles(String path, String namespace, int maxDepth, Predicate<String> filter) {
        List<Identifier> out = new ArrayList<>();
        if (root == null || namespace == null || path == null) return out;
        Path base = root.resolve(namespace);
        if (!Files.isDirectory(base)) return out;
        try (Stream<Path> files = Files.walk(base)) {
            files.filter(Files::isRegularFile).forEach(p -> {
                String name = base.relativize(p).toString().replace('\\', '/');
                if (name.endsWith(".mcmeta") || !name.startsWith(path + "/") || !filter.test(name)) return;
                Identifier location = Identifier.tryBuild(namespace, name);
                if (location != null) out.add(location);
            });
        } catch (IOException | RuntimeException e) {
            // an unreadable index lists nothing, as an absent one
        }
        return out;
    }

    private File file(String name) {
        if (root == null) return null;
        try {
            Path path = root.resolve(name);
            return Files.isRegularFile(path) ? path.toFile() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
