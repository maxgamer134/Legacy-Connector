package legacyconnector.v1_7_10.net.minecraft.world;

import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;

/** Server-side world view. {@link World#mcc$wrap} returns instances of this class for server levels. */
public class WorldServer extends World {
    protected WorldServer(LevelAccessor level) {
        super(level);
    }

    /**
     * 1.7.10's constructor, called by mods that subclass the world to proxy another one (CoFH's WorldServerProxy, which MineFactory
     * Reloaded's grinders extend to catch the drops and spawns of the mobs they kill). The new world is a second view of the
     * server's world of that dimension: every call acts on the real level, and the subclass overrides what it intercepts.
     */
    public WorldServer(MinecraftServer server, legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler, String name,
            int dimension, WorldSettings settings, legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
        super(mcc$levelOf(server, dimension));
        finishSetup(); // of a dimension that is not there: the class's own chunks
    }

    /** The same with the provider given: the real world of the provider's dimension, seen through that provider (a proxy of a loaded world hands on the world's own). */
    public WorldServer(MinecraftServer server, legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler saveHandler, String name,
            WorldProvider provider, WorldSettings settings, legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
        super(mcc$levelOf(server, provider.dimensionId), provider);
        finishSetup();
    }

    private static LevelAccessor mcc$levelOf(MinecraftServer server, int dimension) {
        WorldServer real = server == null ? null : server.worldServerForDimension(dimension);
        return real == null ? null : real.mcc$level();
    }

    private legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager mcc$playerManager;

    /** The level's one manager: it is kept by the level's own view, whichever view is asked. */
    public legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager getPlayerManager() {
        if (!(mcc$fullLevel() instanceof ServerLevel s)) return null;
        WorldServer keeper = mcc$wrap(s) instanceof WorldServer w ? w : this;
        if (keeper.mcc$playerManager == null) keeper.mcc$playerManager = new legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager(s);
        return keeper.mcc$playerManager;
    }

    /** Writes the loaded chunks to disk (1.7.10 {@code saveChunkData()}, called by mods that edit region data). */
    public void saveChunkData() {
        if (mcc$fullLevel() instanceof ServerLevel s) s.getChunkSource().save(false);
    }

    /** Saves the world's chunks and level data (1.7.10 {@code saveAllChunks(flush, progress)}). */
    public void saveAllChunks(boolean flush, legacyconnector.v1_7_10.net.minecraft.util.IProgressUpdate progress) {
        if (!(mcc$fullLevel() instanceof ServerLevel s)) return;
        org.kylebeep.legacyconnector.core.LevelSaves.save(s, progress == null ? null : new net.minecraft.util.ProgressListener() {
            @Override public void progressStartNoAbort(net.minecraft.network.chat.Component title) { progress.displayProgressMessage("Saving level"); }
            @Override public void progressStart(net.minecraft.network.chat.Component title) { progress.displayProgressMessage("Saving level"); }
            @Override public void progressStage(net.minecraft.network.chat.Component stage) { progress.resetProgresAndWorkingMessage("Saving chunks"); }
            @Override public void progressStagePercentage(int percent) { progress.setLoadingProgress(percent); }
            @Override public void stop() { progress.setDoneWorking(); }
        }, flush, flush);
    }

    public MinecraftServer func_73046_m() {
        return mcc$get$mcServer(this);
    }

    /**
     * {@code world.theChunkProviderServer}: the world's chunk provider (nothing declared it, so it read as null: Mystcraft's
     * instability profiling generates through it).
     */
    public static legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer mcc$get$theChunkProviderServer(WorldServer w) {
        return (legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer) w.getChunkProvider();
    }

    public static void mcc$set$theChunkProviderServer(WorldServer w, legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer provider) {
        w.mcc$setChunkProvider(provider);
    }

    /**
     * 1.7.10's two lists of waiting block events, which its constructor made. The modern level keeps the events itself, so both stay empty; mods look the
     * field up by name (Recurrent Complex before every structure it builds, where a lookup that fails ended the structure).
     */
    private ServerBlockEventList[] field_147490_S = {ServerBlockEventList.mcc$of(this), ServerBlockEventList.mcc$of(this)};

    /** What is added is handed to the level at once, as {@link World#addBlockEvent} does. */
    static class ServerBlockEventList extends java.util.ArrayList<legacyconnector.v1_7_10.net.minecraft.block.BlockEventData> {
        private WorldServer mcc$world;

        /** The only constructor: mods take the first one they find and call it with nothing. */
        private ServerBlockEventList() {}

        private static ServerBlockEventList mcc$of(WorldServer world) {
            var list = new ServerBlockEventList();
            list.mcc$world = world;
            return list;
        }

        @Override
        public boolean add(legacyconnector.v1_7_10.net.minecraft.block.BlockEventData event) {
            if (mcc$world == null) return super.add(event);
            mcc$world.addBlockEvent(event.func_151340_a(), event.func_151342_b(), event.func_151341_c(), event.getBlock(), event.getEventID(), event.getEventParameter());
            return true;
        }
    }

    private legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker mcc$tracker;
    // 1.7.10's scheduled-tick queues (mods read them by reflection): live views of the modern level's block ticks; adding schedules a tick,
    // removing unschedules it
    @Deprecated private java.util.Set<NextTickListEntry> pendingTickListEntriesHashSet;
    @Deprecated private java.util.TreeSet<NextTickListEntry> pendingTickListEntriesTreeSet;
    @Deprecated private java.util.List<NextTickListEntry> pendingTickListEntriesThisTick;
    private org.kylebeep.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.LiveSet mcc$tickSet;
    private org.kylebeep.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.DueList mcc$dueList;

    /** The spawner of this world, which mods ask for an extra pass. */
    protected final SpawnerAnimals animalSpawner = new SpawnerAnimals();

    final net.minecraft.server.level.ServerLevel mcc$spawnLevel() {
        return mcc$tickLevel();
    }

    private net.minecraft.server.level.ServerLevel mcc$tickLevel() {
        return mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level ? level : null;
    }

    public static java.util.TreeSet<NextTickListEntry> mcc$get$pendingTickListEntriesTreeSet(WorldServer w) {
        if (w.mcc$tickSet == null) w.mcc$tickSet = new org.kylebeep.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.LiveSet(w::mcc$tickLevel);
        return w.mcc$tickSet;
    }

    public static java.util.Set<NextTickListEntry> mcc$get$pendingTickListEntriesHashSet(WorldServer w) {
        return mcc$get$pendingTickListEntriesTreeSet(w);
    }

    public static java.util.List<NextTickListEntry> mcc$get$pendingTickListEntriesThisTick(WorldServer w) {
        if (w.mcc$dueList == null) w.mcc$dueList = new org.kylebeep.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.DueList(w::mcc$tickLevel);
        return w.mcc$dueList;
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker getEntityTracker() {
        if (mcc$tracker == null) mcc$tracker = new legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker(this);
        return mcc$tracker;
    }

    public java.io.File getChunkSaveLocation() {
        if (!(mcc$fullLevel() instanceof ServerLevel s)) return getSaveHandler().getWorldDirectory();
        var root = s.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
        var storage = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(s.dimension(), root); // each dimension's own, as DIM-1 in the old game
        if (org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(s.dimension().location()) == null) return storage.toFile();
        try {
            return org.kylebeep.legacyconnector.core.SaveFolders.of(s.dimension(), root, mcc$get$provider(this).getSaveFolder(), storage).toFile();
        } catch (RuntimeException | LinkageError e) {
            return storage.toFile(); // a provider that cannot be built names no folder
        }
    }

    /**
     * 1.7.10: true only when the world has players and every one is fully asleep (slept 100 ticks). An empty world is not asleep: a mod
     * that skips the night when this holds (CandyCraft sets every world to the next morning) did it on every tick of every world nobody was
     * in, so the time jumped each tick, /time set did nothing and the sun flickered.
     */
    public boolean areAllPlayersAsleep() {
        return mcc$fullLevel() instanceof ServerLevel s && !s.players().isEmpty()
                && s.players().stream().allMatch(net.minecraft.world.entity.player.Player::isSleepingLongEnough);
    }

    /** The night is over: everybody gets up and the weather clears. */
    protected void wakeAllPlayers() {
        for (Object o : World.mcc$get$playerEntities(this)) {
            var player = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer) o;
            if (player.isPlayerSleeping()) player.wakeUpPlayer(false, false, true);
        }
        World.mcc$get$provider(this).resetRainAndThunder();
    }

    /** Restarts the entity ticking of a world without players (vanilla stops it after 300 ticks empty): mods call it after adding entities there. */
    public void resetUpdateEntityTick() {
        net.minecraft.server.level.ServerLevel level = (mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel s ? s : null);
        if (level != null) level.resetEmptyTime();
    }

    private Teleporter mcc$defaultTeleporter;

    /** Forge: the world's own teleporter (the nether portal rules; mods ask for it to place entities the vanilla way). */
    public synchronized Teleporter getDefaultTeleporter() {
        if (mcc$defaultTeleporter == null) mcc$defaultTeleporter = new Teleporter(this);
        return mcc$defaultTeleporter;
    }

    /** Flushes the save handler's pending writes (the host saves chunks and level data itself). */
    public void flush() {
        getSaveHandler().flush();
    }

    /** Forge: the teleporters of mods registered for this world (kept so their portal caches are cleaned with the world's). */
    public java.util.List<Teleporter> customTeleporters = new java.util.ArrayList<>();

    /** Forge's {@code transferPlayerToDimension} remembered the teleporter it was given (bounded: mods pass a fresh one per transfer). */
    public void mcc$rememberTeleporter(Teleporter teleporter) {
        if (teleporter == null || teleporter == mcc$defaultTeleporter) return;
        synchronized (customTeleporters) {
            for (Teleporter known : customTeleporters) if (known == teleporter) return;
            if (customTeleporters.size() >= 64) customTeleporters.remove(0);
            customTeleporters.add(teleporter);
        }
    }

    /** {@code WorldServer.tick}: the world's teleporter and each custom one forget the portals nobody used lately. */
    public void mcc$removeStalePortals(long worldTime) {
        Teleporter own = mcc$defaultTeleporter;
        if (own != null) own.removeStalePortalLocations(worldTime);
        Teleporter[] custom;
        synchronized (customTeleporters) {
            if (customTeleporters.isEmpty()) return;
            custom = customTeleporters.toArray(new Teleporter[0]);
        }
        for (Teleporter t : custom) t.removeStalePortalLocations(worldTime);
    }

    /** Where entities arrive from an end portal in this world (the provider's: the End's platform). */
    public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getEntrancePortalLocation() {
        return mcc$get$provider(this).getEntrancePortalLocation();
    }

    /** A random spawn entry for the creature type: the chunk provider's list there, after the mods' {@code PotentialSpawns} handlers. Null when nothing can spawn. */
    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry spawnRandomCreature(
            legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, int x, int y, int z) {
        java.util.List<?> list = getChunkProvider().getPossibleCreatures(type, x, y, z);
        list = legacyconnector.v1_7_10.net.minecraftforge.event.ForgeEventFactory.getPotentialSpawns(this, type, x, y, z, list);
        if (list == null || list.isEmpty()) return null;
        @SuppressWarnings("unchecked")
        var entries = (java.util.List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry>) list;
        // 1.7.10 threw on a list without any weight
        if (legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom.getTotalWeight(entries) <= 0) return null;
        return (legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry)
                legacyconnector.v1_7_10.net.minecraft.util.WeightedRandom.getRandomItem(rand, entries);
    }

    /** Sends particles to the players near: {@code count} of them spread by the offsets, or with count 0 one that flies along the offsets. */
    public void func_147487_a(String particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, double speed) {
        if (!(mcc$liveLevel() instanceof ServerLevel s)) return;
        var options = org.kylebeep.legacyconnector.v1_7_10.bridge.SoundBridge.particle(particle, count == 0 ? offsetX * speed : 0.0D, count == 0 ? offsetY * speed : 0.0D,
                count == 0 ? offsetZ * speed : 0.0D);
        if (options != null) s.sendParticles(options, x, y, z, count, offsetX, offsetY, offsetZ, speed);
    }

    /** Phantom: whether saving is switched off (the name says the opposite). */
    @Deprecated
    public boolean levelSaving;

    public static boolean mcc$get$levelSaving(WorldServer e) {
        return e.mcc$fullLevel() instanceof ServerLevel s && s.noSave;
    }

    public static void mcc$set$levelSaving(WorldServer e, boolean v) {
        if (e.mcc$fullLevel() instanceof ServerLevel s) s.noSave = v;
    }

    /** Phantom: the server of this world. */
    @Deprecated
    public MinecraftServer mcServer;

    public static MinecraftServer mcc$get$mcServer(WorldServer e) {
        // the original kept its server for good: a world left before, whose view let its level go, answers the running one
        return e.mcc$fullLevel() instanceof ServerLevel s && s.getServer() != null ? MinecraftServer.mcc$wrap(s.getServer()) : MinecraftServer.getServer();
    }
}
