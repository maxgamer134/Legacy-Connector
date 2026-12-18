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
    }

    private static LevelAccessor mcc$levelOf(MinecraftServer server, int dimension) {
        WorldServer real = server == null ? null : server.worldServerForDimension(dimension);
        return real == null ? null : real.mcc$level();
    }

    public legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager getPlayerManager() {
        return mcc$fullLevel() instanceof ServerLevel s ? new legacyconnector.v1_7_10.net.minecraft.server.management.PlayerManager(s) : null;
    }

    /** Writes the loaded chunks to disk (1.7.10 {@code saveChunkData()}, called by mods that edit region data). */
    public void saveChunkData() {
        if (mcc$fullLevel() instanceof ServerLevel s) s.getChunkSource().save(false);
    }

    /** Saves the world's chunks and level data (1.7.10 {@code saveAllChunks(flush, progress)}). */
    public void saveAllChunks(boolean flush, legacyconnector.v1_7_10.net.minecraft.util.IProgressUpdate progress) {
        if (mcc$fullLevel() instanceof ServerLevel s) s.save(null, flush, false);
    }

    public MinecraftServer func_73046_m() {
        return mcc$fullLevel() instanceof ServerLevel s ? MinecraftServer.mcc$wrap(s.getServer()) : null;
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

    private legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker mcc$tracker;
    // 1.7.10's scheduled-tick queues (mods read them by reflection): live views of the modern level's block ticks; adding schedules a tick,
    // removing unschedules it
    @Deprecated private java.util.Set<NextTickListEntry> pendingTickListEntriesHashSet;
    @Deprecated private java.util.TreeSet<NextTickListEntry> pendingTickListEntriesTreeSet;
    @Deprecated private java.util.List<NextTickListEntry> pendingTickListEntriesThisTick;
    private org.kylepitcock.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.LiveSet mcc$tickSet;
    private org.kylepitcock.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.DueList mcc$dueList;

    private net.minecraft.server.level.ServerLevel mcc$tickLevel() {
        return mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level ? level : null;
    }

    public static java.util.TreeSet<NextTickListEntry> mcc$get$pendingTickListEntriesTreeSet(WorldServer w) {
        if (w.mcc$tickSet == null) w.mcc$tickSet = new org.kylepitcock.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.LiveSet(w::mcc$tickLevel);
        return w.mcc$tickSet;
    }

    public static java.util.Set<NextTickListEntry> mcc$get$pendingTickListEntriesHashSet(WorldServer w) {
        return mcc$get$pendingTickListEntriesTreeSet(w);
    }

    public static java.util.List<NextTickListEntry> mcc$get$pendingTickListEntriesThisTick(WorldServer w) {
        if (w.mcc$dueList == null) w.mcc$dueList = new org.kylepitcock.legacyconnector.v1_7_10.bridge.ScheduledTicks1710.DueList(w::mcc$tickLevel);
        return w.mcc$dueList;
    }

    public legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker getEntityTracker() {
        if (mcc$tracker == null) mcc$tracker = new legacyconnector.v1_7_10.net.minecraft.entity.EntityTracker(this);
        return mcc$tracker;
    }

    public java.io.File getChunkSaveLocation() {
        return getSaveHandler().getWorldDirectory();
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

    /**
     * A random spawn entry for the creature type at the position: the legacy biome's own list when it has one (mod biomes), else the
     * modern biome's spawns of that category, as the legacy class of each vanilla mob. Null when nothing can spawn there.
     */
    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry spawnRandomCreature(
            legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, int x, int y, int z) {
        if (type == null) return null;
        var biome = getBiomeGenForCoords(x, z);
        java.util.List<legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry> list =
                biome == null ? java.util.List.of() : biome.getSpawnableList(type);
        if (list != null && !list.isEmpty()) {
            int total = 0;
            for (var e : list) total += Math.max(0, e.itemWeight);
            if (total > 0) {
                int pick = rand.nextInt(total);
                for (var e : list) {
                    pick -= Math.max(0, e.itemWeight);
                    if (pick < 0) return e;
                }
            }
        }
        if (!(mcc$fullLevel() instanceof ServerLevel level)) return null;
        var p = new net.minecraft.core.BlockPos(x, y, z);
        if (!mcc$chunkReady(level, x >> 4, z >> 4)) return null; // a chunk still generating would make the read wait
        var mobs = level.getBiome(p).value().getMobSettings().getMobs(type.mcc$modern());
        var picked = mobs.getRandom(level.random);
        if (picked.isEmpty()) return null;
        var data = picked.get();
        Class<?> legacy = mcc$legacyMobClass(data.type);
        if (legacy == null) return null;
        return new legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.SpawnListEntry(legacy, data.getWeight().asInt(), data.minCount, data.maxCount);
    }

    /** Modern vanilla mob ids whose 1.7.10 entity names differ from the id. */
    private static final java.util.Map<String, String> MCC_LEGACY_NAMES = java.util.Map.ofEntries(
            java.util.Map.entry("mooshroom", "MushroomCow"), java.util.Map.entry("ocelot", "Ozelot"), java.util.Map.entry("horse", "EntityHorse"),
            java.util.Map.entry("cave_spider", "CaveSpider"), java.util.Map.entry("zombified_piglin", "PigZombie"),
            java.util.Map.entry("magma_cube", "LavaSlime"), java.util.Map.entry("iron_golem", "VillagerGolem"), java.util.Map.entry("snow_golem", "SnowMan"));

    private static Class<?> mcc$legacyMobClass(net.minecraft.world.entity.EntityType<?> type) {
        var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (key == null || !"minecraft".equals(key.getNamespace())) return null;
        String path = key.getPath();
        String name = MCC_LEGACY_NAMES.get(path);
        if (name == null) name = Character.toUpperCase(path.charAt(0)) + path.substring(1);
        return legacyconnector.v1_7_10.net.minecraft.entity.EntityList.stringToClassMapping.get(name);
    }

    public void func_147487_a(String particle, double x, double y, double z, int count, double offsetX, double offsetY, double offsetZ, double speed) {
    }
}
