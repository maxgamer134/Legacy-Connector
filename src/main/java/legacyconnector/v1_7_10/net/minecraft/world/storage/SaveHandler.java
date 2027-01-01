package legacyconnector.v1_7_10.net.minecraft.world.storage;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** The folder a world is saved in (the save folder, or a dimension's folder inside it), and the players' saved data. */
public class SaveHandler implements ISaveHandler, IPlayerFileData {
    private final File worldDirectory;
    /** Mods read this private field to put files of their own beside the players' ({@code <uuid>.<name>}). */
    private final File playersDirectory;
    private final String name;

    public SaveHandler(File savesDirectory, String name, boolean storePlayerData) {
        this(new File(savesDirectory, name), name);
        new File(worldDirectory, "data").mkdirs(); // and the world's folder with it
        if (storePlayerData) playersDirectory.mkdirs();
        // the original's session.lock is not written: the game holds that file for the world that is open
    }

    /** The layer's own, of a folder that is there; makes nothing. */
    public SaveHandler(File worldDirectory, String name) {
        this.worldDirectory = worldDirectory;
        this.playersDirectory = new File(worldDirectory, "playerdata");
        this.name = name;
    }

    @Override
    public void checkSessionLock() {
    }

    /**
     * What is in the folder's level.dat, or else in level.dat_old; null when neither can be read. Always an info of its own: changing it changes no world.
     * For the folder of the running world it is made of the world as it is now, not as it was last saved.
     */
    @Override
    public WorldInfo loadWorldInfo() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null && worldDirectory.toPath().toAbsolutePath().normalize()
                .equals(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize())) {
            var overworld = legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.getWorld(0);
            if (overworld != null) return new WorldInfo(overworld.getWorldInfo().getNBTTagCompound());
        }
        for (String file : new String[] {"level.dat", "level.dat_old"}) {
            File level = new File(worldDirectory, file);
            if (!level.exists()) continue;
            try {
                CompoundTag data = net.minecraft.nbt.NbtIo.readCompressed(level.toPath(), net.minecraft.nbt.NbtAccounter.unlimitedHeap()).getCompound("Data");
                CompoundTag generation = data.getCompound("WorldGenSettings"); // where the seed and the structures switch went after 1.7.10
                if (!data.contains("RandomSeed") && generation.contains("seed")) data.putLong("RandomSeed", generation.getLong("seed"));
                if (!data.contains("MapFeatures") && generation.contains("generate_features")) data.putBoolean("MapFeatures", generation.getBoolean("generate_features"));
                return new WorldInfo(new NBTTagCompound(data));
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SaveHandler").warn("Could not read {}", level.getName(), e);
            }
        }
        return null;
    }

    @Override
    public void flush() {
    }

    @Override
    public File getWorldDirectory() {
        return worldDirectory;
    }

    @Override
    public File getMapFileFromName(String mapName) {
        File data = new File(worldDirectory, "data");
        data.mkdirs();
        return org.kylebeep.legacyconnector.core.SafePaths.insideOrFlat(data, mapName + ".dat");
    }

    @Override
    public String getWorldDirectoryName() {
        return name;
    }

    @Override
    public IPlayerFileData getSaveHandler() {
        return this;
    }

    /** The server's player data folder (shared by all dimensions), or {@code playerdata} in this folder without a server. */
    private File mcc$playerDir() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        File dir = server != null ? server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).toFile()
                : playersDirectory;
        dir.mkdirs();
        return dir;
    }

    /** Saves the player as the server does ({@code <uuid>.dat}, the previous file kept as {@code .dat_old}). */
    @Override
    public void writePlayerData(EntityPlayer player) {
        if (player == null || !(player.mcc$entity instanceof Player modern)) return;
        try {
            File dir = mcc$playerDir();
            CompoundTag tag = modern.saveWithoutId(new CompoundTag());
            Path tmp = Files.createTempFile(dir.toPath(), modern.getStringUUID() + "-", ".dat");
            net.minecraft.nbt.NbtIo.writeCompressed(tag, tmp);
            net.minecraft.Util.safeReplaceFile(dir.toPath().resolve(modern.getStringUUID() + ".dat"), tmp,
                    dir.toPath().resolve(modern.getStringUUID() + ".dat_old"));
            net.neoforged.neoforge.event.EventHooks.firePlayerSavingEvent(modern, dir, modern.getStringUUID());
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/SaveHandler").warn("Failed to save player data for {}", modern.getName().getString());
        }
    }

    /**
     * Loads the player's saved data into it (mods read offline players' inventories through a fake player this way) and
     * returns the data; null if the player was never saved.
     */
    @Override
    public NBTTagCompound readPlayerData(EntityPlayer player) {
        if (player == null || !(player.mcc$entity instanceof Player modern)) return null;
        File dir = mcc$playerDir();
        for (String suffix : new String[] {".dat", ".dat_old"}) {
            File file = new File(dir, modern.getStringUUID() + suffix);
            if (!file.isFile()) continue;
            try {
                CompoundTag tag = net.minecraft.nbt.NbtIo.readCompressed(file.toPath(), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
                if (server != null) {
                    CompoundTag saved = tag;
                    tag = org.kylebeep.legacyconnector.core.flatten.FixerGuard.run("saved player data", () -> net.minecraft.util.datafix.DataFixTypes.PLAYER
                            .updateToCurrentVersion(server.getFixerUpper(), saved, net.minecraft.nbt.NbtUtils.getDataVersion(saved, -1)), () -> saved);
                }
                modern.load(tag);
                net.neoforged.neoforge.event.EventHooks.firePlayerLoadingEvent(modern, dir, modern.getStringUUID());
                return new NBTTagCompound(org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTags1710.give(tag));
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/SaveHandler").warn("Failed to load player data for {}", modern.getName().getString());
            }
        }
        org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.loadFromFile(modern, dir, modern.getStringUUID()); // also for one without a file
        return null;
    }

    /** The UUIDs of every player saved in this world. */
    @Override
    public String[] getAvailablePlayerDat() {
        String[] files = mcc$playerDir().list((d, n) -> n.endsWith(".dat"));
        if (files == null) return new String[0];
        for (int i = 0; i < files.length; i++) files[i] = files[i].substring(0, files[i].length() - 4);
        return files;
    }

    private static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger();
}
