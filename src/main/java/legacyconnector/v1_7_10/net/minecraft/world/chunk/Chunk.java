package legacyconnector.v1_7_10.net.minecraft.world.chunk;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * 1.7.10 chunk: a view of a modern chunk through its world (block, metadata and tile entity access by local
 * coordinates, biome ids per column, the modified flag).
 */
public class Chunk implements org.kylebeep.legacyconnector.core.ChunkViewAnchor.View, legacyconnector.v1_7_10.com.falsepattern.endlessids.mixin.helpers.ChunkBiomeHook {
    public final int xPosition;
    public final int zPosition;
    /** Phantom: redirected to {@link #mcc$get$worldObj}/{@link #mcc$set$worldObj} (inside a generation step the world of its region answers). */
    @Deprecated
    public World worldObj;
    private World mcc$world;
    /** Phantom: redirected to {@link #mcc$get$isChunkLoaded}/{@link #mcc$set$isChunkLoaded} (a kept view must notice that its chunk is gone). */
    @Deprecated
    public boolean isChunkLoaded;
    /** What {@code isChunkLoaded} was set to on a chunk that stands for none of the world: false until something loads it, as in the original. */
    private boolean mcc$loaded;
    /** Phantom: redirected to {@link #mcc$get$isTerrainPopulated}/{@link #mcc$set$isTerrainPopulated} (a chunk the game is still making is not populated). */
    @Deprecated
    public boolean isTerrainPopulated;
    /** What {@code isTerrainPopulated} was set to; null while nobody has set it. */
    private Boolean mcc$populated;
    public boolean isLightPopulated = true;
    /** Phantom: redirected to {@link #mcc$get$isModified}/{@link #mcc$set$isModified} (setting it saves edited biomes). */
    @Deprecated
    public boolean isModified;
    private boolean mcc$modified;
    public boolean hasEntities;
    /** Phantom: redirected to {@link #mcc$get$chunkTileEntityMap} (a world chunk's tile entities live in its block entities). */
    @Deprecated
    public Map<Object, TileEntity> chunkTileEntityMap;
    private final Map<Object, TileEntity> mcc$tiles = new HashMap<>();

    /**
     * 1.7.10's map of the chunk's tile entities. A generator's chunk has its own; for a world chunk it is a live view of the block entities
     * (IC2 walks it on ChunkWatchEvent.Watch to send every tile its initial data: with an empty map no client ever received any): what a mod puts in
     * or takes out is put into or taken out of the chunk.
     */
    public static Map<Object, TileEntity> mcc$get$chunkTileEntityMap(Chunk c) {
        if (c.mcc$blocks != null || c.modern == null || c.mcc$world == null) return c.mcc$tiles;
        if (c.mcc$liveTiles == null) c.mcc$liveTiles = org.kylebeep.legacyconnector.core.LiveMaps.map(c::mcc$tileSnapshot, c::mcc$putTile, c::mcc$dropTile);
        return c.mcc$liveTiles;
    }

    private Map<Object, TileEntity> mcc$liveTiles;

    private void mcc$putTile(Object at, TileEntity te) {
        if (te == null) mcc$dropTile(at);
        else if (org.kylebeep.legacyconnector.core.ArrivingChunks.isRead(mcc$source())) {
            if (at instanceof legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition p && org.kylebeep.legacyconnector.core.ArrivingChunks.tile(mcc$source(), mcc$at(p))
                    instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity host) host.arriveWith(te);
        } else if (at instanceof legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition p) setBlockTileEntityInChunk(p.chunkPosX, p.chunkPosY, p.chunkPosZ, te);
    }

    /** From the chunk itself, not through the world: that asks the chunk source, which blocks for a chunk on its way out. */
    private void mcc$dropTile(Object at) {
        if (at instanceof legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition p
                && !org.kylebeep.legacyconnector.core.ArrivingChunks.takeTile(mcc$source(), mcc$at(p))) mcc$source().removeBlockEntity(mcc$at(p));
    }

    private net.minecraft.core.BlockPos mcc$at(legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition p) {
        return new net.minecraft.core.BlockPos(wx(p.chunkPosX), p.chunkPosY, wz(p.chunkPosZ));
    }

    /** A chunk fetched through the chunk source is an ImposterProtoChunk around the loaded chunk, which lists no block entities itself. */
    private net.minecraft.world.level.chunk.ChunkAccess mcc$source() {
        var modern = this.modern;
        return modern instanceof net.minecraft.world.level.chunk.ImposterProtoChunk imposter ? imposter.getWrapped() : modern;
    }

    private Map<Object, TileEntity> mcc$tileSnapshot() {
        Chunk c = this;
        Map<Object, TileEntity> out = new HashMap<>();
        net.minecraft.world.level.chunk.ChunkAccess source = org.kylebeep.legacyconnector.core.ArrivingChunks.withTiles(mcc$source());
        for (var pos : source.getBlockEntitiesPos()) {
            // read from the chunk itself: World.getTileEntity asks the chunk source, which blocks the server thread for good when this runs in
            // ChunkEvent.Unload (ComputerCraft's handler walks the map) and the chunk is on its way out
            var blockEntity = source.getBlockEntity(pos);
            TileEntity te;
            if (blockEntity instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity legacy) {
                te = legacy.legacy(c.mcc$at());
            } else if (blockEntity != null && org.kylebeep.legacyconnector.core.ArrivingChunks.isRead(source)) {
                // the world would be asked for this very chunk
                te = org.kylebeep.legacyconnector.core.ArrivingChunks.shows(source, blockEntity) ? org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.viewOf(blockEntity) : null;
                if (te != null && te.worldObj == null) te.setWorldObj(c.mcc$at());
            } else if (c.mcc$at().mcc$level() instanceof net.minecraft.world.level.Level live
                    && live.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null) {
                te = c.mcc$at().getTileEntity(pos.getX(), pos.getY(), pos.getZ());
            } else {
                te = null;
            }
            if (te != null) out.put(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(pos.getX() & 15, pos.getY(), pos.getZ() & 15), te);
        }
        return out;
    }
    /** Phantom: the entities in this chunk by 16 blocks of height; of a chunk of the world a snapshot. */
    @Deprecated
    public List<Object>[] entityLists;
    /** What was added to a chunk that is not in the world. */
    @SuppressWarnings("unchecked")
    private List<Object>[] mcc$ownEntities = new List[16];
    /** Phantom: the height of every column (z * 16 + x), a snapshot. */
    @Deprecated
    public int[] heightMap;
    /** Phantom: where rain and snow land in every column, a snapshot. */
    @Deprecated
    public int[] precipitationHeightMap;
    public boolean[] updateSkylightColumns = new boolean[256];
    /** Phantom: the lowest of the column heights. */
    @Deprecated
    public int heightMapMinimum;

    private boolean mcc$ofWorld() {
        return mcc$blocks == null && modern != null && mcc$world != null;
    }

    /** Which of the sixteen lists an entity at {@code y} is in; the first and the last take what is below and above. */
    private static int mcc$listOf(double y) {
        return Math.max(0, Math.min(15, (int) Math.floor(y / 16.0D)));
    }

    public static List<Object>[] mcc$get$entityLists(Chunk c) {
        if (!c.mcc$ofWorld()) return c.mcc$ownEntities;
        @SuppressWarnings("unchecked")
        List<Object>[] out = new List[16];
        for (int i = 0; i < 16; i++) out[i] = new ArrayList<>();
        var box = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(c.xPosition << 4, -4096.0D, c.zPosition << 4, (c.xPosition << 4) + 16, 4096.0D, (c.zPosition << 4) + 16);
        for (Object o : c.mcc$at().getEntitiesWithinAABB(legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, box)) {
            if (o instanceof legacyconnector.v1_7_10.net.minecraft.entity.Entity e && c.mcc$holds(e)) {
                out[mcc$listOf(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(e))].add(e);
            }
        }
        return out;
    }

    public static void mcc$set$entityLists(Chunk c, List<Object>[] lists) {
        c.mcc$ownEntities = lists;
    }

    private boolean mcc$holds(legacyconnector.v1_7_10.net.minecraft.entity.Entity e) {
        return legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e)) >> 4 == xPosition
                && legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e)) >> 4 == zPosition;
    }

    private int[] mcc$ownHeights;

    /** For a view nobody else has: its height map is this one, whatever stands in the chunk. */
    public int[] mcc$ownHeights() {
        if (mcc$ownHeights == null) mcc$ownHeights = new int[256];
        return mcc$ownHeights;
    }

    /** For a chunk that is not of the world: a mod built it, and its height fields are its own. */
    private org.kylebeep.legacyconnector.core.worldgen.OwnHeights mcc$built;

    private org.kylebeep.legacyconnector.core.worldgen.OwnHeights mcc$built() {
        if (mcc$built != null) return mcc$built;
        return mcc$built = new org.kylebeep.legacyconnector.core.worldgen.OwnHeights(new org.kylebeep.legacyconnector.core.worldgen.OwnHeights.Blocks() {
            private Block at(int x, int y, int z) {
                return mcc$blocks == null ? null : mcc$blocks[index(x, y, z)];
            }

            @Override
            public int height() {
                return mcc$height;
            }

            @Override
            public boolean isAir(int x, int y, int z) {
                Block block = at(x, y, z);
                return block == null || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
            }

            @Override
            public boolean dimsLight(int x, int y, int z) {
                Block block = at(x, y, z);
                return block != null && block.getLightOpacity() != 0;
            }

            @Override
            public boolean stopsRain(int x, int y, int z) {
                Block block = at(x, y, z);
                return block != null && (block.getMaterial().blocksMovement() || block.getMaterial().isLiquid());
            }

            @Override
            public void collect() {
                mcc$mergeStorage();
            }
        }, 1);
    }

    public static int[] mcc$get$heightMap(Chunk c) {
        if (c.mcc$ownHeights != null) return c.mcc$ownHeights;
        if (!c.mcc$ofWorld()) return c.mcc$built().heights();
        int[] out = new int[256];
        for (int i = 0; i < 256; i++) out[i] = c.getHeightValue(i & 15, i >> 4);
        return out;
    }

    /** In a chunk of the world the game keeps the heights itself, with every block that is set. */
    public static void mcc$set$heightMap(Chunk c, int[] heights) {
        if (!c.mcc$ofWorld()) c.mcc$built().heights(heights);
    }

    public static int[] mcc$get$precipitationHeightMap(Chunk c) {
        if (!c.mcc$ofWorld()) return c.mcc$built().rain();
        int[] out = new int[256];
        for (int i = 0; i < 256; i++) out[i] = c.getPrecipitationHeight(i & 15, i >> 4);
        return out;
    }

    public static void mcc$set$precipitationHeightMap(Chunk c, int[] heights) {
        if (!c.mcc$ofWorld()) c.mcc$built().rain(heights);
    }

    public static int mcc$get$heightMapMinimum(Chunk c) {
        if (!c.mcc$ofWorld()) return c.mcc$built().lowest();
        int lowest = Integer.MAX_VALUE;
        for (int i = 0; i < 256; i++) lowest = Math.min(lowest, c.getHeightValue(i & 15, i >> 4));
        return lowest;
    }

    public static void mcc$set$heightMapMinimum(Chunk c, int lowest) {
        if (!c.mcc$ofWorld()) c.mcc$built().lowest(lowest);
    }

    public static boolean isLit;
    public boolean sendUpdates;
    public boolean isGapLightingUpdated;
    public int queuedLightChecks = 4096;
    public long lastSaveTime;
    public long inhabitedTime;

    /** Phantom: redirected to {@link #mcc$get$storageArrays}. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] storageArrays;

    public static legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] mcc$get$storageArrays(Chunk c) {
        return c.getBlockStorageArray();
    }

    /** Changes once: when the generated chunk becomes a loaded one ({@link #mcc$promoted}). */
    private volatile ChunkAccess modern;
    /** The chunk's one object ({@link #mcc$of}), which a generator and the server thread have in their hands at once. */
    private boolean mcc$shared;
    /** Array mode (a chunk a mod's generator builds): blocks as x << 12 | z << 8 | y, metadata by the same index. */
    private Block[] mcc$blocks;
    private byte[] mcc$meta;
    private byte[] mcc$biomes;
    /** For a live chunk: the biome ids {@link #getBiomeArray} handed out, to find the entries a mod changed. */
    private byte[] mcc$biomesRead;
    /** This view was handed out again after another chunk's: its biomes are read anew before they are used. */
    private boolean mcc$biomesOld;
    /** The same three for {@link #getBiomeShortArray}, the ids of a pack whose mods have biomes above 255. */
    private short[] mcc$wide, mcc$wideRead;
    private boolean mcc$wideOld;

    /**
     * The world hands this view out again after it handed out another one. Biomes can change without a word to the layer (/fillbiome, another mod), so
     * the array a mod gets then holds what the chunk holds now, as that of a new view would; it stays the same array object, and an entry the mod
     * changed and has not marked as modified yet stays changed.
     */
    public void mcc$askedAgain() {
        if (mcc$biomesRead != null) mcc$biomesOld = true;
        if (mcc$wideRead != null) mcc$wideOld = true;
    }

    /** Brings {@code shown} up to {@code now} except where it was edited (differs from {@code read}); {@code read} becomes {@code now}. */
    static void mcc$refresh(byte[] shown, byte[] read, byte[] now) {
        for (int i = 0; i < now.length; i++) {
            if (i < shown.length && shown[i] == read[i]) shown[i] = now[i];
            read[i] = now[i];
        }
    }

    public static boolean mcc$get$isChunkLoaded(Chunk c) {
        if (c.modern == null) return c.mcc$loaded;
        return org.kylebeep.legacyconnector.core.LoadedChunks.loaded(c.mcc$world != null && c.mcc$world.mcc$levelObject() instanceof net.minecraft.world.level.Level level ? level : null, c.modern);
    }

    /** The game keeps the flag of a chunk of the world itself. */
    public static void mcc$set$isChunkLoaded(Chunk c, boolean loaded) {
        c.mcc$loaded = loaded;
    }

    /**
     * 1.7.10 populated a chunk of its world as soon as the neighbours were there, all on the server thread: whoever read the flag of a chunk could read the
     * chunk. The game makes its chunks on other threads and in steps, and {@code World.getBlock} answers air for one that is not finished: such a
     * chunk is not populated then. Inside a generation step the chunks within its reach are, as a generator reads them. The empty chunk and a
     * chunk that a mod builds are not populated until somebody says so (the original's constructor left the flag alone).
     */
    public static boolean mcc$get$isTerrainPopulated(Chunk c) {
        boolean step = c.mcc$world != null && c.mcc$at().mcc$level() != null && !(c.mcc$at().mcc$level() instanceof net.minecraft.world.level.Level);
        if (!step && c.modern instanceof net.minecraft.world.level.chunk.ProtoChunk && !(c.modern instanceof net.minecraft.world.level.chunk.ImposterProtoChunk)
                && !(c.mcc$world != null && c.mcc$world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level
                        && World.mcc$chunkReady(level, c.xPosition, c.zPosition))) return false;
        if (c.mcc$populated != null) return c.mcc$populated;
        return c.mcc$blocks == null && (c.modern != null || step);
    }

    public static void mcc$set$isTerrainPopulated(Chunk c, boolean populated) {
        c.mcc$populated = populated;
    }

    public static boolean mcc$get$isModified(Chunk c) {
        // the chunk's object lives as long as the chunk: the game clears the mark of a loaded one when it is saved
        return c.modern instanceof net.minecraft.world.level.chunk.LevelChunk whole ? whole.isUnsaved() : c.mcc$modified;
    }

    /** Mods edit {@code getBiomeArray()} in place and then set {@code isModified} (Biome Wand): the edits reach the world here. */
    public static void mcc$set$isModified(Chunk c, boolean modified) {
        c.mcc$modified = modified;
        if (!modified) return;
        // one that is only read yet is marked when the mod's callback is over
        if (c.mcc$world == null || !org.kylebeep.legacyconnector.core.LateWrites.marked(c.mcc$world.mcc$levelObject(), c.xPosition, c.zPosition)) {
            if (c.modern != null) c.modern.setUnsaved(true);
        }
        c.mcc$flushBiomes();
    }

    /** While set on a thread, {@code new Chunk(world, x, z)} builds a detached array chunk (a generator's new chunk). */
    private static final ThreadLocal<Boolean> DETACHED = new ThreadLocal<>();

    public static void mcc$beginDetached() {
        DETACHED.set(Boolean.TRUE);
    }

    public static void mcc$endDetached() {
        DETACHED.remove();
    }

    public Chunk(World world, int x, int z) {
        this(world, x, z, null);
        // also the chunk of a mod's own stand-in world that stands for no level (it has nowhere else to keep its blocks)
        if (DETACHED.get() != null || (world != null && getClass() == Chunk.class && world.mcc$levelObject() == null)) {
            // 1.7.10's fresh chunk: empty storage the generator fills (directly or through ExtendedBlockStorage).
            this.mcc$blocks = new Block[65536];
            this.mcc$meta = new byte[65536];
            this.mcc$height = 256;
            this.isLightPopulated = false;
        }
    }

    /**
     * 1.7.10 compared the objects, and there is one for a chunk ({@link #mcc$of}): a chunk that is loaded again is another one, and what a mod kept under the old one
     * is not found. Only the views a mod's own world makes anew for each question are equal when they show the same chunk.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        return o instanceof Chunk c && modern != null && c.modern == modern && c.mcc$world == mcc$world;
    }

    @Override
    public int hashCode() {
        return modern == null ? System.identityHashCode(this) : (xPosition * 31 + zPosition) * 31 + System.identityHashCode(mcc$world);
    }

    /** A view nobody else has; the chunk's own object is {@link #mcc$of}. */
    public Chunk(World world, ChunkAccess modern) {
        this(world, modern.getPos().x, modern.getPos().z, modern);
    }

    /**
     * The chunk's legacy object: one from its generator to its unload, as in 1.7.10 ({@link org.kylebeep.legacyconnector.core.ChunkViewAnchor}). It belongs to the level's
     * world, also when a generation region asks for it.
     */
    public static Chunk mcc$of(World world, ChunkAccess access) {
        if (access == null) return null;
        var level = world == null ? null : world.mcc$levelObject();
        var chunk = org.kylebeep.legacyconnector.core.ChunkViewAnchor.chunkOf(access);
        // of no level, or of another one than its own (a copy of a level a mod draws from): nobody else's object
        if (level == null || chunk instanceof net.minecraft.world.level.chunk.LevelChunk whole && whole.getLevel() != level) return new Chunk(world, chunk);
        if (!(chunk instanceof org.kylebeep.legacyconnector.core.ChunkViewAnchor anchor)) return new Chunk(world, access);
        int version = org.kylebeep.legacyconnector.core.ChunkViewAnchor.V1_7_10;
        if (anchor.mcc$anchoredView(version) instanceof Chunk known
                && (known.mcc$world == world || world.mcc$ofRegion())) {
            known.mcc$askedAgain();
            return known;
        }
        World home = World.mcc$wrap(level);
        if (world != home && !world.mcc$ofRegion()) return new Chunk(world, chunk); // a mod's own world over the level: its chunks name it
        return (Chunk) org.kylebeep.legacyconnector.core.ChunkViewAnchor.view(chunk, version, of -> {
            Chunk made = new Chunk(home, of);
            made.mcc$shared = true;
            return made;
        });
    }

    @Override
    public void mcc$promoted(ChunkAccess whole) {
        synchronized (this) {
            mcc$biomes = null; // the loaded chunk's arrays are read from it
            mcc$biomesRead = null;
            mcc$biomesOld = false;
            mcc$wide = null;
            mcc$wideRead = null;
            mcc$wideOld = false;
            mcc$populated = null; // what was said of the land while it was made is over: it is done now
            modern = whole;
        }
    }

    /** The world of the level, also while this thread generates: what an event about the chunk names. */
    public World mcc$home() {
        return mcc$world;
    }

    /** The world this thread may use: inside a generation step on the chunk's level the one of its region, for the level itself would have to be waited for. */
    private World mcc$at() {
        return !mcc$shared ? mcc$world : World.mcc$generating(mcc$world);
    }

    public static World mcc$get$worldObj(Chunk c) {
        return c.mcc$at();
    }

    public static void mcc$set$worldObj(Chunk c, World world) {
        c.mcc$world = world;
    }

    /** A chunk of column arrays without metadata (the nether generator's 128-high chunks). */
    /** 1.6.4 and earlier: the generator's byte array of block ids (x << 12 | z << 8 | y, like the Block array), metadata separate. */
    public Chunk(World world, byte[] ids, int x, int z) {
        this(world, ids, null, x, z);
    }

    public Chunk(World world, byte[] ids, byte[] meta, int x, int z) {
        this(world, mcc$blocksOf(ids), meta, x, z);
    }

    /**
     * 1.5.2 ids went up to 4095, so a generator may hand over its block ids as shorts. Their layout is the one of the chunk's storage segments,
     * {@code y << 8 | z << 4 | x} (Tropicraft's generator), not the byte array's column-major one: the arrays are re-ordered into ours.
     */
    public Chunk(World world, short[] ids, byte[] meta, int x, int z) {
        this(world, mcc$columnMajor(ids), meta == null ? null : mcc$columnMajor(meta), x, z);
    }

    private static Block[] mcc$columnMajor(short[] ids) {
        int height = Math.max(1, ids.length / 256);
        Block[] out = new Block[ids.length];
        for (int y = 0; y < height; y++) {
            for (int zz = 0; zz < 16; zz++) {
                for (int xx = 0; xx < 16; xx++) {
                    int id = ids[y << 8 | zz << 4 | xx] & 0xFFFF;
                    Block block = id == 0 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : legacyconnector.v1_6_4.net.minecraft.util.Ids.block(id);
                    out[(xx * 16 + zz) * height + y] = block == null ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : block;
                }
            }
        }
        return out;
    }

    private static byte[] mcc$columnMajor(byte[] meta) {
        int height = Math.max(1, meta.length / 256);
        byte[] out = new byte[meta.length];
        for (int y = 0; y < height; y++)
            for (int zz = 0; zz < 16; zz++)
                for (int xx = 0; xx < 16; xx++) out[(xx * 16 + zz) * height + y] = meta[y << 8 | zz << 4 | xx];
        return out;
    }

    private static Block[] mcc$blocksOf(byte[] ids) {
        Block[] out = new Block[ids.length];
        for (int i = 0; i < ids.length; i++) {
            int id = ids[i] & 0xFF;
            out[i] = id == 0 ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : legacyconnector.v1_6_4.net.minecraft.util.Ids.block(id);
            if (out[i] == null) out[i] = legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        }
        return out;
    }

    public Chunk(World world, Block[] blocks, int x, int z) {
        this(world, blocks, null, x, z);
    }



    private static Block[] mcc$blocksOfIds(byte[] ids) {
        Block[] blocks = new Block[ids.length];
        for (int i = 0; i < ids.length; i++) {
            int id = ids[i] & 0xFF;
            if (id != 0) blocks[i] = Block.getBlockById(id);
        }
        return blocks;
    }

    /** A chunk of 256-high column arrays, as legacy terrain generators build them. */
    public Chunk(World world, Block[] blocks, byte[] meta, int x, int z) {
        this(world, x, z, null);
        // 1.7.10's constructor copied the arrays into its storage at once: a provider that builds every chunk in one reused array (Realistic World Gen) must not
        // see an earlier chunk change under it when the next one is generated
        this.mcc$blocks = blocks.clone();
        this.mcc$height = Math.max(1, blocks.length / 256);
        this.mcc$meta = meta == null ? new byte[blocks.length] : meta.clone();
        // ... and only what is not air: a generator's leftover metadata at air never reached the chunk
        for (int i = 0; meta != null && i < mcc$meta.length && i < blocks.length; i++)
            if (mcc$meta[i] != 0 && (blocks[i] == null || blocks[i] == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air)) mcc$meta[i] = 0;
        this.isLightPopulated = false;
    }

    public boolean mcc$hasArrays() {
        return mcc$blocks != null;
    }

    public Block[] mcc$blocks() {
        mcc$mergeStorage();
        return mcc$blocks;
    }

    public byte[] mcc$meta() {
        mcc$mergeStorage();
        return mcc$meta;
    }

    /** Sections a generator made with {@code new ExtendedBlockStorage} and stored in {@link #getBlockStorageArray()} become part of the arrays. */
    private void mcc$mergeStorage() {
        if (mcc$storage == null || mcc$blocks == null) return;
        for (var s : mcc$storage) {
            if (s != null && s.mcc$standalone()) s.mcc$mergeInto(mcc$blocks, mcc$meta);
        }
    }

    /** Column height of an array chunk: the arrays hold (x * 16 + z) * height + y (vanilla 256, some mods' 128). */
    private int mcc$height = 256;

    public int mcc$arrayHeight() {
        return mcc$height;
    }

    private int index(int x, int y, int z) {
        return ((x & 15) * 16 + (z & 15)) * mcc$height + y;
    }

    private Chunk(World world, int x, int z, ChunkAccess modern) {
        this.mcc$world = world;
        this.xPosition = x;
        this.zPosition = z;
        this.modern = modern;
        for (int i = 0; i < 16; i++) mcc$ownEntities[i] = new ArrayList<>();
    }

    public ChunkAccess mcc$modern() {
        return modern;
    }

    /** The chunk of a mod's own world, which no level of the game stands behind: its blocks and tile entities are here or nowhere. */
    private boolean mcc$alone() {
        return modern == null && mcc$world != null && mcc$world.mcc$ownWorld();
    }

    /** The light a mod wrote into a chunk of its own world. */
    private java.util.Map<Integer, Integer> mcc$light;

    private static int mcc$lightAt(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
        return type.ordinal() << 16 | y << 8 | (z & 15) << 4 | x & 15;
    }

    /** A chunk that holds its tile entities itself: one of a mod's own world, or one a generator is making, which the world does not have yet. */
    private boolean mcc$keepsTiles() {
        return mcc$blocks != null || mcc$alone();
    }

    /** Room for the blocks of a chunk that has none yet (a mod's own chunk class; see the constructor). */
    private void mcc$storage() {
        if (mcc$blocks != null) return;
        mcc$blocks = new Block[65536];
        mcc$meta = new byte[65536];
        mcc$height = 256;
    }

    private int wx(int x) {
        return (xPosition << 4) + (x & 15);
    }

    private int wz(int z) {
        return (zPosition << 4) + (z & 15);
    }

    public boolean isAtLocation(int x, int z) {
        return x == xPosition && z == zPosition;
    }

    /**
     * The state of a block of a loaded client chunk read straight from the chunk (no level lookups, no per-call world logic), or
     * null when the generic path must answer (detached or server chunks, the bedrock row, heights outside the legacy range).
     * Radar and map mods scan whole chunks block by block every tick; 1.6.4 answered from arrays, the level lookups of
     * {@code World.getBlock} made Crafting Dead's minimap cost most of the frame.
     */
    public net.minecraft.world.level.block.state.BlockState mcc$clientState(int x, int y, int z) {
        if (mcc$blocks != null || y < 1 || y > 255) return null;
        var live = mcc$liveChunk();
        // isClientSide, not the client level class: a dedicated server refuses (and logs) every load of that class
        if (live == null || !live.getLevel().isClientSide() || live.getMinBuildHeight() > y || live.getMaxBuildHeight() <= y) return null;
        return org.kylebeep.legacyconnector.core.ChunkBlocks.at(live, wx(x), y, wz(z));
    }

    /**
     * The server twin of {@link #mcc$clientState}: a block of a loaded server chunk read straight from the chunk's own section, or null
     * where the generic path must answer (detached chunks, chunks still being generated, deep passes, the bedrock row, heights outside
     * the legacy range). {@code World.getBlock} does a chunk-cache lookup, a thread check and the generation rules per call; a mod that
     * walks whole chunks (Mystcraft's chunk profiler reads all 65536 blocks of every chunk of an age on its own thread, and a save waits
     * for it) paid that per block.
     */
    private net.minecraft.world.level.block.state.BlockState mcc$serverState(int x, int y, int z) {
        // y == 0 is answered here too (getBlock applies the bedrock-row rule): a chunk handed to another thread after its generation
        // (Mystcraft's profiler queue) must not fall back to the generation region, which is gone by then and throws
        var modern = this.modern; // it may become a loaded chunk meanwhile
        if (mcc$blocks != null || modern == null || y < 0 || y > 255) return null;
        // a full chunk of a server level, or the chunk still being generated (a proto chunk: there are none on a client)
        var live = mcc$liveOf(modern);
        if (live != null ? live.getLevel().isClientSide() : !(modern instanceof net.minecraft.world.level.chunk.ProtoChunk)) return null;
        if (modern.getMinBuildHeight() > y || modern.getMaxBuildHeight() <= y) return null;
        if (legacyconnector.v1_7_10.net.minecraft.world.World.mcc$inDeepPass()) return null;
        if (live == null) {
            // a proto chunk past what the generation region writes: a block placed there is a deferred write, not in the proto chunk yet
            // (OreSpawn's giant trees write logs, then their metadata, through the chunk's storage; the metadata write read air back)
            var pending = mcc$at().mcc$pendingFarWrite(wx(x), y, wz(z));
            if (pending != null) return pending;
        }
        return org.kylebeep.legacyconnector.core.ChunkBlocks.at(live != null ? live : modern, wx(x), y, wz(z));
    }

    /** {@link #mcc$clientState} on a client, {@link #mcc$serverState} on a server. */
    private net.minecraft.world.level.block.state.BlockState mcc$directState(int x, int y, int z) {
        var s = mcc$clientState(x, y, z);
        return s != null ? s : mcc$serverState(x, y, z);
    }

    public Block getBlock(int x, int y, int z) {
        var fast = mcc$directState(x, y, z);
        if (fast != null) {
            // 1.7.10's overworld always had bedrock at y=0 (World.getBlock: mcc$bedrockFloor)
            if (x == 0 && y == 0 && z == 0 && xPosition == 0 && zPosition == 0 && fast.isAir() && modern.getMinBuildHeight() < 0) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.bedrock;
            return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(fast);
        }
        if (mcc$blocks != null) {
            if (y < 0 || y >= mcc$height) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
            Block b = mcc$blocks[index(x, y, z)];
            return b == null ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : b;
        }
        if (mcc$alone()) return legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        return mcc$at().getBlock(wx(x), y, wz(z));
    }

    public int getBlockMetadata(int x, int y, int z) {
        var fast = mcc$directState(x, y, z);
        if (fast != null) return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(fast);
        if (mcc$blocks != null) return y < 0 || y >= mcc$height ? 0 : mcc$meta[index(x, y, z)] & 15;
        if (mcc$alone()) return 0;
        return mcc$at().getBlockMetadata(wx(x), y, wz(z));
    }

    public boolean setBlockMetadata(int x, int y, int z, int meta) {
        if (mcc$alone()) mcc$storage();
        if (mcc$blocks != null) {
            if (y < 0 || y >= mcc$height) return false;
            mcc$meta[index(x, y, z)] = (byte) meta;
            return true;
        }
        return World.mcc$ownSetMetadata(mcc$at(), wx(x), y, wz(z), meta, 2);
    }

    /**
     * A write straight into this chunk's storage ({@code ExtendedBlockStorage}): {@code block} null keeps the block, {@code meta} below zero keeps the
     * metadata. 1.7.10 changed the section array only; see {@link org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites}. Falls back to an
     * ordinary block change without neighbour updates where that shortcut does not apply.
     */
    public void mcc$rawStorageWrite(int x, int y, int z, Block block, int meta) {
        if (mcc$blocks != null) {
            if (y < 0 || y >= mcc$height) return;
            mcc$built().raw(y);
            int i = index(x, y, z);
            if (block != null) mcc$blocks[i] = block;
            if (meta >= 0) mcc$meta[i] = (byte) meta;
            return;
        }
        var loaded = mcc$liveChunk();
        if (loaded != null && loaded.getLevel() instanceof net.minecraft.server.level.ServerLevel sl && sl.getServer().isSameThread()) {
            // the loaded chunk's own state: no world lookup to read the half of the block the write keeps
            var p = new net.minecraft.core.BlockPos(wx(x), y, wz(z));
            if (!sl.isOutsideBuildHeight(p)) {
                var old = loaded.getBlockState(p);
                Block b = block != null ? block : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyBlock(old);
                int m = meta >= 0 ? meta : org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.legacyMeta(old);
                if (org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites.write(sl, loaded, p, old,
                        org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(b, m))) return;
            }
        }
        if (block == null && !(mcc$at().mcc$level() instanceof net.minecraft.world.level.Level)) {
            // a metadata-only write during generation changes the metadata of whatever stands there then, also a block a write before it
            // left queued past the region (as 1.7.10's storage kept the block id): never a write of the block read back now
            World.mcc$ownSetMetadata(mcc$at(), wx(x), y, wz(z), meta, 2);
            return;
        }
        Block b = block != null ? block : getBlock(x, y, z);
        int m = meta >= 0 ? meta : getBlockMetadata(x, y, z);
        if (mcc$at().mcc$level() instanceof net.minecraft.world.level.Level live) {
            var p = new net.minecraft.core.BlockPos(wx(x), y, wz(z));
            if (org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites.write(live,
                    p, org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(b, m))) return;
        }
        World.mcc$ownSetBlock(mcc$at(), wx(x), y, wz(z), b, m, 2);
    }

    public boolean func_150807_a(int x, int y, int z, Block block, int meta) {
        if (mcc$alone()) return mcc$setAlone(x & 15, y, z & 15, block == null ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : block, meta);
        return mcc$setPlain(x, y, z, block, meta);
    }

    private boolean mcc$setPlain(int x, int y, int z, Block block, int meta) {
        if (mcc$blocks != null) {
            if (y < 0 || y >= mcc$height) return false;
            int i = index(x, y, z);
            Block old = mcc$blocks[i] == null ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : mcc$blocks[i];
            var change = mcc$built().placing(x & 15, y, z & 15, block == null || block == legacyconnector.v1_7_10.net.minecraft.init.Blocks.air, old == block && (mcc$meta[i] & 15) == meta);
            mcc$blocks[i] = block;
            mcc$meta[i] = (byte) meta;
            mcc$built().placed(x & 15, y, z & 15, change);
            return true;
        }
        return World.mcc$ownSetBlock(mcc$at(), wx(x), y, wz(z), block, meta, 2);
    }

    /** The sections 1.7.10 had made so far, of a chunk in a mod's own world: one is made by the first block put in it. */
    private int mcc$opened;

    private boolean mcc$opens(int section) {
        if ((mcc$opened & 1 << section) != 0) return false;
        mcc$opened |= 1 << section;
        for (int y = section << 4; y < (section + 1) << 4; y++) {
            for (int i = 0; i < 256; i++) {
                Block there = mcc$blocks[index(i & 15, y, i >> 4)];
                if (there != null && there != legacyconnector.v1_7_10.net.minecraft.init.Blocks.air) return false; // the mod filled it itself
            }
        }
        return true;
    }

    /** 1.7.10's whole write: in a mod's own world nobody else tells the blocks that they go and come, or makes their tile entities. */
    private boolean mcc$setAlone(int x, int y, int z, Block block, int meta) {
        mcc$storage();
        if (y < 0 || y >= mcc$height) return false;
        Block old = getBlock(x, y, z);
        int oldMeta = getBlockMetadata(x, y, z);
        if (old == block && oldMeta == meta) return false;
        boolean opens = mcc$opens(y >> 4), above = opens && y >= getHeightValue(x, z);
        int gx = wx(x), gz = wz(z);
        boolean remote = mcc$at().isRemote;
        if (!remote) old.onBlockPreDestroy(mcc$at(), gx, y, gz, oldMeta);
        mcc$setPlain(x, y, z, block, meta);
        var key = new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x, y, z);
        if (!remote) {
            old.breakBlock(mcc$at(), gx, y, gz, old, oldMeta);
            TileEntity te = mcc$tiles.get(key);
            if (te != null && te.shouldRefresh(old, getBlock(x, y, z), oldMeta, getBlockMetadata(x, y, z), mcc$at(), gx, y, gz)) removeTileEntity(x, y, z);
        } else if (old.hasTileEntity(oldMeta)) {
            TileEntity te = mcc$tiles.get(key);
            if (te != null && te.shouldRefresh(old, block, oldMeta, meta, mcc$at(), gx, y, gz)) mcc$at().removeTileEntity(gx, y, gz);
        }
        if (getBlock(x, y, z) != block) return false; // the old block put something else here
        setBlockMetadata(x, y, z, meta);
        if (above) generateSkylightMap();
        if (!remote) block.onBlockAdded(mcc$at(), gx, y, gz);
        if (block.hasTileEntity(meta)) {
            TileEntity te = func_150806_e(x, y, z);
            if (te != null) {
                te.updateContainingBlockInfo();
                te.blockMetadata = meta;
            }
        }
        mcc$modified = true;
        return true;
    }

    public int getHeightValue(int x, int z) {
        if (mcc$blocks != null || mcc$alone()) return mcc$built().height(x & 15, z & 15);
        return mcc$at().mcc$heightIn(modern, wx(x), wz(z));
    }

    public int getTopFilledSegment() {
        if (mcc$blocks != null) {
            mcc$mergeStorage();
            return mcc$built().topSection();
        }
        if (modern == null) return 0;
        int top = modern.getHighestFilledSectionIndex();
        // 1.7.10 had no sections below 0, and spawners draw a height up to the answer + 16
        return top < 0 ? 0 : Math.max(0, modern.getSectionYFromSectionIndex(top) << 4);
    }

    /**
     * Legacy biome id per column (z << 4 | x), from the modern biomes at the surface. For a live chunk the same array is
     * returned on every call, and changes a mod writes into it are applied by {@link #setChunkModified} or {@code isModified = true}.
     */
    public byte[] getBiomeArray() {
        byte[] held = mcc$biomes; // the chunk's promotion takes the one of a generated chunk away
        if (held != null) {
            byte[] read = mcc$biomesRead;
            if (mcc$biomesOld && read != null) {
                mcc$biomesOld = false;
                mcc$refresh(held, read, currentBiomeIds());
            }
            return held;
        }
        if (mcc$blocks != null) {
            // as the old chunk's constructor left it: 255 is "not set", such a column is asked of the chunk manager
            byte[] unset = new byte[256];
            java.util.Arrays.fill(unset, (byte) -1);
            return mcc$biomes = unset;
        }
        byte[] ids = currentBiomeIds();
        if (mcc$liveChunk() != null) {
            mcc$biomes = ids;
            mcc$biomesRead = ids.clone();
        }
        return ids;
    }

    /** The biome array a generator gave its chunk, null when it never touched it. */
    public byte[] mcc$ownBiomes() {
        return mcc$blocks == null ? null : mcc$biomes;
    }

    /** The whole biome ids a generator gave its chunk, -1 for a column without one; null when it never touched them. */
    public int[] mcc$ownBiomeIds() {
        if (mcc$blocks == null || mcc$biomes == null && mcc$wide == null) return null;
        int[] ids = new int[256];
        for (int i = 0; i < 256; i++) ids[i] = mcc$columnBiome(i);
        return ids;
    }

    /** Whether the generator wrote whole ids, not only the lower byte of each. */
    public boolean mcc$ownWholeIds() {
        return mcc$blocks != null && mcc$wide != null;
    }

    /**
     * {@link #getBiomeArray} with whole ids. The two arrays show the same columns: what a mod writes into either reaches the world, and the chunk a
     * generator builds answers from this one where it is set. A new chunk's columns are unset (-1).
     */
    @Override
    public short[] getBiomeShortArray() {
        short[] held = mcc$wide;
        if (held != null) {
            short[] read = mcc$wideRead;
            if (mcc$wideOld && read != null) {
                mcc$wideOld = false;
                short[] now = mcc$wideIds();
                for (int i = 0; i < 256; i++) {
                    if (i < held.length && held[i] == read[i]) held[i] = now[i];
                    read[i] = now[i];
                }
            }
            return held;
        }
        if (mcc$blocks != null) {
            mcc$wide = new short[256];
            for (int i = 0; i < 256; i++) mcc$wide[i] = mcc$biomes == null || mcc$biomes[i] == -1 ? -1 : (short) (mcc$biomes[i] & 255);
            return mcc$wide;
        }
        short[] ids = mcc$wideIds();
        if (mcc$liveChunk() != null) {
            mcc$wide = ids;
            mcc$wideRead = ids.clone();
        }
        return ids;
    }

    @Override
    public void setBiomeShortArray(short[] biomes) {
        synchronized (this) { // not beside the promotion, which takes it away again
            if (mcc$liveChunk() == null) {
                mcc$wideOld = false;
                mcc$wide = biomes;
                return;
            }
        }
        if (mcc$wideRead == null || mcc$wideOld) mcc$wideRead = mcc$wideIds();
        mcc$wideOld = false;
        mcc$wide = biomes;
        mcc$flushBiomes();
    }

    /** A column of a chunk the layer's own generators build. */
    public void mcc$setBiomeId(int column, int id) {
        getBiomeArray()[column] = (byte) id;
        if (mcc$wide != null || id > 255) getBiomeShortArray()[column] = (short) id;
    }

    /** The biome id of a column of a chunk with arrays, -1 where none is set. */
    private int mcc$columnBiome(int i) {
        if (mcc$wide != null && mcc$wide[i] != -1) return mcc$wide[i] & 0xFFFF;
        if (mcc$wide != null && mcc$biomes == null) return -1;
        int id = getBiomeArray()[i] & 255;
        return id == 255 ? -1 : id;
    }

    /** The loaded chunk behind this view (a full chunk handed out as a proto chunk is wrapped in an ImposterProtoChunk). */
    private net.minecraft.world.level.chunk.LevelChunk mcc$liveChunk() {
        return mcc$liveOf(modern);
    }

    private static net.minecraft.world.level.chunk.LevelChunk mcc$liveOf(ChunkAccess modern) {
        if (modern instanceof net.minecraft.world.level.chunk.LevelChunk c) return c;
        if (modern instanceof net.minecraft.world.level.chunk.ImposterProtoChunk p) return p.getWrapped();
        return null;
    }

    /** Not through the world provider: one that names biomes itself may read this very array, as vanilla's own answer did (1.7.10's chunk never asked it either). */
    private short[] mcc$wideIds() {
        short[] ids = new short[256];
        World world = mcc$at();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = wx(x), wz = wz(z);
                var biome = world.getBiomeGenForCoordsBody(wx, wz);
                ids[z << 4 | x] = (short) (biome == null ? 1 : biome.biomeID);
            }
        }
        return ids;
    }

    private byte[] currentBiomeIds() {
        return mcc$low(mcc$wideIds());
    }

    private static byte[] mcc$low(short[] ids) {
        byte[] out = new byte[ids.length];
        for (int i = 0; i < out.length; i++) out[i] = (byte) ids[i];
        return out;
    }

    public void setBiomeArray(byte[] biomes) {
        synchronized (this) { // not beside the promotion, which takes it away again
            if (mcc$liveChunk() == null) {
                mcc$biomesOld = false;
                mcc$biomes = biomes;
                return;
            }
        }
        if (mcc$biomesRead == null || mcc$biomesOld) mcc$biomesRead = currentBiomeIds();
        mcc$biomesOld = false;
        this.mcc$biomes = biomes;
        mcc$flushBiomes();
    }

    /**
     * Writes the columns whose legacy biome id changed into the modern chunk (every 4x4x4 biome cell that holds a changed
     * column, over the full height, the way /fillbiome does); the players watching the chunk get the new biomes at the end of the tick.
     */
    private void mcc$flushBiomes() {
        var chunk = mcc$liveChunk();
        boolean low = mcc$biomes != null && mcc$biomesRead != null, wide = mcc$wide != null && mcc$wideRead != null;
        if (chunk == null || !low && !wide) return;
        if (!(chunk.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        var registry = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        @SuppressWarnings("unchecked")
        net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>[] cells = new net.minecraft.core.Holder[16];
        boolean any = false;
        for (int i = 0; i < 256; i++) {
            int changed;
            if (wide && mcc$wide[i] != mcc$wideRead[i]) changed = mcc$wide[i] & 0xFFFF;
            else if (low && mcc$biomes[i] != mcc$biomesRead[i]) changed = mcc$biomes[i] & 255;
            else continue;
            if (wide) mcc$wide[i] = (short) changed; // each array shows what was written into the other
            if (low) mcc$biomes[i] = (byte) changed;
            var legacy = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiome(changed);
            var id = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyEntitySpawns.modernBiome(legacy);
            if (id == null) continue;
            var holder = registry.getHolder(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id));
            if (holder.isEmpty()) continue;
            int x = i & 15, z = i >> 4;
            cells[(z >> 2) << 2 | (x >> 2)] = holder.get();
            any = true;
        }
        if (low) mcc$biomesRead = mcc$biomes.clone();
        if (wide) mcc$wideRead = mcc$wide.clone();
        if (!any) return;
        org.kylebeep.legacyconnector.v1_7_10.bridge.ChunkBiomes1710.write(level, chunk, cells);
    }

    /**
     * The biome of a column (local coordinates): a generator's chunk answers from its biome array, filling an unset (255) entry from the
     * chunk manager as 1.7.10 did; a world chunk answers from the world.
     */
    public legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase getBiomeGenForWorldCoords(int x, int z,
            legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager chunkManager) {
        // a chunk without blocks or biomes of its own (an empty one) asks the world for this column; the array for it was all 256, made for each question
        if (mcc$blocks != null || modern == null && (mcc$biomes != null || mcc$wide != null || mcc$world == null)) {
            int i = (z & 15) << 4 | (x & 15);
            int id = mcc$columnBiome(i);
            if (id < 0 && chunkManager != null) {
                var biome = chunkManager.getBiomeGenAt(wx(x), wz(z));
                if (biome != null) {
                    mcc$setBiomeId(i, biome.biomeID);
                    return biome;
                }
            }
            if (id >= 0 && id < legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiomeGenArray().length
                    && legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiomeGenArray()[id] != null) {
                return legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.getBiomeGenArray()[id];
            }
            if (chunkManager != null) {
                var biome = chunkManager.getBiomeGenAt(wx(x), wz(z));
                if (biome != null) return biome;
            }
            return legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        }
        return mcc$at().getBiomeGenForCoordsBody(wx(x), wz(z));
    }

    public TileEntity func_150806_e(int x, int y, int z) {
        if (modern != null && org.kylebeep.legacyconnector.core.ArrivingChunks.isRead(mcc$source())) {
            return mcc$get$chunkTileEntityMap(this).get(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, y, z & 15));
        }
        if (mcc$keepsTiles()) {
            mcc$mergeStorage();
            var key = new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, y, z & 15);
            TileEntity te = mcc$tiles.get(key);
            if (te != null && te.isInvalid()) {
                mcc$tiles.remove(key);
                te = null;
            }
            if (te != null) return te;
            Block block = getBlock(x, y, z);
            int meta = getBlockMetadata(x, y, z);
            if (!block.hasTileEntity(meta)) return null;
            te = block.createTileEntity(mcc$at(), meta);
            if (te == null && mcc$alone()) {
                te = org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.ownTile(block, meta, new net.minecraft.core.BlockPos(wx(x), y, wz(z)));
            }
            if (mcc$alone()) mcc$at().setTileEntity(wx(x), y, wz(z), te);
            else if (te != null) setBlockTileEntityInChunk(x, y, z, te); // the world would load this very chunk for it
            return te;
        }
        if (modern == null) return mcc$tiles.get(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, y, z & 15));
        return mcc$at().mcc$noTileIn(modern, wx(x), y, wz(z)) ? null : mcc$at().getTileEntity(wx(x), y, wz(z));
    }

    /** The tile entity at local coordinates (the 1.7.2 name of {@link #func_150806_e}). */
    public TileEntity getBlockTileEntityInChunk(int x, int y, int z) {
        return func_150806_e(x, y, z);
    }

    /**
     * Puts a tile entity into the chunk at its own coordinates: into the world for a world chunk, into the chunk's own map for a
     * generator's chunk.
     */
    public void addTileEntity(TileEntity te) {
        if (te == null) return;
        int x = te.xCoord - (xPosition << 4);
        int z = te.zCoord - (zPosition << 4);
        if (mcc$blocks != null) {
            setBlockTileEntityInChunk(x, te.yCoord, z, te);
            return;
        }
        if (modern == null) {
            te.setWorldObj(mcc$at());
            mcc$tiles.put(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, te.yCoord, z & 15), te);
            return;
        }
        if (mcc$world != null) mcc$at().setTileEntity(te.xCoord, te.yCoord, te.zCoord, te);
    }

    /** Drops an invalidated tile entity from the chunk (a world chunk's own block entity handles this itself). */
    public void removeInvalidTileEntity(int x, int y, int z) {
        var key = new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, y, z & 15);
        TileEntity te = mcc$tiles.get(key);
        if (te != null && te.isInvalid()) mcc$tiles.remove(key);
    }

    /**
     * Decorates the chunk once its neighbours to the south-east exist (vanilla populated a chunk from the corner of four): the
     * generator's {@code populate} runs for each chunk of the square that is ready. World chunks are populated by the modern game.
     */
    public void populateChunk(legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider provider,
            legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider generator, int x, int z) {
        if (provider == null || generator == null) return;
        if (!mcc$get$isTerrainPopulated(this) && provider.chunkExists(x + 1, z + 1) && provider.chunkExists(x, z + 1) && provider.chunkExists(x + 1, z)) {
            provider.populate(generator, x, z);
        }
        if (provider.chunkExists(x - 1, z) && !populated(provider, x - 1, z) && provider.chunkExists(x - 1, z + 1) && provider.chunkExists(x, z + 1)
                && provider.chunkExists(x - 1, z + 1)) {
            provider.populate(generator, x - 1, z);
        }
        if (provider.chunkExists(x, z - 1) && !populated(provider, x, z - 1) && provider.chunkExists(x + 1, z - 1) && provider.chunkExists(x + 1, z)) {
            provider.populate(generator, x, z - 1);
        }
        if (provider.chunkExists(x - 1, z - 1) && !populated(provider, x - 1, z - 1) && provider.chunkExists(x, z - 1) && provider.chunkExists(x - 1, z)) {
            provider.populate(generator, x - 1, z - 1);
        }
    }

    private static boolean populated(legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider provider, int x, int z) {
        Chunk c = provider.provideChunk(x, z);
        return c == null || mcc$get$isTerrainPopulated(c);
    }

    /**
     * {@code func_150809_p} (MCP {@code checkLight}): works out the chunk's light. The host's own light engine lights every
     * chunk it loads, so the chunk counts as lit as soon as this runs. The original noted here, before the generator's {@code populate}, that the chunk is populated.
     */
    public void func_150809_p() {
        mcc$set$isTerrainPopulated(this, true);
        isLightPopulated = true;
    }

    /**
     * {@code func_150804_b} (MCP {@code onTick}): the per-tick light upkeep of a loaded chunk; completes the light of a populated
     * chunk whose light was still pending. The argument asks to skip the deferred relight work, which the host's engine does anyway.
     */
    public void func_150804_b(boolean skipRecheck) {
        if (mcc$get$isTerrainPopulated(this) && !isLightPopulated) func_150809_p();
    }

    /** Adds to {@code out} the entities of the type inside the box that stand in this chunk and pass the selector (null accepts all). */
    public void getEntitiesOfTypeWithinAAAB(Class type, legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, List out,
            legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
        if (mcc$world == null || out == null) return;
        if (mcc$alone()) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.inChunk(mcc$ownEntities, type, null, box, out, selector);
            return;
        }
        for (Object o : mcc$at().selectEntitiesWithinAABB(type, box, selector)) {
            legacyconnector.v1_7_10.net.minecraft.entity.Entity e = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) o;
            if (legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e)) >> 4 == xPosition
                    && legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e)) >> 4 == zPosition) {
                out.add(e);
            }
        }
    }

    /** Adds to {@code out} the other entities inside the box that stand in this chunk and pass the selector (null accepts all). */
    public void getEntitiesWithinAABBForEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity except,
            legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB box, List out, legacyconnector.v1_7_10.net.minecraft.command.IEntitySelector selector) {
        if (mcc$world == null || out == null) return;
        if (mcc$alone()) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OwnWorldEntities1710.inChunk(mcc$ownEntities, null, except, box, out, selector);
            return;
        }
        for (Object o : mcc$at().getEntitiesWithinAABBExcludingEntity(except, box, selector)) {
            legacyconnector.v1_7_10.net.minecraft.entity.Entity e = (legacyconnector.v1_7_10.net.minecraft.entity.Entity) o;
            if (legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(e)) >> 4 == xPosition
                    && legacyconnector.v1_7_10.net.minecraft.util.MathHelper.floor_double(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posZ(e)) >> 4 == zPosition) {
                out.add(e);
            }
        }
    }

    /** Whether the chunk is fully generated: populated and lit. */
    public boolean func_150802_k() {
        return mcc$get$isTerrainPopulated(this) && isLightPopulated;
    }

    /**
     * Light at local coordinates: sky light less {@code skylightSubtracted}, or block light if brighter. Generator chunks have no light
     * yet: full sky light above their terrain.
     */
    public int getBlockLightValue(int x, int y, int z, int skylightSubtracted) {
        if (mcc$alone()) return Math.max(getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, x, y, z) - skylightSubtracted,
                getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, x, y, z));
        if (mcc$world == null || mcc$blocks != null || modern == null) return Math.max(0, 15 - skylightSubtracted);
        int sky = mcc$at().getSkyBlockTypeBrightness(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, wx(x), y, wz(z));
        int block = mcc$at().getSkyBlockTypeBrightness(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block, wx(x), y, wz(z));
        return Math.max(sky - skylightSubtracted, block);
    }

    /** The height rain and snow fall to in the column (local coordinates). */
    public int getPrecipitationHeight(int x, int z) {
        if (mcc$blocks != null || mcc$world == null || mcc$alone()) return mcc$built().rain(x & 15, z & 15);
        return mcc$at().mcc$rainHeightIn(modern, wx(x), wz(z));
    }

    /** Sky light of a column is propagated by the modern light engine. */
    public void propagateSkylightOcclusion(int x, int z) {
    }

    /** The block's light is recomputed (the modern engine relights it and its column). */
    public void relightBlock(int x, int y, int z) {
        if (mcc$world != null && modern != null) mcc$at().updateLightByType(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, wx(x), y, wz(z));
    }

    /** Light is stored by the modern light engine, which computes it from the blocks; a written block light has it look at the block again (see {@code World.setLightValue}). */
    public void setLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock type, int x, int y, int z, int value) {
        if (mcc$alone()) {
            if (mcc$light == null) mcc$light = new java.util.HashMap<>();
            mcc$light.put(mcc$lightAt(type, x, y, z), value & 15);
            return;
        }
        if (type != legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block || mcc$world == null || !(mcc$modern() instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) return;
        org.kylebeep.legacyconnector.core.network.LightRecheck.written(chunk.getLevel(), new net.minecraft.core.BlockPos(wx(x), y, wz(z)), value);
    }

    public TileEntity getTileEntityUnsafe(int x, int y, int z) {
        return func_150806_e(x, y, z);
    }

    public void removeTileEntity(int x, int y, int z) {
        if (mcc$keepsTiles()) {
            TileEntity te = mcc$loaded ? mcc$tiles.remove(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, y, z & 15)) : null;
            if (te != null) te.invalidate();
            return;
        }
        mcc$at().removeTileEntity(wx(x), y, wz(z));
    }

    public void setChunkModified() {
        mcc$set$isModified(this, true);
    }

    public boolean needsSaving(boolean all) {
        return modern != null && modern.isUnsaved();
    }

    private legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] mcc$storage;

    /** Sixteen 16-block sections covering legacy heights 0-255, as views onto this chunk. */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] getBlockStorageArray() {
        if (mcc$storage == null) {
            mcc$storage = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[16];
            for (int i = 0; i < 16; i++) mcc$storage[i] = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage(this, i << 4);
        }
        // an index outside 0..15 (a block below y=0 of the modern world) is answered with a view of this chunk at that height
        org.kylebeep.legacyconnector.v1_7_10.bridge.ChunkSections.remember(mcc$storage, i -> new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage(this, i << 4));
        return mcc$storage;
    }

    /** Views onto the sections outside legacy heights 0-255 (index = y >> 4), made on first use. */
    private legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] mcc$outside;

    /** The section at {@code index} (y >> 4) outside 0-15 where this chunk's world has blocks there, else null. */
    public legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage mcc$sectionOutside(int index) {
        if (mcc$blocks != null || modern == null) return null;
        int y = index << 4;
        int min = modern.getMinSection();
        if (y < modern.getMinBuildHeight() || y >= modern.getMaxBuildHeight()) return null;
        if (mcc$outside == null) mcc$outside = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[modern.getSectionsCount()];
        int i = index - min;
        var s = mcc$outside[i];
        if (s == null) mcc$outside[i] = s = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage(this, y);
        return s;
    }

    public void setStorageArrays(legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] storage) {
        // A generator's detached chunk takes the sections it built itself (Mystcraft: new ExtendedBlockStorage per section, then
        // setStorageArrays); mcc$blocks() merges them into the arrays. A loaded chunk keeps its views onto the modern chunk and takes
        // over what the given sections hold (chunk copies and erasers; 1.7.10 replaced the field).
        if (storage == null) return;
        if (mcc$blocks != null) mcc$storage = storage;
        else if (modern != null) mcc$writeSections(storage);
    }

    /** Writes every block and metadata of heights 0-255 that differs from the given sections (a missing section is air). */
    void mcc$writeSections(legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] given) {
        // all is read before anything is written: the sections may be views of this chunk at another height
        java.util.List<Integer> at = new java.util.ArrayList<>();
        java.util.List<Block> blocks = new java.util.ArrayList<>();
        java.util.List<Integer> metas = new java.util.ArrayList<>();
        for (int i = 0; i < 16; i++) {
            var section = i < given.length ? given[i] : null;
            if (section != null && section.mcc$isView(this, i << 4)) continue;
            for (int c = 0; c < 4096; c++) {
                int x = c & 15, y = c >> 8, z = c >> 4 & 15;
                Block block = section == null ? legacyconnector.v1_7_10.net.minecraft.init.Blocks.air : section.getBlockByExtId(x, y, z);
                int meta = section == null ? 0 : section.getExtBlockMetadata(x, y, z);
                if (getBlock(x, i * 16 + y, z) == block && getBlockMetadata(x, i * 16 + y, z) == meta) continue;
                at.add(i << 12 | c);
                blocks.add(block);
                metas.add(meta);
            }
        }
        for (int n = 0; n < at.size(); n++) {
            int c = at.get(n);
            mcc$rawStorageWrite(c & 15, (c >> 12) * 16 + (c >> 8 & 15), c >> 4 & 15, blocks.get(n), metas.get(n));
        }
        // the chunk's own array: what a mod put in is the chunk's now, and the array shows the chunk again
        if (given == mcc$storage) for (int i = 0; i < 16; i++) {
            if (given[i] == null || !given[i].mcc$isView(this, i << 4)) given[i] = new legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage(this, i << 4);
        }
    }

    public ChunkCoordIntPair getChunkCoordIntPair() {
        return new ChunkCoordIntPair(xPosition, zPosition);
    }

    /** 1.7.10's slime chunk random, int overflow included (the products are int arithmetic there, as in the modern slime chunk check). */
    public Random getRandomWithSeed(long seed) {
        int x = xPosition, z = zPosition;
        return new Random(mcc$at().getSeed() + (long) (x * x * 4987142) + (long) (x * 5947611) + (long) (z * z) * 4392871L + (long) (z * 389711) ^ seed);
    }

    public boolean getAreLevelsEmpty(int minY, int maxY) {
        if (modern == null) return true;
        for (int y = minY; y <= maxY; y += 16) {
            if (y < modern.getMinBuildHeight() || y >= modern.getMaxBuildHeight()) continue;
            if (!modern.getSection(modern.getSectionIndex(y)).hasOnlyAir()) return false;
        }
        return true;
    }

    public boolean canBlockSeeTheSky(int x, int y, int z) {
        if (mcc$blocks != null || mcc$alone()) return y >= getHeightValue(x, z);
        return mcc$at().canBlockSeeTheSky(wx(x), y, wz(z));
    }

    /**
     * In a chunk of the world nothing to compute: every write into it already updates heights, sky light sources and light of the modern chunk
     * ({@code RawStorageWrites} for sections). A mod's own chunk gets its heights.
     */
    public void generateSkylightMap() {
        if (mcc$blocks != null) mcc$built().generate();
    }

    public void generateHeightMap() {
        if (mcc$blocks != null) mcc$built().generate();
    }

    public void resetRelightChecks() {
    }

    public void enqueueRelightChecks() {
    }

    public void onChunkLoad() {
        mcc$loaded = true;
    }

    public void onChunkUnload() {
        mcc$loaded = false;
    }

    /** Only {@code EmptyChunk} is: a chunk a mod or its generator made counts as one with blocks. */
    public boolean isEmpty() {
        return false;
    }

    public BlockPos mcc$pos(int x, int y, int z) {
        return new BlockPos(wx(x), y, wz(z));
    }

    /** Takes the entity out of the chunk's legacy lists; the world keeps it (mods move one between chunks this way). */
    public void removeEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        for (List<Object> list : mcc$ownEntities) list.remove(entity);
    }

    /** Takes the entity out of the list of a height section; the nearest one when the chunk has no such section. */
    public void removeEntityAtIndex(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity, int section) {
        mcc$ownEntities[Math.max(0, Math.min(15, section))].remove(entity);
    }

    /** How much light the block at local coordinates absorbs ({@code func_150808_b}). */
    public int getBlockLightOpacity(int x, int y, int z) {
        Block block = getBlock(x, y, z);
        if (mcc$blocks != null || mcc$world == null) return block.getLightOpacity();
        return block.getLightOpacity(mcc$at(), wx(x), y, wz(z));
    }

    /**
     * Adds the entity to the chunk's legacy entity lists. 1.7.10's {@code spawnEntityInWorld} called this; legacy code that
     * calls it directly expects the entity to join the world with the chunk, so an entity added to a world chunk (not to a
     * generator's own array chunk) is spawned (a no-op for one the world already has).
     */
    public void addEntity(legacyconnector.v1_7_10.net.minecraft.entity.Entity entity) {
        if (entity == null) return;
        hasEntities = true;
        if (mcc$ofWorld()) mcc$at().mcc$addWithoutEvent(entity);
        else mcc$ownEntities[mcc$listOf(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(entity))].add(entity);
    }

    public int getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock type, int x, int y, int z) {
        if (mcc$alone()) {
            var provider = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(mcc$at());
            if (type == legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky && provider != null && provider.hasNoSky) return 0;
            Integer written = mcc$light == null ? null : mcc$light.get(mcc$lightAt(type, x, y, z));
            return written == null ? type.defaultLightValue : written;
        }
        return mcc$at().getSkyBlockTypeBrightness(type, wx(x), y, wz(z));
    }

    public boolean setBlockIDWithMetadata(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.block.Block block, int meta) {
        return func_150807_a(x, y, z, block, meta);
    }

    public void setBlockTileEntityInChunk(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity tile) {
        if (mcc$keepsTiles()) {
            mcc$mergeStorage();
            tile.setWorldObj(mcc$at());
            tile.xCoord = wx(x);
            tile.yCoord = y;
            tile.zCoord = wz(z);
            if (!getBlock(x, y, z).hasTileEntity(getBlockMetadata(x, y, z))) return;
            tile.validate();
            TileEntity before = mcc$tiles.put(new legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition(x & 15, y, z & 15), tile);
            if (before != null && before != tile) before.invalidate();
            return;
        }
        mcc$at().setTileEntity(wx(x), y, wz(z), tile);
    }

    // Members125 batch 2

    /** 1.2.5 {@code Chunk.updateSkylight()}: recomputes the sky light of the chunk; the modern light engine keeps it up to date itself. */
    public void updateSkylight() {
        generateSkylightMap();
    }
}
