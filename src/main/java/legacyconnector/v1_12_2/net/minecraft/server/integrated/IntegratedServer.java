package legacyconnector.v1_12_2.net.minecraft.server.integrated;

/**
 * The single player server ({@code Minecraft.getIntegratedServer()}): like {@code MinecraftServer} a view answering from the modern server
 * that runs. On a client it is the {@code MinecraftServer} view itself.
 */
public class IntegratedServer extends legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    /** Phantom field: the client this server belongs to ({@link #mcc$get$mc}). */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.client.Minecraft mc;

    public static legacyconnector.v1_12_2.net.minecraft.client.Minecraft mcc$get$mc(IntegratedServer s) {
        return legacyconnector.v1_12_2.net.minecraft.client.Minecraft.getMinecraft();
    }

    public static void mcc$set$mc(IntegratedServer s, legacyconnector.v1_12_2.net.minecraft.client.Minecraft value) {
    }

    public IntegratedServer() {
    }

    /** The settings the running world was opened with; mods read the field by reflection while the server is about to start (SkyGrid, #393). */
    public legacyconnector.v1_12_2.net.minecraft.world.WorldSettings worldSettings;

    /** Fills {@link #worldSettings} from the starting server (before its levels exist: the world type comes from the overworld's generator). */
    public void mcc$captureSettings(net.minecraft.server.MinecraftServer m) {
        var data = m.getWorldData();
        var stem = m.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.LEVEL_STEM).get(net.minecraft.world.level.dimension.LevelStem.OVERWORLD);
        var type = legacyconnector.v1_12_2.net.minecraft.world.WorldType.DEFAULT;
        if (stem != null) {
            if (stem.generator() instanceof net.minecraft.world.level.levelgen.FlatLevelSource) type = legacyconnector.v1_12_2.net.minecraft.world.WorldType.FLAT;
            else {
                var own = legacyconnector.v1_12_2.net.minecraft.world.WorldType.mcc$ofSettings(stem.generator());
                if (own != null) type = own;
            }
        }
        worldSettings = new legacyconnector.v1_12_2.net.minecraft.world.WorldSettings(data.worldGenOptions().seed(),
                legacyconnector.v1_12_2.net.minecraft.world.GameType.getByID(data.getGameType().getId()), data.worldGenOptions().generateStructures(),
                data.isHardcore(), type);
    }

    /** 1.12's constructor of the single player server; the game starts its own, so the arguments are not used. */
    public IntegratedServer(legacyconnector.v1_12_2.net.minecraft.client.Minecraft client, String folderName, String worldName,
            legacyconnector.v1_12_2.net.minecraft.world.WorldSettings settings, com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService auth,
            com.mojang.authlib.minecraft.MinecraftSessionService sessionService, com.mojang.authlib.GameProfileRepository profileRepository,
            legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache profileCache) {
    }

    /** 1.12's single player server answers false whatever its world was made with (the world's own setting decides about structures). */
    @Override
    public boolean canStructuresSpawn() {
        return false;
    }

    /** Phantom field: {@link #mcc$get$isGamePaused}. */
    @Deprecated
    private boolean isGamePaused;

    /** Whether the server stands still because the player has the game paused. */
    public static boolean mcc$get$isGamePaused(IntegratedServer s) {
        return mcc$server() instanceof net.minecraft.client.server.IntegratedServer host && host.isPaused();
    }

    /** The server sets it anew at the start of every tick from what the client says, in 1.12 as today, so a value from outside never lasted. */
    public static void mcc$set$isGamePaused(IntegratedServer s, boolean value) {
    }

    /** What the game's loading screen shows of the spawn area while the world opens; null when no world is being opened. */
    private static net.minecraft.server.level.progress.StoringChunkProgressListener mcc$loading() {
        var client = net.minecraft.client.Minecraft.getInstance();
        return client == null || client.level != null ? null : client.getProgressListener();
    }

    @Override
    protected int mcc$percentDone() {
        var loading = mcc$loading();
        return loading == null ? super.mcc$percentDone() : net.minecraft.util.Mth.clamp(loading.getProgress(), 0, 100);
    }

    /** As 1.12.2's own start set it: "loading level" until the spawn area is prepared, then "generating terrain". */
    @Override
    public synchronized String getUserMessage() {
        String own = super.getUserMessage();
        if (own != null || mcc$server() == null) return own;
        var client = net.minecraft.client.Minecraft.getInstance();
        return mcc$loading() != null || client != null && client.level != null ? "menu.generatingTerrain" : "menu.loadingLevel";
    }

    /** The game mode of the worlds, and of every player who joins from now on. */
    @Override
    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        super.setGameType(type);
        getPlayerList().setGameType(type);
    }

    private static net.minecraft.server.MinecraftServer mcc$server() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    /** The world's icon file (icon.png of the world folder). */
    public java.io.File getWorldIconFile() {
        var m = mcc$server();
        return m == null ? null : m.getWorldPath(net.minecraft.world.level.storage.LevelResource.ICON_FILE).toFile();
    }

    public boolean isWorldIconSet() {
        var running = mcc$server();
        if (mcc$iconOf.get() != running) { // 1.12.2 made a new server for every world
            mcc$iconOf = new java.lang.ref.WeakReference<>(running);
            mcc$iconSet = false;
        }
        if (!mcc$iconSet) {
            java.io.File f = getWorldIconFile();
            mcc$iconSet = f != null && f.isFile();
        }
        return mcc$iconSet;
    }

    /** Once the world had its icon it stays so for this server. */
    private boolean mcc$iconSet;
    private java.lang.ref.WeakReference<net.minecraft.server.MinecraftServer> mcc$iconOf = new java.lang.ref.WeakReference<>(null);

    /** The mode the world was made with; {@code setGameType} changes the mode of new players only. */
    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.GameType getGameType() {
        return worldSettings != null ? worldSettings.getGameType() : super.getGameType();
    }

    /** 1.12 opens the world folder here; the game loads its worlds itself before a mod can ask, so there is nothing to load. */
    public void loadAllWorlds(String saveName, String worldNameIn, long seed, legacyconnector.v1_12_2.net.minecraft.world.WorldType type, String generatorOptions) {
    }

    /** Opens the world to the local network; the port as text, or null when it could not be opened. */
    public String shareToLAN(legacyconnector.v1_12_2.net.minecraft.world.GameType type, boolean allowCheats) {
        try {
            if (!(mcc$server() instanceof net.minecraft.client.server.IntegratedServer host)) return null;
            int port = net.minecraft.util.HttpUtil.getAvailablePort();
            net.minecraft.world.level.GameType mode = type == null || type.getID() < 0 ? host.getDefaultGameType() : net.minecraft.world.level.GameType.byId(type.getID());
            return host.publishServer(mode, allowCheats, port) ? String.valueOf(port) : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Whether the world is open to LAN. */
    public boolean getPublic() {
        var m = mcc$server();
        return m != null && m.isPublished();
    }

    /** The world's display name (the folder is {@code getFolderName}). */
    public String getWorldName() {
        var m = mcc$server();
        return m == null ? "" : m.getWorldData().getLevelName();
    }

    /** Whether the server has started and runs its tick loop (false before startup and after it stopped). */
    public boolean serverIsInRunLoop() {
        var m = mcc$server();
        return m != null && m.isRunning() && !m.isStopped();
    }

    @Override
    public boolean isDedicatedServer() {
        return false;
    }
}
