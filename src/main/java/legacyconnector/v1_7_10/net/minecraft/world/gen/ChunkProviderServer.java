package legacyconnector.v1_7_10.net.minecraft.world.gen;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;

/**
 * The chunk provider of a server world, what {@code world.getChunkProvider()} returns. Mods cast it
 * ({@code (ChunkProviderServer) world.getChunkProvider()}) to read the loaded chunks; the chunks themselves are managed by
 * the modern chunk cache, so the lists here are read from it and the operations answer through the world.
 */
public class ChunkProviderServer implements IChunkProvider {
    /** 1.7.10: the server's provider passed the lookup to the generator; here the world asks the mod's own provider when it has one. */
    @Override
    public legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition findClosestStructure(World world, String name, int x, int y, int z) {
        return world == null ? null : world.findClosestStructure(name, x, y, z);
    }

    public final World mcc$world;
    private final org.kylebeep.legacyconnector.core.UnloadQueue mcc$unloads = new org.kylebeep.legacyconnector.core.UnloadQueue();
    public Set<Long> chunksToUnload = mcc$unloads.asked();
    public boolean loadChunkOnProvideRequest = true;
    /** Phantom: redirected to {@link #mcc$get$currentChunkProvider}/{@link #mcc$set$currentChunkProvider}. */
    @Deprecated
    public IChunkProvider currentChunkProvider;
    private IChunkProvider mcc$generator;
    /** The loader of the dimension's saved chunks (its folder of region files). */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.IChunkLoader currentChunkLoader;

    /** Phantom: redirected to {@link #mcc$get$loadedChunks}. */
    @Deprecated
    public List loadedChunks;

    /**
     * Loaded chunks by {@code ChunkCoordIntPair.chunkXZ2Int} key (IC2's {@code Util.getLoadedChunk} reads it): answers from the
     * world without loading anything.
     */
    public legacyconnector.v1_7_10.net.minecraft.util.LongHashMap loadedChunkHashMap;

    public ChunkProviderServer(World world) {
        this.mcc$world = world;
        this.currentChunkLoader = mcc$loader(world);
        this.loadedChunkHashMap = new legacyconnector.v1_7_10.net.minecraft.util.LongHashMap() {
            @Override
            public Object getValueByKey(long key) {
                int x = (int) (key & 0xFFFFFFFFL);
                int z = (int) (key >>> 32);
                return mcc$world.chunkExists(x, z) ? mcc$world.mcc$chunkOrNull(x, z) : null;
            }

            @Override
            public boolean containsItem(long key) {
                return getValueByKey(key) != null;
            }
        };
    }

    /** A chunk provider over the world with its own loader and generator (mods' dummy providers). */
    public ChunkProviderServer(legacyconnector.v1_7_10.net.minecraft.world.WorldServer world,
            legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.IChunkLoader loader, IChunkProvider generator) {
        this(world);
        this.currentChunkLoader = loader;
        this.mcc$generator = generator;
    }

    /**
     * The world's chunk generator, which mods read to regenerate or inspect a chunk's original terrain (they call its {@code provideChunk},
     * {@code populate}, and pass it to {@code GameRegistry.generateWorld}). A legacy mod dimension's is the mod's own (set by its
     * {@code LegacyChunkGenerator}); every other server world gets, on first read, one answering with the level's own modern terrain.
     */
    public static IChunkProvider mcc$get$currentChunkProvider(ChunkProviderServer p) {
        if (p.mcc$generator == null) {
            var legacy = org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.legacyProviderOf(p.mcc$world);
            // creating the legacy generator may have installed it here already
            if (p.mcc$generator == null) {
                p.mcc$generator = legacy != null ? legacy
                        : org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyChunkGenerator.legacyGenerated(p.mcc$world) ? null
                        : org.kylebeep.legacyconnector.v1_7_10.bridge.VanillaChunkProvider1710.providerFor(p.mcc$world);
            }
        }
        return p.mcc$generator;
    }

    public static void mcc$set$currentChunkProvider(ChunkProviderServer p, IChunkProvider generator) {
        p.mcc$generator = generator;
    }

    /**
     * 1.7.10 passed the question on to the generator. A mod's own answers for its dimension; where the game generates, and its stand-in has no lists of its
     * own, the biome's list is the answer 1.7.10's generators gave (inside a witch hut or a fortress they named that structure's mobs, which are not known here).
     */
    @Override
    public List getPossibleCreatures(legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType type, int x, int y, int z) {
        IChunkProvider generator = mcc$get$currentChunkProvider(this);
        List list = generator == null || generator == this ? null : generator.getPossibleCreatures(type, x, y, z);
        if (list != null) return list;
        String name = generator == null ? "legacyconnector." : generator.getClass().getName();
        if (!name.startsWith("legacyconnector.") && !name.startsWith("org.kylebeep.")) return null;
        var biome = mcc$world.getBiomeGenForCoords(x, z);
        return biome == null ? null : biome.getSpawnableList(type);
    }

    /** The generator set so far, without creating one (the legacy dimension's generator installs its own while none is set). */
    public IChunkProvider mcc$generatorIfSet() {
        return mcc$generator;
    }

    /** The dimension folder's loader of a server world (null elsewhere). */
    private static legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.IChunkLoader mcc$loader(World world) {
        if (world == null || !(world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        try {
            var root = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
            return new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilChunkLoader(
                    net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(), root).toFile());
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Forge: loads the chunk now, from its save or by generating it; see {@link #loadChunk(int, int)}. */
    public Chunk originalLoadChunk(int x, int z) {
        return loadChunk(x, z);
    }

    /** The list of {@link #mcc$get$loadedChunks} and the tick and chunk count it was made at. */
    private List<Chunk> mcc$loaded;
    private long mcc$loadedAt;

    /**
     * 1.7.10's list of the loaded chunks (mods walk it every few ticks, and may read the field once per step of a loop, so it is made
     * again only in a new tick or when the number of chunks changed). Taking a chunk out of it unloads nothing; {@link #unloadQueuedChunks} takes out what it works off.
     */
    public static List mcc$get$loadedChunks(ChunkProviderServer p) {
        if (!(p.mcc$world.mcc$fullLevel() instanceof net.minecraft.server.level.ServerLevel level) || !level.getServer().isSameThread()) return new ArrayList();
        var source = level.getChunkSource();
        long at = (long) level.getServer().getTickCount() << 32 | source.getLoadedChunksCount();
        if (p.mcc$loaded == null || at != p.mcc$loadedAt) {
            List<Chunk> out = new ArrayList<>();
            for (var holder : source.chunkMap.getChunks()) {
                var pos = holder.getPos();
                if (source.getChunkNow(pos.x, pos.z) == null || p.mcc$isGone(level, pos.x, pos.z)) continue;
                Chunk chunk = p.mcc$world.mcc$chunkOrNull(pos.x, pos.z);
                if (chunk != null) out.add(chunk);
            }
            p.mcc$loaded = out;
            p.mcc$loadedAt = at;
        }
        return p.mcc$loaded;
    }

    public List func_152380_a() {
        return mcc$get$loadedChunks(this);
    }

    /** The chunks a mod's own chunk storage gave, which the game knows nothing of. */
    private final java.util.Map<Long, Chunk> mcc$ofLoader = new java.util.concurrent.ConcurrentHashMap<>();

    private boolean mcc$ownLoader() {
        return currentChunkLoader != null && !currentChunkLoader.getClass().getName().startsWith("legacyconnector.");
    }

    /** 1.7.10's {@code safeLoadChunk}: from a mod's own storage; null when the storage is the game's or has none. */
    private Chunk mcc$fromLoader(int x, int z) {
        if (!mcc$ownLoader() || currentChunkLoader instanceof legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.AnvilChunkLoader
                || mcc$world != null && mcc$world.chunkExists(x, z)) return null;
        // read from the disk and not in the world yet: 1.7.10 put it into its table right after the event of its data, and asks a loader only without one
        if (mcc$world != null && mcc$world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level
                && org.kylebeep.legacyconnector.core.ReadyChunks.told(level, x, z) != null) return null;
        long key = legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(x, z);
        Chunk chunk = mcc$ofLoader.get(key);
        if (chunk != null) return chunk;
        try {
            chunk = currentChunkLoader.loadChunk(mcc$world, x, z);
            if (chunk == null) return null;
            if (mcc$world != null) chunk.lastSaveTime = mcc$world.getTotalWorldTime();
            if (mcc$generator != null) mcc$generator.recreateStructures(x, z);
        } catch (Exception e) {
            LOG.error("Couldn't load chunk", e);
            return null;
        }
        mcc$ofLoader.put(key, chunk);
        chunk.onChunkLoad();
        return chunk;
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.7.10");

    private boolean mcc$isGone(net.minecraft.server.level.ServerLevel level, int x, int z) {
        return mcc$unloads.isGone(legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(x, z), level.getServer().getTickCount());
    }

    /** The chunk is loaded for a mod: it is not in line any more, and there again if it went in this tick. */
    private void mcc$comes(int x, int z) {
        mcc$worked = false;
        if (mcc$unloads.comes(legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(x, z))) mcc$loaded = null;
    }

    /** One chunk of the queue: from a mod's own storage it is saved there and gone; of the game's the layer's own hold ends, and the game unloads and saves it once nobody needs it. */
    private void mcc$unload(long key) {
        Chunk own = mcc$ofLoader.remove(key);
        if (own != null) {
            own.onChunkUnload();
            try {
                if (mcc$world != null) own.lastSaveTime = mcc$world.getTotalWorldTime();
                currentChunkLoader.saveChunk(mcc$world, own);
                currentChunkLoader.saveExtraChunkData(mcc$world, own);
            } catch (Exception e) {
                LOG.error("Couldn't save chunk", e);
            }
            return;
        }
        int x = (int) key, z = (int) (key >>> 32);
        if (mcc$world == null || !(mcc$world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) || !level.getServer().isSameThread()
                || level.getChunkSource().getChunkNow(x, z) == null) return;
        org.kylebeep.legacyconnector.core.ExplicitLoads.letGo(level, x, z);
        mcc$unloads.goes(key, level.getServer().getTickCount());
        if (mcc$loaded != null) mcc$loaded.removeIf(c -> c.xPosition == x && c.zPosition == z);
        mcc$workedAt = level.getServer().getTickCount();
        mcc$worked = true;
    }

    private boolean mcc$worked;
    private int mcc$workedAt;
    /** So long the game may take to let go of the last chunk. */
    private static final int MCC_LETTING_GO = 600;

    /**
     * Forge had a dimension unloaded when the last of its chunks went out of this queue. Here that is when the game has none of its chunks any more: a player, a ticket
     * of any kind or a modern mod that needs one of them has it stay. Never the overworld, and no dimension that keeps its spawn loaded. Asked in each tick.
     */
    public void mcc$lastChunkGone(net.minecraft.server.level.ServerLevel level) {
        if (!mcc$worked) return;
        if (level.dimension() == net.minecraft.world.level.Level.OVERWORLD || level.getServer().getTickCount() - mcc$workedAt > MCC_LETTING_GO
                || !org.kylebeep.legacyconnector.core.LevelUnloads.inside(level).isEmpty() || org.kylebeep.legacyconnector.core.LevelUnloads.hasTickets(level)) {
            mcc$worked = false;
            return;
        }
        if (level.getChunkSource().getLoadedChunksCount() > 0) return;
        mcc$worked = false;
        int dimension = World.mcc$get$provider(mcc$world).dimensionId;
        if (!legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.shouldLoadSpawn(dimension)) {
            legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.unloadWorld(dimension);
        }
    }

    /**
     * Works off up to a hundred chunks of {@link #chunksToUnload}, none that a chunk loading ticket holds; then a mod's own storage has its tick and the generator its
     * turn, as in 1.7.10. The generator of a dimension of the game's has its own ({@code LegacyChunkGenerator.unloadQueued}).
     */
    @Override
    public boolean unloadQueuedChunks() {
        if (mcc$world instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer server
                && legacyconnector.v1_7_10.net.minecraft.world.WorldServer.mcc$get$levelSaving(server)) return false;
        if (!chunksToUnload.isEmpty()) {
            List<Long> kept = new ArrayList<>();
            if (mcc$world != null) for (var at : mcc$world.getPersistentChunks().keySet()) {
                kept.add(legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(at.chunkXPos, at.chunkZPos));
            }
            mcc$unloads.work(kept, this::mcc$unload);
        }
        if (!mcc$ownLoader()) return false;
        currentChunkLoader.chunkTick();
        return mcc$generator != null && mcc$generator != this && mcc$generator.unloadQueuedChunks();
    }

    @Override
    public void saveExtraData() {
        if (mcc$ownLoader()) currentChunkLoader.saveExtraData();
    }

    /**
     * 1.7.10 had one table of chunks behind this question, {@code World.chunkExists} and every block read, so they agreed: a chunk whose terrain is made but
     * which the game has not finished reads as air and is not there. Only a mod that tidies what it keeps per chunk is told that the game still holds the
     * chunk, in whatever state: see {@link org.kylebeep.legacyconnector.v1_7_10.bridge.ChunkRecords1710}.
     */
    @Override
    public boolean chunkExists(int x, int z) {
        if (mcc$ownLoader() && mcc$ofLoader.containsKey(legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(x, z))) return true;
        return mcc$world.chunkExists(x, z)
                || mcc$world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level && org.kylebeep.legacyconnector.core.ReadyChunks.inMemory(level, x, z)
                && org.kylebeep.legacyconnector.v1_7_10.bridge.ChunkRecords1710.askedByTheirKeeper();
    }

    @Override
    public Chunk provideChunk(int x, int z) {
        // as in 1.7.10 this only reads a chunk that is there, and leaves it in line; one that went in this tick was loaded again
        if (mcc$world != null && mcc$world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level && mcc$isGone(level, x, z)) mcc$comes(x, z);
        Chunk own = mcc$fromLoader(x, z);
        return own != null ? own : mcc$fromGame(x, z);
    }

    private Chunk mcc$fromGame(int x, int z) {
        Chunk chunk = mcc$world.mcc$chunkOrNull(x, z);
        // 1.7.10's provideChunk never answered null: an unavailable chunk was the empty chunk (Mystcraft's generator dereferences it)
        return chunk != null ? chunk : new legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk(mcc$world, x, z);
    }

    /**
     * Loads the chunk now, from its save or by generating it. The layer generates and waits only inside one explicit action on the server thread
     * ({@link World#mcc$mayLoadChunks}: a teleporter, a command, a player's packet, the server's start). In a tick or another event a saved chunk is loaded; one that is not made
     * yet is the empty chunk for now, and the game makes it ({@link org.kylebeep.legacyconnector.core.ExplicitLoads}). A mod's own storage is asked first.
     */
    @Override
    public Chunk loadChunk(int x, int z) {
        mcc$comes(x, z);
        Chunk own = mcc$fromLoader(x, z); // a mod's own storage before the game's, once, as in 1.7.10
        if (own != null) return own;
        if (!World.mcc$inLoadScope() && mcc$world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            // what runs while the chunk loads is not part of a tile entity's tick
            org.kylebeep.legacyconnector.v1_7_10.bridge.TileTickReads.without(() -> {
                boolean inEvent = legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest.MCC_CHUNK_LOADING.get();
                if (!org.kylebeep.legacyconnector.core.ExplicitLoads.now(level, x, z, inEvent)) org.kylebeep.legacyconnector.core.ExplicitLoads.ask(level, x, z);
            });
        }
        Chunk chunk = mcc$fromGame(x, z);
        if (mcc$world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) org.kylebeep.legacyconnector.core.ExplicitLoads.whileStarting(level, x, z);
        return chunk;
    }

    /** Loads the chunk and runs the callback afterwards (1.7.10 did the loading on its IO thread; here the host's chunk cache answers at once). */
    public Chunk loadChunk(int x, int z, Runnable callback) {
        Chunk chunk = loadChunk(x, z);
        if (callback != null) callback.run();
        return chunk;
    }

    @Override
    public String makeString() {
        return "ServerChunkCache";
    }

    @Override
    public int getLoadedChunkCount() {
        if (!(mcc$world.mcc$fullLevel() instanceof net.minecraft.server.level.ServerLevel s)) return 0;
        return mcc$unloads.anyGone(s.getServer().getTickCount()) ? mcc$get$loadedChunks(this).size() : s.getChunkSource().getLoadedChunksCount();
    }

    /** Puts the chunk in line for {@link #unloadQueuedChunks}, but for those within 128 blocks of the spawn of a dimension that keeps its spawn loaded. */
    public void unloadChunksIfNotNearSpawn(int x, int z) {
        var provider = World.mcc$get$provider(mcc$world);
        if (provider != null && provider.canRespawnHere() && legacyconnector.v1_7_10.net.minecraftforge.common.DimensionManager.shouldLoadSpawn(provider.dimensionId)) {
            var spawn = mcc$world.getSpawnPoint();
            int dx = x * 16 + 8 - spawn.posX, dz = z * 16 + 8 - spawn.posZ;
            if (dx >= -128 && dx <= 128 && dz >= -128 && dz <= 128) return;
        }
        chunksToUnload.add(legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair.chunkXZ2Int(x, z));
    }

    public void unloadAllChunks() {
        for (Object o : mcc$get$loadedChunks(this)) {
            Chunk chunk = (Chunk) o;
            unloadChunksIfNotNearSpawn(chunk.xPosition, chunk.zPosition);
        }
    }

    /** Phantom: the server world of these chunks. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.WorldServer worldObj;

    public static legacyconnector.v1_7_10.net.minecraft.world.WorldServer mcc$get$worldObj(ChunkProviderServer e) {
        return e.mcc$world instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer w ? w : null;
    }
}
