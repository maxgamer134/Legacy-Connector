package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.end.EndDragonFight;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stands in for {@code FileUtils} where a legacy mod empties or deletes a folder. Any folder but a dimension's saved chunks is deleted as
 * always. A dimension's goes in one step (it is moved aside, then deleted), so it is either all gone or, with an {@link IOException}, all
 * there; and only when nobody can be using it: the level is closed, with nobody inside. The Nether's and the End's go only after a mod had
 * the dimension unloaded in this session ({@code DimensionManager.unloadWorld}, setting {@code legacy.unloadGameDimensions}); a mod still
 * waiting to delete them when the player opens another world does not get that one's. Where mods know a dimension by the old folder
 * ({@link SaveFolders}), its chunks go with what the mods kept in there.
 */
public final class DimensionFolders {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    static final String ASIDE = "legacyconnector-deleted-";
    static final Set<String> CHUNK_FOLDERS = Set.of("region", "entities", "poi");

    private DimensionFolders() {}

    /** The running server; null also before there is a game: a coremod may empty a folder of its own while the class loaders are built. */
    private static net.minecraft.server.MinecraftServer server() {
        try {
            return ServerLifecycleHooks.getCurrentServer();
        } catch (NoClassDefFoundError noGameYet) {
            return null;
        }
    }

    public static void cleanDirectory(File dir) throws IOException {
        var server = server();
        File chunks = SaveFolders.storageOfPart(dir);
        var key = server == null ? null : dimensionOf(server, chunks, dir);
        if (key == null) {
            FileUtils.cleanDirectory(dir);
            return;
        }
        discard(server, key, chunks);
        if (!chunks.equals(dir) && dir.isDirectory()) FileUtils.cleanDirectory(dir);
        Files.createDirectories(dir.toPath());
    }

    public static void deleteDirectory(File dir) throws IOException {
        var server = server();
        File chunks = SaveFolders.storageOfPart(dir);
        var key = server == null ? null : dimensionOf(server, chunks, dir);
        if (key != null) discard(server, key, chunks);
        if (key == null || !chunks.equals(dir) && dir.isDirectory()) FileUtils.deleteDirectory(dir);
    }

    public static void forceDelete(File file) throws IOException {
        var server = server();
        File chunks = SaveFolders.storageOfPart(file);
        var key = server == null ? null : dimensionOf(server, chunks, file);
        if (key != null) discard(server, key, chunks);
        if (key == null || !chunks.equals(file) && file.exists()) FileUtils.forceDelete(file);
    }

    public static boolean deleteQuietly(File file) {
        var server = server();
        File chunks = SaveFolders.storageOfPart(file);
        var key = server == null || file == null ? null : dimensionOf(server, chunks, file);
        if (key == null) return FileUtils.deleteQuietly(file);
        try {
            discard(server, key, chunks);
            return chunks.equals(file) || !file.exists() || FileUtils.deleteQuietly(file);
        } catch (IOException e) {
            LOG.warn("{}", e.getMessage());
            return false;
        }
    }

    /**
     * The dimension whose folder, or whose folder of chunks, entities or points of interest, {@code dir} is; null for any other place, also for
     * the dimensions that never unload: a mod deletes those as it did before. {@code asked}: the folder the mod named. A closed dimension is in no list of
     * the server's; it is known by the mark in its old folder.
     */
    private static ResourceKey<Level> dimensionOf(MinecraftServer server, File dir, File asked) {
        if (!dir.isDirectory()) return null;
        Path root = server.getWorldPath(LevelResource.ROOT);
        Set<ResourceKey<Level>> keys = new java.util.LinkedHashSet<>(java.util.List.of(Level.END, Level.NETHER)); // these also while they are closed
        for (var key : server.forgeGetWorldMap().keySet()) if (LevelUnloads.madeByLayer(key)) keys.add(key);
        for (var key : keys) {
            if (key != Level.OVERWORLD && names(DimensionType.getStorageFolder(key, root), dir)) return key;
        }
        var marked = dir.equals(asked) ? null : SaveFolders.markedPart(asked);
        return marked == null || server.forgeGetWorldMap().containsKey(marked) ? null : marked;
    }

    static boolean names(Path folder, File dir) {
        try {
            Path real = dir.getCanonicalFile().toPath();
            Path own = folder.toFile().getCanonicalFile().toPath();
            return real.equals(own) || own.equals(real.getParent()) && CHUNK_FOLDERS.contains(real.getFileName().toString());
        } catch (IOException e) {
            return false;
        }
    }

    private static void discard(MinecraftServer server, ResourceKey<Level> key, File dir) throws IOException {
        String what = "The saved chunks of " + key.location() + " are not deleted: ";
        if (!server.isSameThread()) throw new IOException(what + "not on the server's thread");
        if (key == Level.END || key == Level.NETHER) {
            if (!LegacyConfig.unloadGameDimensions()) throw new IOException(what + "legacy.unloadGameDimensions is off");
            if (!LevelUnloads.wasUnloaded(key)) throw new IOException(what + "no mod had the dimension unloaded in this session");
        }
        var open = server.forgeGetWorldMap().get(key);
        if (open != null && LevelUnloads.unload(open, true) != LevelUnloads.Result.UNLOADED) throw new IOException(what + "the dimension is in use");
        boolean whole = !CHUNK_FOLDERS.contains(dir.getName());
        moveAside(server.getWorldPath(LevelResource.ROOT), dir.toPath());
        SaveFolders.forget();
        if (key == Level.END && whole) freshDragonFight(server);
        LOG.info("The saved chunks of {} were deleted by a legacy mod ({})", key.location(), dir.getName());
        sweep(server);
    }

    /** One rename: it takes the folder with everything in it, or fails and leaves everything where it is. */
    static void moveAside(Path root, Path dir) throws IOException {
        Path aside;
        int n = 0;
        do {
            aside = root.resolve(ASIDE + dir.getFileName() + "-" + n++);
        } while (Files.exists(aside));
        Files.move(dir, aside, StandardCopyOption.ATOMIC_MOVE);
    }

    /** The game keeps the dragon fight in the world's own file, where 1.7.10 had it only as the dragon in the End's chunks. */
    private static void freshDragonFight(MinecraftServer server) {
        server.getWorldData().setEndDragonFightData(EndDragonFight.Data.DEFAULT);
        try {
            ((LevelStorageSource.LevelStorageAccess) RuntimeLevels.field(server, "storageSource"))
                    .saveDataTag(server.registryAccess(), server.getWorldData(), server.getPlayerList().getSingleplayerData());
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOG.error("The new dragon fight is not saved yet; the next save of the world does it", e);
        }
    }

    /** Deletes what was moved aside; what is left of it (a crash in between) goes at the next start. */
    static void sweep(MinecraftServer server) {
        sweep(server.getWorldPath(LevelResource.ROOT));
    }

    static void sweep(Path root) {
        try (Stream<Path> in = Files.list(root)) {
            for (Path p : in.filter(p -> p.getFileName().toString().startsWith(ASIDE)).toList()) {
                if (!FileUtils.deleteQuietly(p.toFile())) LOG.warn("{} could not be deleted yet", p.getFileName());
            }
        } catch (IOException e) {
            LOG.debug("The world's folder could not be read", e);
        }
    }
}
