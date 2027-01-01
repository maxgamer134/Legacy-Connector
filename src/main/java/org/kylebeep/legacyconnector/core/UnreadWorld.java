package org.kylebeep.legacyconnector.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The game writes {@code level.dat} anew from what it knows of the world. "Optimize World" does so without opening the world: nothing asked about its missing
 * names, applied its aliases or read what its mods keep there. Such a write takes everything the game does not know from the file as it is. With the names and
 * aliases of this start instead, content renamed or gone since would never be asked about again.
 */
public final class UnreadWorld {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/UnreadWorld");
    /** The world the parts of the layer have read last, or a new one. */
    private static Path read;
    /** The world being written by this thread when none of them has read it. */
    private static final ThreadLocal<Path> UNREAD = new ThreadLocal<>();

    private UnreadWorld() {}

    /** After every other part has read the world. */
    public static synchronized void onLevelRead(Path world) {
        read = normal(world);
    }

    static synchronized void forget() {
        read = null;
    }

    /** "Optimize World" begins: a world that was read before and not started counts for nothing. */
    public static void optimizing() {
        closed();
    }

    /** What was read of a world that is not opened. */
    private static void closed() {
        WorldQuestion.closed(); // forgets the world here too
        UnitWorlds.onServerStopped();
        AbsentBlocks.onServerStopped();
    }

    /** The game is about to make the file of a world. */
    public static void writing(Path world) {
        var server = ServerLifecycleHooks.getCurrentServer();
        writing(world, server == null ? null : server.getWorldPath(LevelResource.ROOT));
    }

    /** {@code running}: the world of the running server, or null. */
    static synchronized void writing(Path world, Path running) {
        UNREAD.remove();
        Path now = normal(world);
        if (running != null && now.equals(normal(running))) return;
        boolean there = Files.exists(now.resolve("level.dat")) || Files.exists(now.resolve("level.dat_old"));
        if (there) {
            if (!now.equals(read)) UNREAD.set(now);
        } else if (running == null) {
            // a new world, maybe under the name of one that was read and deleted: nothing of an earlier one belongs into it
            closed();
            read = now;
        }
    }

    /** {@code root}: the new file, before the layer adds anything. Whether it has now what the old one had, so that nothing is to be added. */
    public static boolean keep(CompoundTag root) {
        Path world = UNREAD.get();
        UNREAD.remove();
        if (world == null) return false;
        CompoundTag file = file(world);
        if (file == null) return false;
        keep(root, file);
        LOG.info("{} is written without having been opened: what mods and this layer keep in its level.dat stays as it was", world.getFileName());
        return true;
    }

    /** As the game: the older file when the newer one cannot be read. */
    private static CompoundTag file(Path world) {
        for (String name : new String[] {"level.dat", "level.dat_old"}) {
            Path file = world.resolve(name);
            if (!Files.isRegularFile(file)) continue;
            try {
                return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            } catch (IOException | RuntimeException e) {
                LOG.error("What mods and this layer keep in {} cannot be read", file, e);
            }
        }
        return null;
    }

    static void keep(CompoundTag root, CompoundTag file) {
        // the loader's list says which mods last had the world open: not those of now
        for (String key : List.copyOf(root.getAllKeys())) if (ofLayer(key)) root.remove(key);
        for (String key : file.getAllKeys()) if (ofLayer(key) || !root.contains(key)) root.put(key, file.get(key));
        // game rules of mods and 1.12.2's dimension tags of a world last saved by the old version are inside the game's own part (WorldNotes)
        CompoundTag data = root.getCompound("Data"), before = file.getCompound("Data");
        for (String kind : new String[] {WorldNotes.RULES, WorldNotes.DIMENSIONS}) {
            if (!before.contains(kind, Tag.TAG_COMPOUND)) continue;
            if (!data.contains(kind, Tag.TAG_COMPOUND)) data.put(kind, new CompoundTag());
            CompoundTag into = data.getCompound(kind), from = before.getCompound(kind);
            for (String key : from.getAllKeys()) if (!into.contains(key)) into.put(key, from.get(key));
        }
    }

    private static boolean ofLayer(String key) {
        return key.equals("fml") || key.startsWith("legacyconnector");
    }

    private static Path normal(Path world) {
        return world.toAbsolutePath().normalize();
    }
}
