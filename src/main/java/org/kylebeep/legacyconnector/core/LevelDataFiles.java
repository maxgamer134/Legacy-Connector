package org.kylebeep.legacyconnector.core;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;

/** The level.dat of a world folder, as a legacy save handler reads and writes it. The running world's own is the game's to write. */
public final class LevelDataFiles {
    private LevelDataFiles() {}

    /** The {@code Data} compound of level.dat, or else of level.dat_old; null when neither can be read. */
    public static CompoundTag read(File folder) {
        for (String file : new String[] {"level.dat", "level.dat_old"}) {
            File level = new File(folder, file);
            if (!level.exists()) continue;
            try {
                CompoundTag data = NbtIo.readCompressed(level.toPath(), NbtAccounter.unlimitedHeap()).getCompound("Data");
                CompoundTag generation = data.getCompound("WorldGenSettings"); // where the seed and the structures switch went in 1.16
                if (!data.contains("RandomSeed") && generation.contains("seed")) data.putLong("RandomSeed", generation.getLong("seed"));
                if (!data.contains("MapFeatures") && generation.contains("generate_features")) data.putBoolean("MapFeatures", generation.getBoolean("generate_features"));
                return data;
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/LevelData").warn("Could not read {}", level.getName(), e);
            }
        }
        return null;
    }

    public static boolean isRunningWorld(File folder) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null && folder.toPath().toAbsolutePath().normalize()
                .equals(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize());
    }

    /**
     * Writes the level data into the folder's level.dat, the file that was there kept as level.dat_old. What the folder
     * held under keys the new data does not name stays, and a newer data version is not lowered: a folder may be a copy of a
     * modern world. Nothing is written for the running world. Returns whether a file was written.
     */
    public static boolean write(File folder, CompoundTag data) {
        if (folder == null || data == null || isRunningWorld(folder)) return false;
        CompoundTag merged = read(folder);
        CompoundTag added = data.copy();
        if (merged == null) {
            merged = added;
        } else {
            if (merged.getInt("DataVersion") > added.getInt("DataVersion")) {
                added.remove("DataVersion");
                added.remove("Version");
            }
            for (String key : added.getAllKeys()) merged.put(key, added.get(key));
        }
        CompoundTag root = new CompoundTag();
        root.put("Data", merged);
        try {
            Path dir = Files.createDirectories(folder.toPath());
            Path fresh = Files.createTempFile(dir, "level", ".dat");
            NbtIo.writeCompressed(root, fresh);
            net.minecraft.Util.safeReplaceFile(dir.resolve("level.dat"), fresh, dir.resolve("level.dat_old"));
            return true;
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/LevelData").warn("Could not write level.dat of {}", folder.getName(), e);
            return false;
        }
    }
}
