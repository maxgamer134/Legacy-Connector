package legacyconnector.v1_12_2.net.minecraft.world.chunk.storage;

import java.io.File;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;

/**
 * 1.12.2 Anvil chunk storage of a dimension folder. The modern game loads and saves chunks itself, so loading answers with a view
 * of the loaded chunk and saving marks it for the game's save; the static entity helpers create entities from saved NBT (with
 * their passengers) and add them to a world, as 1.12's structure and spawner code used them.
 */
public class AnvilChunkLoader implements IChunkLoader {
    public final File chunkSaveLocation;
    /** The data fixer the loader was made with (the game's own loader upgrades chunk data). */
    private final legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer fixer;

    /**
     * Up to 1.11: the positions of the chunks whose data is being written. A mod that copies the world folder waits until the set is empty. The game's own
     * storage threads write the chunks now and show no such list, so asking for the size waits for them; nothing is left to write then, and the set is empty.
     */
    private final java.util.Set<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos> pendingAnvilChunksCoordinates = new java.util.AbstractSet<>() {
        @Override
        public int size() {
            mcc$awaitWrites();
            return 0;
        }

        @Override
        public java.util.Iterator<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos> iterator() {
            mcc$awaitWrites();
            return java.util.Collections.emptyIterator();
        }
    };

    /** 1.12: the chunks whose data is not written yet, by position. Empty for the same reason, once the game's storage threads have written theirs. */
    private final java.util.Map<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos, NBTTagCompound> chunksToSave = new java.util.AbstractMap<>() {
        @Override
        public java.util.Set<java.util.Map.Entry<legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos, NBTTagCompound>> entrySet() {
            mcc$awaitWrites();
            return new java.util.HashSet<>();
        }
    };

    /** Waits until the storage threads of every loaded dimension have written what they were given (a loader knows its folder, not its dimension). */
    private static void mcc$awaitWrites() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        for (var level : server.getAllLevels()) level.getChunkSource().chunkMap.flushWorker();
    }

    public AnvilChunkLoader(File chunkSaveLocationIn, legacyconnector.v1_12_2.net.minecraft.util.datafix.DataFixer dataFixerIn) {
        this.chunkSaveLocation = chunkSaveLocationIn;
        this.fixer = dataFixerIn;
    }

    @Override
    public Chunk loadChunk(World worldIn, int x, int z) {
        if (worldIn == null || worldIn.mcc$liveLevel() == null || !worldIn.isChunkGeneratedAt(x, z)) return null;
        return worldIn.getChunk(x, z);
    }

    /** Forge: loads the chunk if it is saved (the modern game loads it); index 0 the chunk, 1 the data it was read from, which a mod hands on in the loading event it posts. */
    public Object[] loadChunk__Async(World worldIn, int x, int z) {
        Chunk c = loadChunk(worldIn, x, z);
        if (c == null) return null;
        return new Object[] {c, mcc$isFolderOf(worldIn) && worldIn.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level
                ? new NBTTagCompound(org.kylebeep.legacyconnector.core.ChunkLevelTag.saved(level, x, z)) : new NBTTagCompound()};
    }

    /** Forge: the entities and block entities of a chunk read by {@link #loadChunk__Async}. The game has made them with the chunk. */
    public void loadEntities(World worldIn, NBTTagCompound tag, Chunk chunk) {
    }

    /** Whether the chunk was made: the world knows it for its own folder (also chunks not written yet), else the region files say. */
    public boolean chunkExists(World world, int x, int z) {
        return mcc$isFolderOf(world) ? world.isChunkGeneratedAt(x, z) : isChunkGeneratedAt(x, z);
    }

    private boolean mcc$isFolderOf(World world) {
        if (world == null || !(world.mcc$liveLevel() instanceof net.minecraft.server.level.ServerLevel level)) return false;
        try {
            var root = level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
            File own = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(), root).toFile();
            return own.getCanonicalFile().equals(org.kylebeep.legacyconnector.core.SaveFolders.storageOf(chunkSaveLocation).getCanonicalFile());
        } catch (java.io.IOException | RuntimeException e) {
            return false;
        }
    }

    @Override
    public boolean isChunkGeneratedAt(int x, int z) {
        return RegionFileCache.chunkExists(chunkSaveLocation, x, z);
    }

    @Override
    public void saveChunk(World worldIn, Chunk chunkIn) {
        if (chunkIn != null) chunkIn.markDirty();
    }

    /**
     * Gives a chunk's data to be written into this loader's folder. The original queued it for its storage thread; here it is written before the call
     * returns, so there is nothing to wait for. A folder of the running world is left to the game ({@link RegionFile#getChunkDataOutputStream}).
     */
    protected void addChunkToPending(legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos pos, NBTTagCompound compound) {
        try {
            var out = RegionFileCache.getChunkOutputStream(chunkSaveLocation, pos.x, pos.z);
            legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.write(compound, (java.io.DataOutput) out);
            out.close(); // stores the chunk: not after a failure, which would leave half a chunk in the file
        } catch (java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/World").error("Failed to save chunk", e);
        }
    }

    @Override
    public void saveExtraChunkData(World worldIn, Chunk chunkIn) {
    }

    @Override
    public void chunkTick() {
    }

    @Override
    public void flush() {
    }

    public int getPendingSaveCount() {
        return 0;
    }

    /** An entity (and its passengers) from saved NBT, positioned at x, y, z; spawned into the world when {@code attemptSpawn}. */
    public static Entity readWorldEntityPos(NBTTagCompound compound, World worldIn, double x, double y, double z, boolean attemptSpawn) {
        Entity entity = createEntityFromNBT(compound, worldIn);
        if (entity == null) return null;
        if (entity.mcc$entity != null) {
            entity.mcc$entity.moveTo(x, y, z, entity.mcc$entity.getYRot(), entity.mcc$entity.getXRot());
            for (var passenger : entity.mcc$entity.getIndirectPassengers()) passenger.moveTo(x, y, z, passenger.getYRot(), passenger.getXRot());
        }
        if (attemptSpawn) spawnEntity(entity, worldIn);
        return entity;
    }

    /** An entity (and its passengers) from saved NBT at its saved position; spawned into the world when {@code spawn}. */
    public static Entity readWorldEntity(NBTTagCompound compound, World worldIn, boolean spawn) {
        Entity entity = createEntityFromNBT(compound, worldIn);
        if (entity != null && spawn) spawnEntity(entity, worldIn);
        return entity;
    }

    /** An entity of a chunk's saved entity list: created from its NBT and, with a chunk, added to the world. */
    public static Entity readChunkEntity(NBTTagCompound compound, World worldIn, Chunk chunkIn) {
        Entity entity = createEntityFromNBT(compound, worldIn);
        if (entity != null && chunkIn != null) spawnEntity(entity, worldIn);
        return entity;
    }

    protected static Entity createEntityFromNBT(NBTTagCompound compound, World worldIn) {
        var level = worldIn == null ? null : worldIn.mcc$level();
        if (level == null || compound == null || !(compound.mcc$modern() instanceof net.minecraft.nbt.CompoundTag tag)) return null;
        try {
            var created = net.minecraft.world.entity.EntityType.loadEntityRecursive(legacyconnector.v1_12_2.net.minecraft.entity.EntityList.mcc$presentIds(tag), level, e -> e);
            return org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(created);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Adds an entity and its passengers to the world (in a generation region, to the region). */
    public static void spawnEntity(Entity entityIn, World worldIn) {
        if (entityIn == null || entityIn.mcc$entity == null || worldIn == null) return;
        var modern = entityIn.mcc$entity;
        var access = worldIn.mcc$access();
        if (access instanceof net.minecraft.world.level.ServerLevelAccessor server) {
            server.addFreshEntityWithPassengers(modern);
        } else if (worldIn.spawnEntity(entityIn)) {
            for (var p : modern.getPassengers()) worldIn.spawnEntity(org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(p));
        }
    }
}
