package legacyconnector.v1_12_2.net.minecraft.server;

import com.google.common.util.concurrent.ListenableFuture;
import legacyconnector.v1_12_2.net.minecraft.command.ServerCommandManager;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandManager;

/**
 * The running server as 1.12 mods see it: one object for the game's life, answering from the modern server that is running
 * (worlds are reached through {@code DimensionManager}).
 */
public class MinecraftServer implements legacyconnector.v1_12_2.net.minecraft.command.ICommandSender,
        legacyconnector.v1_12_2.net.minecraft.util.IThreadListener {
    /** The view: a {@code DedicatedServer} on a dedicated server, an {@code IntegratedServer} on a client (mods cast to them). */
    private static final MinecraftServer INSTANCE = net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.DEDICATED_SERVER
            ? new legacyconnector.v1_12_2.net.minecraft.server.dedicated.DedicatedServer()
            : new legacyconnector.v1_12_2.net.minecraft.server.integrated.IntegratedServer();
    public final ICommandManager commandManager = new ServerCommandManager();
    private final legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList mcc$defaultPlayerList =
            new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList(this);
    private volatile legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList playerList = mcc$defaultPlayerList;
    private legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache profileCache =
            new legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache();
    /** The section profiler mods report to (it records nothing until enabled). */
    public final legacyconnector.v1_12_2.net.minecraft.profiler.Profiler profiler = new legacyconnector.v1_12_2.net.minecraft.profiler.Profiler();

    /** Phantom fields: accesses are redirected to the accessors below. */
    @Deprecated
    public long[] tickTimeArray;
    @Deprecated
    public java.io.File anvilFile;
    /** The server's player-name cache file (1.12: {@code usercache.json} in the server directory). */
    public static final java.io.File USER_CACHE_FILE = new java.io.File("usercache.json");
    @Deprecated
    public java.util.Hashtable<Integer, long[]> worldTickTimes;
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    /** Phantom field: the thread the modern server runs on ({@link #mcc$get$serverThread}); the game starts it, so writes have no effect. */
    @Deprecated
    private Thread serverThread;
    /** Phantom field: the save format of the server's worlds ({@link #getActiveAnvilConverter}). */
    @Deprecated
    private legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat anvilConverterForAnvilFile;
    /** Phantom field: whether the world was made with a bonus chest. */
    @Deprecated
    private boolean enableBonusChest;
    /** Phantom field: how far the task shown while the server starts is (0 to 100, 0 without one). */
    @Deprecated
    public int percentDone;

    public MinecraftServer() {
    }

    /**
     * 1.12's constructor (world folder, proxy, data fixer, authentication services, profile cache): a mod's own server class extends this one;
     * the game runs the real server, so of the arguments only the profile cache is kept.
     */
    public MinecraftServer(java.io.File anvilFileIn, java.net.Proxy proxyIn, legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer dataFixerIn,
            com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService authServiceIn, com.mojang.authlib.minecraft.MinecraftSessionService sessionServiceIn,
            com.mojang.authlib.GameProfileRepository profileRepoIn, legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache profileCacheIn) {
        if (profileCacheIn != null) profileCache = profileCacheIn;
    }

    public static MinecraftServer mcc$instance() {
        return INSTANCE;
    }

    private static net.minecraft.server.MinecraftServer modern() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    /** The last 100 tick lengths in nanoseconds. */
    public static long[] mcc$get$tickTimeArray(MinecraftServer s) {
        var m = modern();
        return m == null ? new long[100] : m.getTickTimesNanos();
    }

    public static java.io.File mcc$get$anvilFile(MinecraftServer s) {
        var m = modern();
        return m == null ? new java.io.File("saves") : m.getServerDirectory().resolve("saves").toFile();
    }

    /** The tick lengths of each dimension (by legacy id) in nanoseconds. */
    public static java.util.Hashtable<Integer, long[]> mcc$get$worldTickTimes(MinecraftServer s) {
        java.util.Hashtable<Integer, long[]> out = new java.util.Hashtable<>();
        var m = modern();
        if (m == null) return out;
        for (var level : m.getAllLevels()) {
            long[] times = m.getTickTime(level.dimension());
            out.put(org.kylebeep.legacyconnector.v1_12_2.bridge.EventBridge1122.dimensionId(level.dimension()), times == null ? new long[100] : times);
        }
        return out;
    }

    private legacyconnector.v1_12_2.net.minecraft.advancements.FunctionManager functionManager;

    /** The server's functions (a view of the modern function manager). */
    public synchronized legacyconnector.v1_12_2.net.minecraft.advancements.FunctionManager getFunctionManager() {
        if (functionManager == null) functionManager = new legacyconnector.v1_12_2.net.minecraft.advancements.FunctionManager(null, this);
        return functionManager;
    }

    /** The saves folder the running world is in (its worlds, level.dat and save handlers). */
    public legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat getActiveAnvilConverter() {
        return legacyconnector.v1_12_2.net.minecraft.world.storage.SaveFormatOld.mcc$server();
    }

    public ICommandManager getCommandManager() {
        return commandManager;
    }

    /**
     * What completes a typed line: the commands and their arguments after a slash or for a command block ({@code hasTargetBlock}), the players' names in any
     * other line.
     */
    public java.util.List<String> getTabCompletions(legacyconnector.v1_12_2.net.minecraft.command.ICommandSender sender, String input,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, boolean hasTargetBlock) {
        java.util.List<String> out = new java.util.ArrayList<>();
        boolean slash = input.startsWith("/");
        String line = slash ? input.substring(1) : input;
        if (!slash && !hasTargetBlock) {
            String last = line.substring(line.lastIndexOf(' ') + 1);
            var players = getPlayerList();
            if (players != null) {
                for (String name : players.getOnlinePlayerNames()) {
                    if (legacyconnector.v1_12_2.net.minecraft.command.CommandBase.doesStringStartWith(last, name)) out.add(name);
                }
            }
            return out;
        }
        boolean names = !line.contains(" ");
        for (String option : getCommandManager().getTabCompletions(sender, line, pos)) out.add(names && !hasTargetBlock ? "/" + option : option);
        return out;
    }

    /**
     * Null until a server runs, as in 1.12.2, where a dedicated server made its list after the mods had loaded: a mod may ask for it while they load and
     * takes a server with a list for one from before 1.8, whose list was a {@code java.util.List}.
     */
    public legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList getPlayerList() {
        var list = playerList;
        return list == mcc$defaultPlayerList && modern() == null ? null : list;
    }

    /** Replaces the player list the mods see (a mod's own list class; the game keeps its own list for the real work). */
    public void setPlayerList(legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList list) {
        if (list != null) this.playerList = list;
    }

    /** Reloads the data packs (resources, recipes, functions) of the running server, like /reload. */
    public void reload() {
        var m = modern();
        if (m != null) m.reloadResources(m.getPackRepository().getSelectedIds());
    }

    public legacyconnector.v1_12_2.net.minecraft.server.management.PlayerProfileCache getPlayerProfileCache() {
        return profileCache;
    }

    // the main thread

    @Override
    public ListenableFuture<Object> addScheduledTask(Runnable runnableToSchedule) {
        var m = modern();
        if (m == null) {
            try {
                org.kylebeep.legacyconnector.v1_12_2.bridge.PacketThread1122.scheduled(runnableToSchedule);
                return com.google.common.util.concurrent.Futures.immediateFuture(null);
            } catch (Throwable t) {
                return com.google.common.util.concurrent.Futures.immediateFailedFuture(t);
            }
        }
        return legacyconnector.v1_12_2.net.minecraft.util.IThreadListener.mcc$of(m).addScheduledTask(runnableToSchedule);
    }

    public <V> ListenableFuture<V> callFromMainThread(java.util.concurrent.Callable<V> callable) {
        com.google.common.util.concurrent.SettableFuture<V> f = com.google.common.util.concurrent.SettableFuture.create();
        Runnable task = () -> {
            try {
                f.set(callable.call());
            } catch (Throwable t) {
                f.setException(t);
            }
        };
        var m = modern();
        if (m == null || m.isSameThread()) org.kylebeep.legacyconnector.v1_12_2.bridge.PacketThread1122.scheduled(task);
        else m.execute(task);
        return f;
    }

    @Override
    public boolean isCallingFromMinecraftThread() {
        var m = modern();
        return !org.kylebeep.legacyconnector.v1_12_2.bridge.PacketThread1122.handling() && (m == null || m.isSameThread());
    }

    // the server as a command sender (the console)

    @Override
    public String getName() {
        return "Server";
    }

    @Override
    public void sendMessage(legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent component) {
        if (component != null) org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2").info(component.getUnformattedText());
    }

    @Override
    public boolean canUseCommand(int permLevel, String commandName) {
        return true;
    }

    /** Whether commands report back: the overworld's game rule. */
    @Override
    public boolean sendCommandFeedback() {
        var server = modern();
        return server != null && server.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_SENDCOMMANDFEEDBACK);
    }

    @Override
    public legacyconnector.v1_12_2.net.minecraft.world.World getEntityWorld() {
        var server = modern();
        return server == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(server.overworld());
    }

    @Override
    public MinecraftServer getServer() {
        return this;
    }

    // state

    public boolean isDedicatedServer() {
        return !net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
    }

    public boolean isSinglePlayer() {
        return net.neoforged.fml.loading.FMLEnvironment.dist.isClient();
    }

    public String getMinecraftVersion() {
        return "1.12.2";
    }

    public boolean isServerRunning() {
        var m = modern();
        return m != null && m.isRunning();
    }

    /** 1.8: whether the server has begun to tick. */
    public boolean serverIsInRunLoop() {
        var m = modern();
        return m != null && m.isReady();
    }

    /** 1.8: writes a warning to the log. */
    public void logWarning(String msg) {
        org.slf4j.LoggerFactory.getLogger("net.minecraft.server.MinecraftServer").warn(msg);
    }

    private legacyconnector.v1_12_2.net.minecraft.network.NetworkSystem mcc$network;

    /** The server's listening ports; null without a running server. */
    public synchronized legacyconnector.v1_12_2.net.minecraft.network.NetworkSystem getNetworkSystem() {
        var m = modern();
        if (m == null) return null;
        if (mcc$network == null || mcc$network.mcc$server() != m) mcc$network = new legacyconnector.v1_12_2.net.minecraft.network.NetworkSystem(this, m);
        return mcc$network;
    }

    /** Phantom (private in the game): what the server updates at the end of each tick; redirected to {@link #mcc$get$tickables}. */
    @Deprecated
    public java.util.List<legacyconnector.v1_12_2.net.minecraft.util.ITickable> tickables;
    private java.util.List<legacyconnector.v1_12_2.net.minecraft.util.ITickable> mcc$tickables;
    private net.minecraft.server.MinecraftServer mcc$ticking;

    /** One list for each running server, ticked by it. What a mod puts in before a server runs waits for the first one. */
    public static synchronized java.util.List<legacyconnector.v1_12_2.net.minecraft.util.ITickable> mcc$get$tickables(MinecraftServer s) {
        var m = modern();
        if (s.mcc$tickables == null || s.mcc$ticking != null && m != null && s.mcc$ticking != m) {
            s.mcc$tickables = new java.util.concurrent.CopyOnWriteArrayList<>();
            s.mcc$ticking = null;
        }
        if (s.mcc$ticking == null && m != null) {
            s.mcc$ticking = m;
            var list = s.mcc$tickables;
            m.addTickable(() -> {
                for (var t : list) t.update();
            });
        }
        return s.mcc$tickables;
    }

    /** The server that ran has stopped: nothing of it is held until the next. */
    public static synchronized void mcc$stopped() {
        INSTANCE.mcc$forget();
    }

    private synchronized void mcc$forget() {
        mcc$network = null;
        playerList = mcc$defaultPlayerList;
        if (mcc$ticking == null) return; // what waits for the first server stays
        mcc$tickables = null;
        mcc$ticking = null;
    }

    public int getTickCounter() {
        var m = modern();
        return m == null ? 0 : m.getTickCount();
    }

    public static long getCurrentTimeMillis() {
        return System.currentTimeMillis();
    }

    public boolean isHardcore() {
        var m = modern();
        return m != null && m.isHardcore();
    }

    public boolean isPVPEnabled() {
        var m = modern();
        return m == null || m.isPvpAllowed();
    }

    public void setAllowPvp(boolean allowPvp) {
        var m = modern();
        if (m != null) m.setPvpAllowed(allowPvp);
    }

    public void setOnlineMode(boolean online) {
        var m = modern();
        if (m != null) m.setUsesAuthentication(online);
    }

    public boolean isServerInOnlineMode() {
        var m = modern();
        return m != null && m.usesAuthentication();
    }

    public boolean isSnooperEnabled() {
        return false;
    }

    public int getOpPermissionLevel() {
        var m = modern();
        return m == null ? 4 : m.getOperatorUserPermissionLevel();
    }

    /** The single player world's owner (null on a dedicated server). */
    public String getServerOwner() {
        var m = modern();
        if (m == null || !m.isSingleplayer() || m.getSingleplayerProfile() == null) return null;
        return m.getSingleplayerProfile().getName();
    }

    public String[] getOnlinePlayerNames() {
        return playerList.getOnlinePlayerNames();
    }

    public String getFolderName() {
        var m = modern();
        if (m == null) return "world";
        // the world's folder, which need not be the level's name ("New World (1)")
        var root = m.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
        // the same String every call, as the original returned its field: mods compare it with == to notice a new world (Ars Magica 2 rescanned
        // every entity class on each server tick while it never matched)
        return root.getFileName() == null ? "world" : root.getFileName().toString().intern();
    }

    public com.mojang.authlib.minecraft.MinecraftSessionService getMinecraftSessionService() {
        var m = modern();
        return m == null ? null : m.getSessionService();
    }

    /** Whether spawn protection stops the player from changing the block. */
    public boolean isBlockProtected(legacyconnector.v1_12_2.net.minecraft.world.World worldIn, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer playerIn) {
        var m = modern();
        if (m == null || worldIn == null || !(worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel level) || playerIn == null
                || playerIn.mcc$player() == null) {
            return false;
        }
        return m.isUnderSpawnProtection(level, new net.minecraft.core.BlockPos(pos.getX(), pos.getY(), pos.getZ()), playerIn.mcc$player());
    }

    /** An entity in any loaded world by its UUID. */
    public legacyconnector.v1_12_2.net.minecraft.entity.Entity getEntityFromUuid(java.util.UUID uuid) {
        var m = modern();
        if (m == null || uuid == null) return null;
        for (var level : m.getAllLevels()) {
            var e = level.getEntity(uuid);
            if (e != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(e);
        }
        return null;
    }

    /** A file in the server's directory. */
    public java.io.File getFile(String fileName) {
        return new java.io.File(getDataDirectory(), fileName);
    }

    /** The game's directory (the server directory; the client's game directory in single player). */
    public java.io.File getDataDirectory() {
        var server = modern();
        return server == null ? net.neoforged.fml.loading.FMLPaths.GAMEDIR.get().toFile() : server.getServerDirectory().toAbsolutePath().toFile();
    }

    private static net.minecraft.server.MinecraftServer mcc$modern() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    public legacyconnector.v1_12_2.net.minecraft.world.WorldServer getWorld(int dimension) {
        var level = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.levelOf(mcc$modern(), dimension);
        if (level == null) level = mcc$modern() == null ? null : mcc$modern().overworld();
        return (legacyconnector.v1_12_2.net.minecraft.world.WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level);
    }

    public int getCurrentPlayerCount() {
        var server = mcc$modern();
        return server == null ? 0 : server.getPlayerCount();
    }

    public int getMaxPlayers() {
        var server = mcc$modern();
        return server == null ? 0 : server.getMaxPlayers();
    }

    public String getMOTD() {
        var server = mcc$modern();
        return server == null ? "" : server.getMotd();
    }

    public boolean getAllowNether() {
        var server = mcc$modern();
        return server == null || org.kylebeep.legacyconnector.core.LevelUnloads.exists(server, net.minecraft.world.level.Level.NETHER);
    }

    public boolean isFlightAllowed() {
        var server = mcc$modern();
        return server != null && server.isFlightAllowed();
    }


    // ---- area F: advancements and the worlds array

    public legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementManager getAdvancementManager() {
        var first = mcc$get$worlds(this);
        return first.length > 0 && first[0] != null ? first[0].getAdvancementManager() : legacyconnector.v1_12_2.net.minecraft.advancements.AdvancementManager.INSTANCE;
    }

    // ------------------------------------------------------------------ the start of the server

    /** The thread the server ticks on: mods compare it with their own before they touch a world. */
    public Thread getServerThread() {
        return mcc$get$serverThread(this);
    }

    public static Thread mcc$get$serverThread(MinecraftServer s) {
        var m = modern();
        return m == null ? null : m.getRunningThread();
    }

    public static void mcc$set$serverThread(MinecraftServer s, Thread thread) {
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat mcc$get$anvilConverterForAnvilFile(MinecraftServer s) {
        return s.getActiveAnvilConverter();
    }

    public static void mcc$set$anvilConverterForAnvilFile(MinecraftServer s, legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveFormat format) {
    }

    public static boolean mcc$get$enableBonusChest(MinecraftServer s) {
        var m = modern();
        return m != null && m.getWorldData().worldGenOptions().generateBonusChest();
    }

    /** The chest is placed while the game makes the world, before a mod can ask for one here. */
    public static void mcc$set$enableBonusChest(MinecraftServer s, boolean value) {
    }

    private String mcc$userMessage;
    private int mcc$percentDone;

    public static int mcc$get$percentDone(MinecraftServer s) {
        return s.mcc$percentDone();
    }

    public static void mcc$set$percentDone(MinecraftServer s, int value) {
        s.mcc$percentDone = value;
    }

    /** The integrated server adds what the game's own loading screen shows. */
    protected int mcc$percentDone() {
        return mcc$percentDone;
    }

    /** The translation key of what the server does while it starts. */
    protected synchronized void setUserMessage(String message) {
        mcc$userMessage = message;
    }

    public synchronized String getUserMessage() {
        return mcc$userMessage;
    }

    /** Whether new worlds get structures (server.properties or the world's creation screen). */
    public boolean canStructuresSpawn() {
        var m = modern();
        return m == null || m.getWorldData().worldGenOptions().generateStructures();
    }

    public boolean isDemo() {
        var m = modern();
        return m != null && m.isDemo();
    }

    /** The game mode of every world of the server (what new players start in). */
    public void setGameType(legacyconnector.v1_12_2.net.minecraft.world.GameType type) {
        var m = modern();
        var mode = type == null ? null : type.mcc$modern();
        if (m != null && mode != null) m.setDefaultGameType(mode);
    }

    /** Converts a world folder of the old format; the game's own worlds never are ({@code isOldMapFormat}). */
    public void convertMapIfNeeded(String worldName) {
        if (!getActiveAnvilConverter().isOldMapFormat(worldName)) return;
        LOGGER.info("Converting map!");
        setUserMessage("menu.convertingLevel");
        getActiveAnvilConverter().convertMapFormat(worldName, new ConversionLog());
    }

    /** Says once a second how far a conversion is. */
    private static final class ConversionLog implements legacyconnector.v1_12_2.net.minecraft.util.IProgressUpdate {
        private long last = System.currentTimeMillis();

        @Override
        public void setLoadingProgress(int progress) {
            long now = System.currentTimeMillis();
            if (now - last < 1000L) return;
            last = now;
            LOGGER.info("Converting... {}%", progress);
        }

        @Override
        public void displaySavingString(String message) {
        }

        @Override
        public void resetProgressAndMessage(String message) {
        }

        @Override
        public void displayLoadingString(String message) {
        }

        @Override
        public void setDoneWorking() {
        }
    }

    /** Offers the world's own resources.zip to its players, as {@link #setResourcePack} takes it. */
    public void setResourcePackFromWorld(String worldName, legacyconnector.v1_12_2.net.minecraft.world.storage.ISaveHandler saveHandler) {
        if (!new java.io.File(saveHandler.getWorldDirectory(), "resources.zip").isFile()) return;
        setResourcePack("level://" + java.net.URLEncoder.encode(worldName, java.nio.charset.StandardCharsets.UTF_8) + "/resources.zip", "");
    }

    /**
     * Loads the 25 by 25 chunks around the overworld's spawn point. The game does this itself when it starts ({@code prepareLevels}); a mod that calls it
     * gets chunks that are mostly there already.
     */
    public void initialWorldChunkLoad() {
        setUserMessage("menu.generatingTerrain");
        LOGGER.info("Preparing start region for level 0");
        var world = legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager.getWorld(0);
        var spawn = world.getSpawnPoint();
        long last = getCurrentTimeMillis();
        int done = 0;
        for (int x = -192; x <= 192 && isServerRunning(); x += 16) {
            for (int z = -192; z <= 192 && isServerRunning(); z += 16) {
                long now = getCurrentTimeMillis();
                if (now - last > 1000L) {
                    outputPercentRemaining("Preparing spawn area", done * 100 / 625);
                    last = now;
                }
                done++;
                world.getChunkProvider().provideChunk(spawn.getX() + x >> 4, spawn.getZ() + z >> 4);
            }
        }
        clearCurrentTask();
    }

    protected void outputPercentRemaining(String message, int percent) {
        mcc$percentDone = percent;
        LOGGER.info("{}: {}%", message, percent);
    }

    protected void clearCurrentTask() {
        mcc$percentDone = 0;
    }

    /** Phantom field: accesses are redirected to {@code mcc$get$worlds} (the loaded levels, overworld first, as 1.12's array). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.WorldServer[] worlds;

    public static legacyconnector.v1_12_2.net.minecraft.world.WorldServer[] mcc$get$worlds(MinecraftServer s) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        // as in Forge 1.12 the array is empty while the server is about to start: its levels do not exist yet
        if (server == null || server.overworld() == null) return new legacyconnector.v1_12_2.net.minecraft.world.WorldServer[0];
        java.util.List<legacyconnector.v1_12_2.net.minecraft.world.WorldServer> out = new java.util.ArrayList<>();
        // Forge's server-about-to-start event runs before levels are made, when worlds is empty.
        var overworld = server.overworld();
        if (overworld != null && org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(overworld)
                instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer w) out.add(w);
        for (var level : server.getAllLevels()) {
            if (level == overworld) continue;
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer w) out.add(w);
        }
        return out.toArray(new legacyconnector.v1_12_2.net.minecraft.world.WorldServer[0]);
    }

    // ---- area F: more of the server

    /**
     * Phantom field: accesses are redirected to {@code mcc$get$futureTaskQueue}, a queue whose {@code add} runs the task on the
     * server thread (mods queue FutureTasks into it directly instead of calling addScheduledTask).
     */
    @Deprecated
    public java.util.Queue<java.util.concurrent.FutureTask<?>> futureTaskQueue;

    private static final java.util.Queue<java.util.concurrent.FutureTask<?>> MCC$TASKS = new java.util.AbstractQueue<>() {
        @Override
        public boolean offer(java.util.concurrent.FutureTask<?> task) {
            if (task == null) return false;
            var server = mcc$modern();
            if (server == null || server.isSameThread()) org.kylebeep.legacyconnector.v1_12_2.bridge.PacketThread1122.scheduled(task);
            else server.execute(task);
            return true;
        }

        @Override
        public java.util.concurrent.FutureTask<?> poll() {
            return null;
        }

        @Override
        public java.util.concurrent.FutureTask<?> peek() {
            return null;
        }

        @Override
        public java.util.Iterator<java.util.concurrent.FutureTask<?>> iterator() {
            return java.util.Collections.emptyIterator();
        }

        @Override
        public int size() {
            return 0;
        }
    };

    public static java.util.Queue<java.util.concurrent.FutureTask<?>> mcc$get$futureTaskQueue(MinecraftServer s) {
        return MCC$TASKS;
    }

    /** Phantom field: accesses are redirected to {@code mcc$get$currentTime} (the time of the last tick). */
    @Deprecated
    public long currentTime;

    public static long mcc$get$currentTime(MinecraftServer s) {
        return getCurrentTimeMillis();
    }

    public legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer getDataFixer() {
        return legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixesManager.getDataFixer();
    }

    public boolean isCommandBlockEnabled() {
        var server = mcc$modern();
        return server != null && server.isCommandBlockEnabled();
    }

    public int getServerPort() {
        var server = mcc$modern();
        return server == null ? 25565 : server.getPort();
    }

    public String getServerHostname() {
        var server = mcc$modern();
        return server == null ? "" : server.getLocalIp();
    }

    public String getServerModName() {
        return "fml,forge";
    }

    public java.net.Proxy getServerProxy() {
        var server = mcc$modern();
        return server == null ? java.net.Proxy.NO_PROXY : server.getProxy();
    }

    public int getSpawnProtectionSize() {
        var server = mcc$modern();
        return server == null ? 16 : server.getSpawnProtectionRadius();
    }

    public int getSpawnRadius(legacyconnector.v1_12_2.net.minecraft.world.WorldServer worldIn) {
        var server = mcc$modern();
        if (server == null) return 10;
        var level = worldIn != null && worldIn.mcc$level() instanceof net.minecraft.server.level.ServerLevel l ? l : server.overworld();
        return server.getSpawnRadius(level);
    }

    public boolean isServerStopped() {
        var server = mcc$modern();
        return server == null || server.isStopped();
    }

    public void saveAllWorlds(boolean isSilent) {
        var server = mcc$modern();
        if (server == null) return;
        for (var level : server.getAllLevels()) org.kylebeep.legacyconnector.core.UnchangedChunkSaves.beforeFullSave(level);
        server.saveAllChunks(isSilent, false, false);
    }

    public void setAllowFlight(boolean allow) {
        var server = mcc$modern();
        if (server != null) server.setFlightAllowed(allow);
    }

    public boolean isAnvilFileSet() {
        return true;
    }

    public void initiateShutdown() {
        var server = mcc$modern();
        if (server != null) server.halt(false);
    }

    /** The largest world size (border radius) the server allows: the modern server limit. */
    public int getMaxWorldSize() {
        var server = mcc$modern();
        return server == null ? 29999984 : server.getAbsoluteMaxWorldSize();
    }

    /** Packets over this many bytes are compressed (-1: never). */
    public int getNetworkCompressionThreshold() {
        var server = mcc$modern();
        return server == null ? 256 : server.getCompressionThreshold();
    }

    /** Minutes without input before a player is kicked (0: never). */
    public void setPlayerIdleTimeout(int idleTimeout) {
        var server = mcc$modern();
        if (server != null) server.setPlayerIdleTimeout(idleTimeout);
    }

    public int getMaxPlayerIdleMinutes() {
        var server = mcc$modern();
        return server == null ? 0 : server.getPlayerIdleTimeout();
    }

    private String mcc$resourcePack = "";
    private String mcc$resourcePackHash = "";

    /** Remembers the resource pack the server would offer; the modern server reads its own setting. */
    public void setResourcePack(String url, String hash) {
        this.mcc$resourcePack = url == null ? "" : url;
        this.mcc$resourcePackHash = hash == null ? "" : hash;
    }

    public String getResourcePackUrl() {
        return mcc$resourcePack;
    }

    public String getResourcePackHash() {
        return mcc$resourcePackHash;
    }

    /** Stops the server (the modern server finishes its tick and saves first). */
    public void stopServer() {
        initiateShutdown();
    }

    public String getServerVersion() {
        return "1.12.2";
    }

    public void setMOTD(String motd) {
        var server = mcc$modern();
        if (server != null && motd != null) server.setMotd(motd);
    }

    /** The build height limit: what a mod set, else the overworld's maximum build height. */
    public int getBuildLimit() {
        if (mcc$buildLimit != null) return mcc$buildLimit;
        var server = mcc$modern();
        return server == null ? 256 : server.overworld().getMaxBuildHeight();
    }

    /** 1.12 stored a server-wide build limit; the modern game's is the dimension's height, so only mods' own reads of it are kept. */
    public void setBuildLimit(int maxBuildHeight) {
        mcc$buildLimit = maxBuildHeight;
    }

    private Integer mcc$buildLimit;

    /** Whether animals may live in the server's levels. */
    public void setCanSpawnAnimals(boolean spawnAnimals) {
        var server = mcc$modern();
        if (server != null) org.kylebeep.legacyconnector.core.ServerSpawnSwitches.setAnimals(server, spawnAnimals);
    }

    public boolean getCanSpawnAnimals() {
        var server = mcc$modern();
        return server == null || server.isSpawningAnimals();
    }

    /** Whether villagers (npcs) may live in the server's levels. */
    public void setCanSpawnNPCs(boolean spawnNpcs) {
        var server = mcc$modern();
        if (server != null) org.kylebeep.legacyconnector.core.ServerSpawnSwitches.setNpcs(server, spawnNpcs);
    }

    public boolean getCanSpawnNPCs() {
        var server = mcc$modern();
        return server == null || server.areNpcsEnabled();
    }

    public legacyconnector.v1_12_2.net.minecraft.world.GameType getGameType() {
        var server = mcc$modern();
        return server == null ? legacyconnector.v1_12_2.net.minecraft.world.GameType.SURVIVAL
                : legacyconnector.v1_12_2.net.minecraft.world.GameType.mcc$of(server.getDefaultGameType());
    }

    /** Whether hostile mobs may spawn: not on peaceful. */
    public boolean allowSpawnMonsters() {
        var server = mcc$modern();
        return server == null || server.isSpawningMonsters();
    }

    public legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty getDifficulty() {
        var server = mcc$modern();
        return server == null ? legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.NORMAL
                : legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty.mcc$of(server.getWorldData().getDifficulty());
    }

    /** One difficulty for every dimension, which is how the game keeps it now; a hardcore world stays on hard. */
    public void setDifficultyForAllWorlds(legacyconnector.v1_12_2.net.minecraft.world.EnumDifficulty difficulty) {
        var server = mcc$modern();
        if (server != null && difficulty != null) server.setDifficulty(difficulty.mcc$modern(), true);
    }

    /** Whether players get the default game mode each time they join. */
    public boolean getForceGamemode() {
        var server = mcc$modern();
        return server != null && server.getForcedGameType() != null;
    }

    /** The world's display name; its folder is {@link #getFolderName}. */
    public String getWorldName() {
        var server = mcc$modern();
        return server == null ? "" : server.getWorldData().getLevelName();
    }

    public com.mojang.authlib.GameProfile[] getOnlinePlayerProfiles() {
        var server = mcc$modern();
        if (server == null) return new com.mojang.authlib.GameProfile[0];
        return server.getPlayerList().getPlayers().stream().map(net.minecraft.world.entity.player.Player::getGameProfile).toArray(com.mojang.authlib.GameProfile[]::new);
    }
}
