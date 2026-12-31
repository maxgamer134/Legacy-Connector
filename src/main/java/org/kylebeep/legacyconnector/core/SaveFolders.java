package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The folder the old API names for a mod's dimension: below the world's folder, as the mod's provider says ({@code getSaveFolder}, {@code DIM7}). Mods
 * keep files of their own there. The game's own files (chunks, entities, saved data) are not here: they stay in {@code dimensions/<mod>/<name>}, and this
 * class never moves or deletes any.
 *
 * <p>A dimension whose storage already has files keeps that folder as the answer for good: a mod may have written there before. So the old folder is only
 * answered for a dimension that is new, and a small file in it says so and names the dimension; through that file, code that looks for chunks in the old
 * folder is led to where they are ({@link #storageOf}).</p>
 */
public final class SaveFolders {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    static final String MARK = "legacyconnector-dimension.txt";
    /**
     * Folders of the world itself: no mod dimension's, whatever a mod says. The Nether's among them: a provider that extends the Nether's class has the
     * Nether's id and so names its folder, and a mod that then deletes the Nether by its folder must not meet the other dimension.
     */
    private static final Set<String> THE_WORLDS = Set.of("region", "entities", "poi", "data", "playerdata", "players", "stats", "advancements", "datapacks",
            "dimensions", "generated", "dim-1", "dim1");

    private record Asked(Path root, ResourceKey<Level> dimension, String folder) {}

    /** Decided once per opened world: mods ask for every chunk. */
    private static final Map<Asked, Path> ANSWERS = new ConcurrentHashMap<>();

    static {
        WorldStateReset.onServerStopped(ANSWERS::clear);
    }

    private SaveFolders() {}

    /** The folder of {@code dimension} for legacy code: {@code root/folder}, or {@code storage}, the game's own, where that must stay the answer. */
    public static Path of(ResourceKey<Level> dimension, Path root, String folder, Path storage) {
        if (folder == null || folder.isBlank() || dimension == Level.OVERWORLD || dimension == Level.NETHER || dimension == Level.END) return storage;
        return ANSWERS.computeIfAbsent(new Asked(root, dimension, folder), k -> decide(dimension, root, folder, storage));
    }

    private static Path decide(ResourceKey<Level> dimension, Path root, String folder, Path storage) {
        try {
            Path world = root.toAbsolutePath().normalize(), own = storage.toAbsolutePath().normalize();
            Path old = world.resolve(folder).normalize();
            if (!old.startsWith(world) || old.equals(world) || old.equals(own) || THE_WORLDS.contains(world.relativize(old).getName(0).toString().toLowerCase(java.util.Locale.ROOT))) return storage;
            Path marked = marked(old, world);
            if (marked != null && !marked.equals(own)) return storage; // another dimension's: two mods with one folder
            // the storage remembers it as well: a mod may empty its folder, our file with it, and go on writing there
            Path remembered = own.resolve(MARK);
            boolean before = marked != null || Files.isRegularFile(remembered) && Files.readAllLines(remembered, StandardCharsets.UTF_8).contains(folder);
            if (before && Files.isRegularFile(old.resolve(MARK)) && Files.isRegularFile(remembered)) return old;
            if (!before && (hasFiles(own) || hasFiles(old.resolve("region")))) return storage;
            Files.createDirectories(old);
            Files.createDirectories(own);
            Files.writeString(remembered, folder + "\nThe folder of the world where mods keep files for this dimension.\n", StandardCharsets.UTF_8);
            Files.writeString(old.resolve(MARK), dimension.location() + "\n"
                    + "Files of mods for this dimension are kept in this folder. Its chunks are in " + world.relativize(own).toString().replace('\\', '/') + ".\n",
                    StandardCharsets.UTF_8);
            return old;
        } catch (IOException | RuntimeException e) {
            LOG.warn("The folder {} of dimension {} cannot be used; mods get {}", folder, dimension.location(), storage, e);
            return storage;
        }
    }

    private static boolean hasFiles(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return false;
        try (Stream<Path> all = Files.walk(dir)) {
            return all.anyMatch(Files::isRegularFile);
        } catch (java.io.UncheckedIOException e) {
            throw e.getCause();
        }
    }

    /** The storage of the dimension whose mark lies in {@code old}, or null when there is none. */
    private static Path marked(Path old, Path root) {
        var key = markedKey(old);
        return key == null ? null : DimensionType.getStorageFolder(key, root).toAbsolutePath().normalize();
    }

    /** The dimension {@link #storageOfPart} is led to: that of the mark in {@code dir} or in the folder around it. */
    static ResourceKey<Level> markedPart(File dir) {
        var key = markedKey(dir.toPath());
        return key != null || !DimensionFolders.CHUNK_FOLDERS.contains(dir.getName()) ? key : markedKey(dir.getAbsoluteFile().getParentFile().toPath());
    }

    private static ResourceKey<Level> markedKey(Path old) {
        Path mark = old.resolve(MARK);
        if (!Files.isRegularFile(mark)) return null;
        try {
            var lines = Files.readAllLines(mark, StandardCharsets.UTF_8);
            ResourceLocation id = lines.isEmpty() ? null : ResourceLocation.tryParse(lines.get(0).strip());
            return id == null ? null : ResourceKey.create(Registries.DIMENSION, id);
        } catch (IOException e) {
            LOG.warn("{} cannot be read", mark, e);
            return null;
        }
    }

    /** Where the chunks of a dimension's folder are: the game's storage for one that {@link #of} answered, any other folder itself. */
    public static File storageOf(File folder) {
        if (folder == null || !new File(folder, MARK).isFile()) return folder;
        Path root = LiveRegions.world.get();
        if (root == null) return folder;
        root = root.toAbsolutePath().normalize();
        Path old = folder.toPath().toAbsolutePath().normalize();
        if (!old.startsWith(root) || old.equals(root)) return folder; // a copy of a world, a backup
        Path storage = marked(old, root);
        return storage == null ? folder : storage.toFile();
    }

    /** {@link #storageOf} for the folder itself or one of those the game keeps in a dimension's ({@code region}, {@code entities}, {@code poi}). */
    static File storageOfPart(File dir) {
        if (dir == null) return null;
        File whole = storageOf(dir);
        if (!whole.equals(dir) || !DimensionFolders.CHUNK_FOLDERS.contains(dir.getName())) return whole;
        File parent = dir.getAbsoluteFile().getParentFile(), storage = storageOf(parent);
        return storage == null || storage.equals(parent) ? dir : new File(storage, dir.getName());
    }

    /** {@link #storageOf} for a region file. */
    public static File regionFile(File file) {
        File region = file == null ? null : file.getParentFile();
        if (region == null || !region.getName().equals("region")) return file;
        File storage = storageOfPart(region);
        return storage.equals(region) ? file : new File(storage, file.getName());
    }

    /** After a mod deleted a dimension: the next question decides anew. */
    static void forget() {
        ANSWERS.clear();
    }
}
