package legacyconnector.v1_12_2.net.minecraft.world.storage;

import java.io.File;

/**
 * The save folder of a world. The modern server owns the running world's level.dat and session lock; a handler a mod made for another folder reads and writes that folder's level.dat;
 * mods use the handler for their own files under the world folder ({@code getWorldDirectory}, {@code data/<name>.dat}).
 */
public class SaveHandler implements ISaveHandler, IPlayerFileData {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    private final File worldDirectory;
    private final File mapDataDir;
    private final String saveDirectoryName;
    private net.minecraft.world.level.Level level;

    public SaveHandler(File savesDirectory, String directoryName, boolean playersDirectoryIn, legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer dataFixer) {
        this(new File(savesDirectory, directoryName), directoryName, null);
        mapDataDir.mkdirs(); // and the world's folder with it
        if (playersDirectoryIn) new File(worldDirectory, "playerdata").mkdirs();
        // the original's session.lock is not written: the game holds that file for the world that is open
    }

    private SaveHandler(File worldDirectory, String name, net.minecraft.world.level.Level level) {
        this.worldDirectory = worldDirectory;
        this.saveDirectoryName = name;
        this.mapDataDir = new File(worldDirectory, "data");
        this.level = level;
    }

    /** The handler of a modern level (its world folder; the client gets the working directory). */
    public static SaveHandler mcc$of(net.minecraft.world.level.Level level) {
        File dir = level instanceof net.minecraft.server.level.ServerLevel s
                ? s.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toFile() : new File(".");
        try {
            dir = dir.getCanonicalFile();
        } catch (java.io.IOException e) {
            dir = dir.getAbsoluteFile();
        }
        if (!(level instanceof net.minecraft.server.level.ServerLevel) || dir.getParentFile() == null) return new SaveHandler(dir, dir.getName(), level);
        // the game's own kind of handler: mods cast to it to find a dimension's folder
        SaveHandler handler = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.AnvilSaveHandler(dir.getParentFile(), dir.getName(), true, null);
        handler.level = level;
        return handler;
    }

    @Override
    public WorldInfo loadWorldInfo() {
        if (level != null) return WorldInfo.mcc$of(level);
        var data = org.kylebeep.legacyconnector.core.LevelDataFiles.read(worldDirectory);
        return data == null ? null : WorldInfo.mcc$ofHostSave(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(data));
    }

    @Override
    public void checkSessionLock() {
    }

    @Override
    public void saveWorldInfoWithPlayer(WorldInfo info, legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound player) {
        // a level's own handler writes nothing: the game saves that world
        if (level == null && info != null) org.kylebeep.legacyconnector.core.LevelDataFiles.write(worldDirectory, info.cloneNBTCompound(player).mcc$modern());
    }

    @Override
    public void saveWorldInfo(WorldInfo info) {
        saveWorldInfoWithPlayer(info, null);
    }

    @Override
    public void flush() {
    }

    @Override
    public File getWorldDirectory() {
        return worldDirectory;
    }

    @Override
    public File getMapFileFromName(String name) {
        return org.kylebeep.legacyconnector.core.SafePaths.insideOrFlat(mapDataDir, name + ".dat");
    }

    private static final java.util.Map<String, legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager> TEMPLATES =
            new java.util.concurrent.ConcurrentHashMap<>();

    static {
        // 1.12's handler made its manager for the world it opened: a later world under the same folder name must not be served this one's templates
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(TEMPLATES::clear);
    }

    /** One template manager per world folder (templates are cached in it). */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager getStructureTemplateManager() {
        String dir = new File(worldDirectory, "structures").getPath();
        return TEMPLATES.computeIfAbsent(dir, d -> new legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template.TemplateManager(d, null));
    }

    public String getWorldDirectoryName() {
        return saveDirectoryName;
    }

    // ------------------------------------------------------------------ player data (the modern server's player storage)

    @Override
    public IPlayerFileData getPlayerNBTManager() {
        return this;
    }

    private static net.minecraft.world.level.storage.PlayerDataStorage mcc$playerStorage() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        try {
            var f = net.minecraft.server.MinecraftServer.class.getDeclaredField("playerDataStorage");
            f.setAccessible(true);
            return (net.minecraft.world.level.storage.PlayerDataStorage) f.get(server);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    @Override
    public void writePlayerData(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        mcc$write(player);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound readPlayerData(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        return mcc$read(player);
    }

    /** Writes the file, then posts {@code PlayerEvent.SaveToFile}, as the server does for its players. */
    static void mcc$write(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        var storage = mcc$playerStorage();
        if (storage != null && player != null && player.mcc$modern() instanceof net.minecraft.world.entity.player.Player p) storage.save(p);
    }

    /** Reads the file into the player, then posts {@code PlayerEvent.LoadFromFile}, also for one who has no file (the storage's own load does both). */
    static legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound mcc$read(legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
        var storage = mcc$playerStorage();
        if (storage == null || player == null || !(player.mcc$modern() instanceof net.minecraft.world.entity.player.Player p)) return null;
        return storage.load(p).map(org.kylebeep.legacyconnector.v1_12_2.bridge.PlayerTags1122::give).map(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound::new).orElse(null);
    }

    @Override
    public String[] getAvailablePlayerDat() {
        var storage = mcc$playerStorage();
        File dir = storage == null ? new File(worldDirectory, "playerdata") : storage.getPlayerDir();
        String[] files = dir.list((d, n) -> n.endsWith(".dat"));
        if (files == null) return new String[0];
        for (int i = 0; i < files.length; i++) files[i] = files[i].substring(0, files[i].length() - 4);
        return files;
    }
}
