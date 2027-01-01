package legacyconnector.v1_12_2.net.minecraft.world.gen;

import java.util.Collection;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.entity.EnumCreatureType;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.IChunkProvider;

/**
 * The chunks of a world as 1.12.2's server chunk provider. Only chunks the modern game has loaded (or is generating here) are
 * provided without loading: legacy code asks for chunks from tile entity ticks and world generators, where loading would wait for
 * the server thread. {@link #mcc$get$chunkGenerator} is the dimension's generator.
 */
public class ChunkProviderServer implements IChunkProvider {
    private final World mcc$world;
    /** Phantom: {@link #mcc$get$chunkGenerator}. */
    @Deprecated
    public IChunkGenerator chunkGenerator;
    private IChunkGenerator mcc$generator;

    /**
     * The generator given to this provider, else the one that makes the dimension's terrain, else (terrain by the modern game) the stand-in
     * the world provider answers: 1.12's field is never null, and mods read the generator's class and structure fields.
     */
    public static IChunkGenerator mcc$get$chunkGenerator(ChunkProviderServer p) {
        if (p.mcc$generator != null) return p.mcc$generator;
        if (!(p.access() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        try {
            if (level.getChunkSource().getGenerator() instanceof org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122 g) return g.legacyGenerator();
            return World.mcc$get$provider(p.mcc$world).createChunkGenerator();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    public static void mcc$set$chunkGenerator(ChunkProviderServer p, IChunkGenerator generator) {
        p.mcc$generator = generator;
    }

    public ChunkProviderServer(World world) {
        this.mcc$world = world;
        this.chunkLoader = mcc$chunkLoader(world);
    }

    /** 1.12's constructor: the chunk storage and generator a mod's own world brings (the loader is kept as given). */
    public ChunkProviderServer(legacyconnector.v1_12_2.net.minecraft.world.WorldServer world,
            legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.IChunkLoader loader, IChunkGenerator generator) {
        this.mcc$world = world;
        this.chunkLoader = loader != null ? loader : mcc$chunkLoader(world);
        this.mcc$generator = generator;
    }

    /** Phantom: redirected to {@link #mcc$get$world} (the server world of these chunks). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.WorldServer world;
    /**
     * Phantom: redirected to {@link #mcc$get$droppedChunks}: the chunk keys ({@code ChunkPos.asLong}) queued for unloading. The modern
     * game unloads chunks itself, so the set is a fresh empty one; what a mod adds to it unloads nothing.
     */
    @Deprecated
    public java.util.Set<Long> droppedChunks;

    public static legacyconnector.v1_12_2.net.minecraft.world.WorldServer mcc$get$world(ChunkProviderServer p) {
        return p.mcc$world instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer ws ? ws : null;
    }

    public static java.util.Set<Long> mcc$get$droppedChunks(ChunkProviderServer p) {
        return new java.util.HashSet<>();
    }

    /** The dimension's chunk storage (its region folder), read through the modern region files. */
    public final legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.IChunkLoader chunkLoader;

    private static legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.IChunkLoader mcc$chunkLoader(World world) {
        var level = world == null ? null : world.mcc$levelObject();
        java.io.File dir = new java.io.File(".");
        if (level instanceof net.minecraft.server.level.ServerLevel sl) {
            dir = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(sl.dimension(),
                    sl.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).toFile();
        }
        return new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.AnvilChunkLoader(dir, null);
    }

    private net.minecraft.world.level.LevelAccessor access() {
        return mcc$world == null ? null : mcc$world.mcc$access();
    }

    /** The chunks a mod's own chunk storage gave, which the game knows nothing of (1.12.2 kept them with all the others). */
    private final it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> mcc$ofLoader = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();

    /** Whether the storage is a mod's own: the provider then asks it, as 1.12.2's did; the game's saves are the game's. */
    private boolean mcc$ownLoader() {
        return chunkLoader != null && !chunkLoader.getClass().getName().startsWith("legacyconnector.");
    }

    /** {@code loadChunk} over a mod's own storage: a chunk that is not loaded comes from it, or there is none. */
    private Chunk mcc$fromLoader(int x, int z) {
        Chunk chunk = getLoadedChunk(x, z);
        if (chunk == null) chunk = mcc$told(x, z); // 1.12.2 put a chunk into its table right after the event of its data, and asks a loader only without one
        if (chunk != null) return chunk;
        try {
            chunk = chunkLoader.loadChunk(mcc$world, x, z);
            if (chunk != null) {
                if (mcc$world != null) chunk.setLastSaveTime(mcc$world.getTotalWorldTime());
                if (mcc$generator != null) mcc$generator.recreateStructures(chunk, x, z);
            }
        } catch (Exception e) {
            LOG.error("Couldn't load chunk", e);
            chunk = null;
        }
        if (chunk == null) return null;
        synchronized (mcc$ofLoader) {
            mcc$ofLoader.put(legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos.asLong(x, z), chunk);
        }
        chunk.onLoad();
        if (mcc$generator != null) chunk.populate(this, mcc$generator);
        return chunk;
    }

    /** Whether {@link #loadChunk} reads a mod's storage; one that extends the game's is read by the game, as its folder is the game's. */
    private boolean mcc$asksLoader() {
        return mcc$ownLoader() && !(chunkLoader instanceof legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.AnvilChunkLoader);
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/1.12.2");

    @Override
    public Chunk getLoadedChunk(int x, int z) {
        // while a mod's own chunk provider populates, a chunk 1.12 would have made later is not loaded yet
        if (access() instanceof net.minecraft.server.level.WorldGenRegion region
                && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.generatedBefore(region, x, z)) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.WorldEvents1122.refused(region.getLevel(), x, z);
            return null;
        }
        Chunk chunk = mcc$chunkInView(x, z);
        if (chunk != null || !mcc$asksLoader()) return chunk;
        synchronized (mcc$ofLoader) {
            return mcc$ofLoader.get(legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos.asLong(x, z));
        }
    }

    /** The chunk a late generator works on: read from the disk and not in the world yet. */
    private Chunk mcc$told(int x, int z) {
        var read = access() instanceof net.minecraft.server.level.ServerLevel sl ? org.kylebeep.legacyconnector.core.ReadyChunks.told(sl, x, z) : null;
        return read == null ? null : Chunk.mcc$of(mcc$world, read);
    }

    /** The chunk if this thread's level can serve it, in a generation region also one that has no terrain yet. */
    private Chunk mcc$chunkInView(int x, int z) {
        var access = access();
        if (access == null) return null;
        if (access instanceof net.minecraft.server.level.ServerLevel sl) {
            var chunk = org.kylebeep.legacyconnector.core.ReadyChunks.whole(sl, x, z);
            return chunk == null ? null : Chunk.mcc$of(mcc$world, chunk);
        }
        // a generation region throws for a chunk outside of it even when told not to require it; mods (structure planners) probe far around
        if (access instanceof net.minecraft.server.level.WorldGenRegion region && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x, z)) return null;
        var chunk = access.getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false);
        return chunk == null ? null : Chunk.mcc$of(mcc$world, chunk);
    }

    /**
     * The chunk if it is loaded, else an empty chunk view. 1.12 loaded and generated any chunk here; a synchronous load from a legacy
     * tick handler never completed on the modern server (even for chunks it was already generating) and froze it for good
     * (SRParasites' spawner picks random chunks around players every tick). Inside one explicit action it is loaded ({@link World#mcc$loadForAction}), and one
     * that a tick handler fetches in every tick is loaded and kept ({@link org.kylebeep.legacyconnector.core.ExplicitLoads#fetched}).
     */
    @Override
    public Chunk provideChunk(int x, int z) {
        if (access() instanceof net.minecraft.server.level.ServerLevel sl) {
            World.mcc$loadForAction(sl, x, z);
            if (World.mcc$notGenerating() && World.mcc$inChunkLoad.get() == null) org.kylebeep.legacyconnector.core.ExplicitLoads.fetched(sl, x, z);
        }
        Chunk loaded = mcc$chunkInView(x, z);
        if (loaded != null) return loaded;
        if ((loaded = mcc$told(x, z)) != null) return loaded;
        if (mcc$asksLoader() && (loaded = mcc$fromLoader(x, z)) != null) return loaded;
        // Mods probe the same unloaded chunks again and again (an explosion that walks a whole radius asks per block), and a mod that writes into a
        // stand-in reads its blocks back: the most recent ones are kept. One nobody wrote to has no block buffer.
        long key = legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos.asLong(x, z);
        // a generation step has its own: what one generator writes past its region is not there for the next one, which another thread may run first
        var kept = access() instanceof net.minecraft.world.level.WorldGenLevel step && !(step instanceof net.minecraft.world.level.Level)
                ? STEP_STAND_INS.view(step, r -> new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>()) : mcc$standIns;
        synchronized (kept) {
            Chunk stand = kept.get(key);
            if (stand == null) {
                stand = new Chunk(mcc$world, x, z);
                kept.put(key, stand);
                if (kept.size() > 64) kept.remove(kept.firstLongKey());
            }
            return stand;
        }
    }

    private final it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<Chunk> mcc$standIns = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();
    private static final org.kylebeep.legacyconnector.core.worldgen.ThreadRegion<it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<Chunk>> STEP_STAND_INS =
            new org.kylebeep.legacyconnector.core.worldgen.ThreadRegion<>();

    /** This thread's generation step is over ({@code WorldBridge1122.mcc$releaseRegion}). */
    public static void mcc$releaseStep() {
        STEP_STAND_INS.remove();
    }

    /**
     * The chunk, loaded from its save if need be; null for one that was never made, as in 1.12.2 (only {@link #provideChunk} generated). A saved one that cannot be
     * loaded at once is asked for and there a little later ({@link org.kylebeep.legacyconnector.core.ExplicitLoads}).
     */
    public Chunk loadChunk(int x, int z) {
        if (mcc$asksLoader()) return mcc$fromLoader(x, z);
        if (access() instanceof net.minecraft.server.level.ServerLevel sl) {
            // an action loads it too, but not one that was never made: loadChunk answered null for that, provideChunk made it
            if (org.kylebeep.legacyconnector.core.worldgen.LegacySearches.inAction() && org.kylebeep.legacyconnector.core.SavedChunks.has(sl, x, z)) World.mcc$loadForAction(sl, x, z);
            if (World.mcc$notGenerating()) {
                // what runs while the chunk loads is not part of a tile entity's tick
                org.kylebeep.legacyconnector.core.TileTickReads.without(() -> {
                    if (org.kylebeep.legacyconnector.core.ExplicitLoads.now(sl, x, z, World.mcc$inChunkLoad.get() != null)) org.kylebeep.legacyconnector.core.ExplicitLoads.whileStarting(sl, x, z);
                    else if (org.kylebeep.legacyconnector.core.SavedChunks.has(sl, x, z)) org.kylebeep.legacyconnector.core.ExplicitLoads.ask(sl, x, z);
                });
            }
        }
        return mcc$chunkInView(x, z);
    }

    /** Forge's loading with a callback: the chunk is looked up now and the callback runs once it is there (1.12.2 could queue it). */
    public Chunk loadChunk(int x, int z, Runnable runnable) {
        Chunk chunk = loadChunk(x, z);
        if (runnable != null) runnable.run();
        return chunk;
    }

    /** Phantom field: {@link #mcc$get$loadedChunks}. */
    @Deprecated
    public it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> loadedChunks;

    /**
     * loadedChunks: the loaded chunks by packed position. A lookup (what mods do: {@code loadedChunks.get(ChunkPos.asLong(x, z))}, per rad
     * source per tick for NTM's radiation) asks the chunk map for that one chunk; only iterating the map takes a snapshot of all of them.
     * Changes to it are not loads or unloads; a chunk taken out of it stays out for this tick.
     */
    public static it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> mcc$get$loadedChunks(ChunkProviderServer p) {
        var level = p.mcc$world == null ? null : p.mcc$world.mcc$levelObject();
        return new it.unimi.dsi.fastutil.longs.AbstractLong2ObjectMap<Chunk>() {
            private boolean out(long key) {
                return level != null && org.kylebeep.legacyconnector.core.TakenThisTick.isOut(level, level, key);
            }

            private it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> snapshot() {
                it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> out = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
                for (Chunk c : p.getLoadedChunks()) {
                    long key = legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos.asLong(c.x, c.z);
                    if (!out(key)) out.put(key, c);
                }
                return out;
            }

            @Override
            public Chunk get(long key) {
                return out(key) ? null : p.getLoadedChunk((int) (key & 4294967295L), (int) (key >> 32 & 4294967295L));
            }

            @Override
            public boolean containsKey(long key) {
                return get(key) != null;
            }

            /** As many as a walk shows: the game's own count has the chunks at the border of the view as well. */
            @Override
            public int size() {
                return snapshot().size();
            }

            @Override
            public Chunk remove(long key) {
                Chunk chunk = get(key);
                if (chunk != null && level != null) org.kylebeep.legacyconnector.core.TakenThisTick.take(level, level, key);
                return chunk;
            }

            @Override
            public Chunk put(long key, Chunk chunk) {
                Chunk before = get(key);
                if (level != null) org.kylebeep.legacyconnector.core.TakenThisTick.putBack(level, key);
                return before;
            }

            @Override
            public void clear() {
                for (long key : snapshot().keySet().toLongArray()) remove(key);
            }

            @Override
            public it.unimi.dsi.fastutil.objects.ObjectSet<it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry<Chunk>> long2ObjectEntrySet() {
                var all = snapshot();
                var outer = this;
                return new it.unimi.dsi.fastutil.objects.AbstractObjectSet<>() {
                    @Override
                    public it.unimi.dsi.fastutil.objects.ObjectIterator<it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry<Chunk>> iterator() {
                        var walk = all.long2ObjectEntrySet().iterator();
                        return new it.unimi.dsi.fastutil.objects.ObjectIterator<>() {
                            private long last;

                            @Override
                            public boolean hasNext() {
                                return walk.hasNext();
                            }

                            @Override
                            public it.unimi.dsi.fastutil.longs.Long2ObjectMap.Entry<Chunk> next() {
                                var e = walk.next();
                                last = e.getLongKey();
                                return e;
                            }

                            @Override
                            public void remove() {
                                walk.remove();
                                outer.remove(last);
                            }
                        };
                    }

                    @Override
                    public int size() {
                        return all.size();
                    }
                };
            }
        };
    }

    public static void mcc$set$loadedChunks(ChunkProviderServer p, it.unimi.dsi.fastutil.longs.Long2ObjectMap<Chunk> v) {
        // the modern chunk map owns the loaded chunks
    }

    /** 1.8, unnamed there: the loaded chunks as a list (a copy: the original handed out its own). */
    public List<Chunk> func_152380_a() {
        return new java.util.ArrayList<>(getLoadedChunks());
    }

    public Collection<Chunk> getLoadedChunks() {
        List<Chunk> out = new java.util.ArrayList<>();
        if (access() instanceof net.minecraft.server.level.ServerLevel sl) {
            for (var holder : sl.getChunkSource().chunkMap.getChunks()) {
                var chunk = holder.getTickingChunk();
                if (chunk != null) out.add(Chunk.mcc$of(mcc$world, chunk));
            }
            org.kylebeep.legacyconnector.core.ExtraChunks.forEach(sl, chunk -> out.add(Chunk.mcc$of(mcc$world, chunk))); // ship plots
        }
        return out;
    }

    public void queueUnload(Chunk chunk) {
    }

    public void queueUnloadAll() {
    }

    /** The game saves its chunks itself; a mod's own storage is given them as 1.12.2 did, those that need it, 24 at a time unless all are asked for. */
    public boolean saveChunks(boolean all) {
        if (!mcc$ownLoader()) return true;
        List<Chunk> chunks = new java.util.ArrayList<>(getLoadedChunks());
        synchronized (mcc$ofLoader) {
            chunks.addAll(mcc$ofLoader.values());
        }
        int saved = 0;
        for (Chunk chunk : chunks) {
            if (all) saveChunkExtraData(chunk);
            if (!chunk.needsSaving(all)) continue;
            saveChunkData(chunk);
            // the game's own chunk stays marked: the game has yet to save it
            if (++saved == 24 && !all) return false;
        }
        return true;
    }

    public void flushToDisk() {
        if (mcc$ownLoader()) chunkLoader.flush();
        if (mcc$world == null) return;
        if (mcc$world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            // Wait for pending chunk IO without scheduling a second full chunk save.
            level.getChunkSource().chunkMap.flushWorker();
        }
    }

    /** Writes a chunk to disk (mods call it by reflection after they replaced chunk data): the chunk is marked for the next save. */
    private void saveChunkData(Chunk chunk) {
        if (chunk == null) return;
        if (!mcc$ownLoader()) {
            chunk.setModified(true);
            return;
        }
        try {
            if (mcc$world != null) chunk.setLastSaveTime(mcc$world.getTotalWorldTime());
            chunkLoader.saveChunk(mcc$world, chunk);
        } catch (java.io.IOException e) {
            LOG.error("Couldn't save chunk", e);
        } catch (legacyconnector.v1_12_2.net.minecraft.world.MinecraftException e) {
            LOG.error("Couldn't save chunk; already in use by another instance of Minecraft?", e);
        }
    }

    /** The extra data of a chunk (empty in the anvil format): saved with the chunk. */
    private void saveChunkExtraData(Chunk chunk) {
        if (chunk == null || !mcc$ownLoader()) return;
        try {
            chunkLoader.saveExtraChunkData(mcc$world, chunk);
        } catch (Exception e) {
            LOG.error("Couldn't save entities", e);
        }
    }

    @Override
    public boolean tick() {
        if (mcc$ownLoader() && !(mcc$world instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer server
                && legacyconnector.v1_12_2.net.minecraft.world.WorldServer.mcc$get$disableLevelSaving(server))) chunkLoader.chunkTick();
        return false;
    }

    public boolean canSave() {
        return true;
    }

    @Override
    public String makeString() {
        return "ServerChunkCache: " + getLoadedChunkCount();
    }

    public List<legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
        if (mcc$generator != null) return mcc$generator.getPossibleCreatures(type, pos);
        var biome = mcc$world.getBiome(pos);
        return biome == null ? new java.util.ArrayList<>() : biome.getSpawnableList(type);
    }

    /** Asks the generator, as 1.12.2 did; where the game's own generator makes the land, the structures it knows answer. */
    public BlockPos getNearestStructurePos(World w, String structureName, BlockPos position, boolean findUnexplored) {
        if (mcc$generator != null) return mcc$generator.getNearestStructurePos(w, structureName, position, findUnexplored);
        return w == null ? null : w.findNearestStructure(structureName, position, findUnexplored);
    }

    public boolean isInsideStructure(World w, String structureName, BlockPos pos) {
        if (mcc$generator != null) return mcc$generator.isInsideStructure(w, structureName, pos);
        if (access() instanceof net.minecraft.server.level.ServerLevel level
                && level.getChunkSource().getGenerator() instanceof org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122 hosted) {
            IChunkGenerator generator = hosted.legacyGenerator();
            if (generator != null && generator.isInsideStructure(w, structureName, pos)) return true;
        }
        return org.kylebeep.legacyconnector.v1_12_2.bridge.Structures1122.inside(w, structureName, pos);
    }

    public int getLoadedChunkCount() {
        return access() instanceof net.minecraft.server.level.ServerLevel sl ? sl.getChunkSource().getLoadedChunksCount() : 0;
    }

    public boolean chunkExists(int x, int z) {
        var access = access();
        if (access instanceof net.minecraft.server.level.ServerLevel sl) return org.kylebeep.legacyconnector.core.ReadyChunks.whole(sl, x, z) != null;
        return org.kylebeep.legacyconnector.core.worldgen.RegionChunks.generatedBefore(access, x, z);
    }

    @Override
    public boolean isChunkGeneratedAt(int x, int z) {
        if (chunkExists(x, z)) return true;
        if (mcc$ownLoader()) return mcc$asksLoader() && getLoadedChunk(x, z) != null || chunkLoader.isChunkGeneratedAt(x, z);
        return access() instanceof net.minecraft.server.level.ServerLevel sl && org.kylebeep.legacyconnector.core.SavedChunks.has(sl, x, z);
    }
}
