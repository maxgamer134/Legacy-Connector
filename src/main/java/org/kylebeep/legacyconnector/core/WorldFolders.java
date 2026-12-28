package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Renaming and deleting a saved world, as the legacy games' {@code SaveFormatOld} did for a mod's world menu. */
public final class WorldFolders {
    private WorldFolders() {}

    /** Writes the shown name into the world's {@code level.dat}; the folder keeps its name. */
    public static void rename(File saves, String folder, String shown) {
        try {
            Path level = new File(new File(saves, folder), "level.dat").toPath();
            if (!Files.exists(level)) return;
            CompoundTag root = NbtIo.readCompressed(level, NbtAccounter.unlimitedHeap());
            if (!org.kylebeep.legacyconnector.core.OldNbt.contains(root, "Data", net.minecraft.nbt.Tag.TAG_COMPOUND)) return;
            root.getCompoundOrEmpty("Data").putString("LevelName", shown);
            NbtIo.writeCompressed(root, level);
        } catch (IOException | RuntimeException e) {
            // the name stays
        }
    }

    /**
     * Deletes a world folder; true when it is gone (or never was). Only a folder directly in the saves folder, and never the world the server is running:
     * its files are open.
     */
    public static boolean delete(File saves, String folder) {
        var server = ServerLifecycleHooks.getCurrentServer();
        return delete(saves, folder, server == null ? null : server.getWorldPath(LevelResource.ROOT));
    }

    static boolean delete(File saves, String folder, Path running) {
        Path world;
        try {
            Path root = saves.toPath().toAbsolutePath().normalize();
            world = new File(root.toFile(), folder).toPath().normalize();
            if (!root.equals(world.getParent())) return false;
            if (!Files.exists(world)) return true;
            // the same folder may have several names ("World", "world.")
            if (running != null && (running.toAbsolutePath().normalize().equals(world) || Files.exists(running) && Files.isSameFile(running, world))) return false;
        } catch (IOException | RuntimeException e) {
            return false; // no name of a folder
        }
        try (var files = Files.walk(world)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }
}
