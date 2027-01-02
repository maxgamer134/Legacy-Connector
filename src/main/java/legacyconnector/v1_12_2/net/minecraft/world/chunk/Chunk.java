package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos;
import legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/**
 * A 1.12.2 chunk. A chunk of a modern level is a view over its {@code ChunkAccess} (block coordinates are absolute, so heights
 * keep the modern range); a chunk a mod's generator builds from a {@link ChunkPrimer} keeps that primer.
 */
public class Chunk implements legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilityProvider {
    public final int x;
    public final int z;
    private final World world;
    private final net.minecraft.world.level.chunk.ChunkAccess access;
    /** The blocks of a chunk without a modern one. Null in a chunk made without them until something is written: a buffer is 0.8 MB, and stand-ins stay empty. */
    private volatile ChunkPrimer primer;
    private byte[] blockBiomeArray;
    private boolean terrainPopulated;
    private boolean loaded;
    public boolean unloadQueued;

    /** True for the stand-in a provider answers for a chunk that is not loaded (not one a generator fills). */
    private boolean unloadedStandIn;

    /** Forge capabilities of a chunk a generator builds from a primer: 1.12 gathered them in the constructor; they move to the native chunk it fills. */
    private org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.Data primerCapabilities;

    private static final int STAND_IN_GENERATIONS_PER_TICK = 1;
    private static long standInTick = Long.MIN_VALUE;
    private static int standInGenerations;

    public Chunk(World world, int x, int z) {
        this(world, (ChunkPrimer) null, x, z);
        this.unloadedStandIn = true;
    }

    public Chunk(World world, ChunkPrimer primer, int x, int z) {
        this.world = world;
        this.x = x;
        this.z = z;
        this.access = null;
        this.primer = primer;
    }

    private Chunk(World world, net.minecraft.world.level.chunk.ChunkAccess access) {
        this.world = world;
        this.access = access;
        this.x = access.getPos().x;
        this.z = access.getPos().z;
        this.primer = null;
        this.loaded = access instanceof net.minecraft.world.level.chunk.LevelChunk;
    }

    /** A view of a modern chunk of the world. Client views live with their native chunk. */
    public static Chunk mcc$of(World world, net.minecraft.world.level.chunk.ChunkAccess access) {
        if (access == null) return null;
        org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkSections1122.settle(access);
        if (world == null || !(world.mcc$access() instanceof net.minecraft.world.level.Level level)
                || !(access instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) return new Chunk(world, access);
        if (!level.isClientSide()) return mcc$onServer(world, chunk);
        return org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.clientView(access, () -> new Chunk(world, access));
    }

    /** A loaded chunk is one object as long as it lives: mods compare the chunk of an event with the one they hold. */
    private static Chunk mcc$onServer(World world, net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (!(chunk instanceof org.kylebeep.legacyconnector.core.ChunkViewAnchor anchor)) return new Chunk(world, chunk);
        if (anchor.mcc$anchoredView1122() instanceof Chunk known && known.world == world) return known;
        synchronized (chunk) {
            if (anchor.mcc$anchoredView1122() instanceof Chunk known) return known.world == world ? known : new Chunk(world, chunk);
            Chunk made = new Chunk(world, chunk);
            anchor.mcc$anchorView1122(made);
            return made;
        }
    }

    /** The modern chunk this one views, or null for a chunk built from a primer. */
    public net.minecraft.world.level.chunk.ChunkAccess mcc$access() {
        return access;
    }

    /** The capabilities gathered for this primer chunk (made on first use when {@code create}), or null. Stand-ins for unloaded chunks have none. */
    public synchronized org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.Data mcc$primerCapabilities(boolean create) {
        if (primerCapabilities == null && create && access == null && !mcc$standIn())
            primerCapabilities = new org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.Data();
        return primerCapabilities;
    }

    /** The chunk of a world a mod made itself, from that mod's provider: its blocks and tile entities are here or nowhere. */
    private boolean mcc$alone() {
        return access == null && world != null && world.mcc$ownChunks() != null;
    }

    private org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122 mcc$light;

    /** The light of a chunk of a mod's own world; null for any other chunk. */
    public org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122 mcc$ownLight() {
        if (!mcc$alone()) return null;
        if (mcc$light == null) mcc$light = new org.kylebeep.legacyconnector.v1_12_2.bridge.OwnLight1122(this);
        return mcc$light;
    }

    /** Whether the section holds, or held, a block (a chunk that keeps its blocks itself). */
    public boolean mcc$holdsBlocks(int section) {
        return mcc$isBuilt() && mcc$built().hasBlocks(section);
    }

    /** How much light a place of this chunk takes away. */
    public int mcc$dims(int bx, int by, int bz) {
        return getBlockLightOpacity(bx, by, bz);
    }

    private boolean mcc$standIn() {
        return unloadedStandIn && !mcc$alone();
    }

    /** The provider's answer for a chunk that is not loaded (a mod's own {@code new Chunk} is a chunk it fills, not one of the world's). */
    private boolean mcc$provided;

    public Chunk mcc$standInForUnloaded() {
        mcc$provided = true;
        return this;
    }

    /**
     * 1.12.2 had no chunk without its blocks: code that asked for one got it loaded, or made. A stand-in answers for a chunk that is not loaded; once the
     * real one is there it passes everything on to it. With {@code load} (a write, or the sections taken to write into) it is loaded now: what was written
     * into the stand-in was lost (a dungeon built from a world tick lost the parts in unloaded chunks). Null when this is no stand-in, off the server's
     * thread, during generation, or while the chunk is not to be had.
     */
    private Chunk mcc$real(boolean load) {
        if (!mcc$provided || access != null || !mcc$standIn() || world == null || !(world.mcc$access() instanceof net.minecraft.server.level.ServerLevel sl)
                || !sl.getServer().isSameThread() || !World.mcc$notGenerating()) return null;
        net.minecraft.world.level.chunk.LevelChunk have = sl.getChunkSource().getChunkNow(x, z);
        if (have == null) {
            if (!load || World.mcc$inChunkLoad.get() != null || org.kylebeep.legacyconnector.core.UnloadingChunk.inEvent()
                    || org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere()
                    || !org.kylebeep.legacyconnector.core.StandInLoads.load(sl, x, z, () -> org.kylebeep.legacyconnector.core.LegacyChunkRead.ready(sl, x << 4, z << 4))) return null;
            have = sl.getChunk(x, z);
        } else if (load) {
            org.kylebeep.legacyconnector.core.StandInLoads.written(sl, x, z);
        }
        return mcc$of(world, have);
    }

    /** {@code ExtendedBlockStorage.set} of a section of this chunk: 1.12.2 changed the section and nothing else (no block was asked or told). */
    public void mcc$setStored(BlockPos pos, IBlockState state) {
        Chunk real = mcc$real(true);
        if (real != null) {
            real.mcc$setStored(pos, state);
            return;
        }
        if (access instanceof net.minecraft.world.level.chunk.LevelChunk live && live.getLevel() instanceof net.minecraft.server.level.ServerLevel sl
                && sl.getServer().isSameThread() && (world == null || !World.mcc$oreViewActive())) {
            var at = absolute(pos.getX(), pos.getY(), pos.getZ());
            if (sl.isOutsideBuildHeight(at)) return;
            var old = live.getBlockState(at);
            IBlockState wanted = state == null ? org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState() : state;
            // a state the mod only carried along keeps what 1.12 cannot express
            org.kylebeep.legacyconnector.v1_7_10.bridge.RawStorageWrites.writeState(sl, live, at, old,
                    org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(old) == wanted ? old
                            : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(wanted));
            return;
        }
        setBlockState(pos, state);
    }

    /** The tile entities of such a chunk, and of one a generator is making, which the world does not have yet. */
    private Map<BlockPos, TileEntity> mcc$ownTiles;

    private Map<BlockPos, TileEntity> mcc$ownTiles() {
        if (mcc$ownTiles == null) mcc$ownTiles = new java.util.HashMap<>();
        return mcc$ownTiles;
    }

    /** The blocks a mod's generator put into this chunk (made on first use), or null for a view of a modern chunk. */
    public ChunkPrimer mcc$primer() {
        if (primer == null && access == null) {
            synchronized (this) {
                if (primer == null) primer = new ChunkPrimer();
            }
        }
        return primer;
    }

    private net.minecraft.core.BlockPos absolute(int bx, int by, int bz) {
        return new net.minecraft.core.BlockPos((x << 4) + (bx & 15), by, (z << 4) + (bz & 15));
    }

    private BlockPos legacyAbsolute(int bx, int by, int bz) {
        return new BlockPos((x << 4) + (bx & 15), by, (z << 4) + (bz & 15));
    }

    public boolean isAtLocation(int cx, int cz) {
        return cx == x && cz == z;
    }

    public ChunkPos getPos() {
        return new ChunkPos(x, z);
    }

    public World getWorld() {
        return world;
    }

    public int getHeight(BlockPos pos) {
        return getHeightValue(pos.getX() & 15, pos.getZ() & 15);
    }

    public int getHeightValue(int bx, int bz) {
        if (access == null && mcc$standIn() && world != null
                && legacyconnector.v1_12_2.net.minecraft.world.World.mcc$notGenerating()
                && world.mcc$access() instanceof net.minecraft.server.level.ServerLevel sl && sl.getServer().isSameThread()) {
            // 1.12 provided (loaded and generated) any chunk: answer with the real height (Midnight rifts place their far end with it)
            // A loaded chunk answers for free; generating one synchronously is budgeted per tick: a mod's spawner that asks about random
            // chunks around every player on every world tick, which generated hundreds of chunks (seconds per tick, thousands of
            // extra loaded chunks) when each of those asks generated.
            var have = sl.getChunkSource().getChunkNow(x, z);
            if (have != null) return mcc$lightHeight(have, bx, bz);
            long now = sl.getGameTime();
            if (now != standInTick) {
                standInTick = now;
                standInGenerations = 0;
            }
            // (never under a monitor the chunk's own generation may need)
            if (!org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.heldHere() && standInGenerations++ < STAND_IN_GENERATIONS_PER_TICK
                    && org.kylebeep.legacyconnector.core.LegacyChunkRead.ready(sl, x << 4, z << 4))
                return mcc$lightHeight(sl.getChunk(x, z), bx, bz);
        }
        if (access != null) return mcc$lightHeight(access, bx, bz); // in a shifted pass too, see World#surface
        if (!mcc$standIn()) return mcc$built().height(bx & 15, bz & 15);
        ChunkPrimer primer = this.primer;
        return primer == null ? 1 : primer.findGroundBlockIdx(bx & 15, bz & 15) + 1; // the empty stand-in keeps its answer, written to or not
    }

    /** For a chunk a mod's generator built: its height fields are its own, as in 1.12. */
    private org.kylebeep.legacyconnector.core.worldgen.OwnHeights mcc$built;

    private boolean mcc$isBuilt() {
        return access == null && !mcc$standIn();
    }

    private org.kylebeep.legacyconnector.core.worldgen.OwnHeights mcc$built() {
        if (mcc$built != null) return mcc$built;
        return mcc$built = new org.kylebeep.legacyconnector.core.worldgen.OwnHeights(new org.kylebeep.legacyconnector.core.worldgen.OwnHeights.Blocks() {
            @Override
            public int height() {
                return 256;
            }

            @Override
            public boolean isAir(int bx, int by, int bz) {
                return !mcc$primer().mcc$isSet(bx, by, bz);
            }

            @Override
            public boolean dimsLight(int bx, int by, int bz) {
                return mcc$primer().getBlockState(bx, by, bz).getLightOpacity() != 0;
            }

            @Override
            public boolean stopsRain(int bx, int by, int bz) {
                var material = mcc$primer().getBlockState(bx, by, bz).getMaterial();
                return material.blocksMovement() || material.isLiquid();
            }
        }, 0);
    }

    /**
     * 1.12's height map of a column, as a modern height: above the topmost block that takes light away ({@link World#mcc$dimsLight}). The top block
     * of any kind bounds it from above, so mostly one block is read.
     */
    private int mcc$lightHeight(net.minecraft.world.level.chunk.ChunkAccess chunk, int bx, int bz) {
        return mcc$lightHeight(world, chunk, bx, bz);
    }

    /** The same for any chunk. Its sections are read directly: a chunk still being generated is walked from its highest filled section down. */
    public static int mcc$lightHeight(World world, net.minecraft.world.level.chunk.ChunkAccess chunk, int bx, int bz) {
        if (chunk instanceof net.minecraft.world.level.chunk.ImposterProtoChunk full) chunk = full.getWrapped();
        int min = chunk.getMinBuildHeight(), x = bx & 15, z = bz & 15;
        int y = (chunk instanceof net.minecraft.world.level.chunk.LevelChunk
                ? chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z) + 1 : mcc$aboveFilled(chunk)) - 1;
        net.minecraft.core.BlockPos.MutableBlockPos p = null;
        var sections = chunk.getSections(); // not getSection: a chunk that stands for another one may answer its own, empty sections there
        while (y >= min) {
            var section = sections[chunk.getSectionIndex(y)];
            int bottom = y & ~15;
            for (; y >= bottom && !section.hasOnlyAir(); y--) {
                var state = section.getBlockState(x, y & 15, z);
                if (state.isAir()) continue;
                if (p == null) p = new net.minecraft.core.BlockPos.MutableBlockPos(chunk.getPos().getMinBlockX() + x, 0, chunk.getPos().getMinBlockZ() + z);
                if (World.mcc$dimsLight(world, chunk, state, p.setY(y))) return y + 1;
            }
            y = bottom - 1;
        }
        return min;
    }

    /** The first y above the highest section holding blocks: a chunk still being generated may have no height maps, and making them writes into it. */
    public static int mcc$aboveFilled(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        int top = chunk.getHighestFilledSectionIndex();
        return top < 0 ? chunk.getMinBuildHeight() : chunk.getSectionYFromSectionIndex(top) + 1 << 4;
    }

    public int getLowestHeight() {
        if (mcc$isBuilt()) return mcc$built().lowest();
        int low = Integer.MAX_VALUE;
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) low = Math.min(low, getHeightValue(i, j));
        return low;
    }

    /** The y of the bottom of the highest section holding blocks (-1 for an empty chunk, as 1.12 answered 0 for its lowest). */
    public int getTopFilledSegment() {
        if (access == null) {
            ChunkPrimer primer = this.primer;
            if (primer == null) return 0;
            for (int sy = 15; sy >= 0; sy--) for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) for (int y = 15; y >= 0; y--) {
                if (primer.mcc$isSet(i, (sy << 4) + y, j)) return sy << 4;
            }
            return 0;
        }
        int idx = access.getHighestFilledSectionIndex();
        return idx < 0 ? 0 : Math.max(0, access.getSectionYFromSectionIndex(idx) << 4); // 1.12 has no blocks below 0
    }

    /** Phantom field: reads go to {@link #mcc$get$heightMap}. */
    @Deprecated
    public int[] heightMap;
    /** Phantom field: reads go to {@link #mcc$get$heightMapMinimum}. */
    @Deprecated
    public int heightMapMinimum;

    /** 1.12's {@code heightMap}: the top block height of each column (a snapshot of the chunk's current heights). */
    public static int[] mcc$get$heightMap(Chunk c) {
        return c.getHeightMap();
    }

    /** 1.12's {@code heightMapMinimum}: the lowest of the column heights. */
    public static int mcc$get$heightMapMinimum(Chunk c) {
        return c.getLowestHeight();
    }

    /** The three fields are written in a mod's own chunk only: in one of the world the game keeps the heights itself. */
    public static void mcc$set$heightMap(Chunk c, int[] heights) {
        if (c.mcc$isBuilt()) c.mcc$built().heights(heights);
    }

    public static void mcc$set$heightMapMinimum(Chunk c, int lowest) {
        if (c.mcc$isBuilt()) c.mcc$built().lowest(lowest);
    }

    public static void mcc$set$precipitationHeightMap(Chunk c, int[] heights) {
        if (c.mcc$isBuilt()) c.mcc$built().rain(heights);
    }

    public int[] getHeightMap() {
        if (mcc$isBuilt()) return mcc$built().heights();
        int[] out = new int[256];
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) out[j << 4 | i] = getHeightValue(i, j);
        return out;
    }

    public void setHeightMap(int[] map) {
        if (mcc$isBuilt()) mcc$built().copy(map);
    }

    public void generateHeightMap() {
        if (mcc$isBuilt()) mcc$built().generate();
    }

    /**
     * In a chunk of the world nothing to compute: every write into it (its sections too) already updates heights, sky light sources and light of the
     * modern chunk. A generator's own chunk gets its heights.
     */
    public void generateSkylightMap() {
        if (mcc$isBuilt()) mcc$built().generate();
        var light = mcc$ownLight();
        if (light != null) light.generate();
    }

    public void resetRelightChecks() {
    }

    public void enqueueRelightChecks() {
    }

    public void checkLight() {
    }

    public int getBlockLightOpacity(BlockPos pos) {
        if (mcc$alone()) return getBlockState(pos).getLightOpacity(world, pos);
        if (access == null) return 0;
        var p = absolute(pos.getX(), pos.getY(), pos.getZ());
        return access.getBlockState(p).getLightBlock(access, p);
    }

    /** The opacity at a position of this chunk; a chunk that is not in its world yet asks the state without a position. */
    private int getBlockLightOpacity(int x, int y, int z) {
        IBlockState state = getBlockState(x, y, z);
        return !loaded ? state.getLightOpacity() : state.getLightOpacity(world, legacyAbsolute(x, y, z));
    }

    public IBlockState getBlockState(BlockPos pos) {
        return getBlockState(pos.getX(), pos.getY(), pos.getZ());
    }

    public IBlockState getBlockState(int bx, int by, int bz) {
        if (access == null) {
            Chunk real = mcc$real(false);
            if (real != null) return real.getBlockState(bx, by, bz);
            ChunkPrimer primer = this.primer;
            return primer == null ? org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState() : primer.getBlockState(bx & 15, by, bz & 15);
        }
        if (world != null && World.mcc$oreViewActive()) return world.mcc$chunkReadState(legacyAbsolute(bx, by, bz));
        IBlockState s = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(
                org.kylebeep.legacyconnector.core.ChunkBlocks.at(access, (x << 4) + (bx & 15), by, (z << 4) + (bz & 15)));
        return s == null ? org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState() : s;
    }

    /** Sets a block in the chunk without neighbour updates; returns the previous state, or null when nothing changed. */
    public IBlockState setBlockState(BlockPos pos, IBlockState state) {
        Chunk real = mcc$real(true);
        if (real != null) return real.setBlockState(pos, state);
        return mcc$alone() ? mcc$setAlone(pos, state) : mcc$setPlain(pos, state);
    }

    /** 1.12.2's whole write: in a mod's own world nobody else tells the blocks that they go and come, or makes their tile entities. */
    private IBlockState mcc$setAlone(BlockPos pos, IBlockState state) {
        if (pos.getY() < 0 || pos.getY() > 255) return null;
        IBlockState old = getBlockState(pos);
        if (old == state) return null;
        var block = state.getBlock();
        var before = old.getBlock();
        int x = pos.getX() & 15, z = pos.getZ() & 15, height = mcc$built().height(x, z), dimmed = old.getLightOpacity(world, pos);
        boolean above = pos.getY() >= height && !mcc$built().hasBlocks(pos.getY() >> 4);
        mcc$setPlain(pos, state);
        int newHeight = above ? height : mcc$built().height(x, z);
        if (!world.isRemote && before != block) before.breakBlock(world, pos, old);
        if (!world.isRemote || before.hasTileEntity(old)) {
            TileEntity te = getTileEntity(pos, EnumCreateEntityType.CHECK);
            if (te != null && te.shouldRefresh(world, pos, old, state)) world.removeTileEntity(pos);
        }
        if (getBlockState(pos).getBlock() != block) return null; // the old block put something else here
        if (above) {
            generateSkylightMap(); // the first block of a section, above all others of its column
        } else {
            var light = mcc$ownLight();
            light.column(x, z, height, newHeight);
            int dims = state.getLightOpacity(world, pos);
            if (dims != dimmed && (dims < dimmed || light.saved(EnumSkyBlock.SKY, pos) > 0 || light.saved(EnumSkyBlock.BLOCK, pos) > 0)) light.gap(x, z);
        }
        if (!world.isRemote && before != block) block.onBlockAdded(world, pos, state);
        if (block.hasTileEntity(state)) {
            TileEntity te = getTileEntity(pos, EnumCreateEntityType.CHECK);
            if (te == null) {
                te = block.createTileEntity(world, state);
                world.setTileEntity(pos, te);
            }
            if (te != null) te.updateContainingBlockInfo();
        }
        return old;
    }

    private IBlockState mcc$setPlain(BlockPos pos, IBlockState state) {
        IBlockState old = getBlockState(pos);
        if (access == null) {
            int bx = pos.getX() & 15, by = pos.getY(), bz = pos.getZ() & 15;
            var change = mcc$standIn() || by < 0 || by > 255 ? null
                    : mcc$built().placing(bx, by, bz, state == null || state.getBlock() == legacyconnector.v1_12_2.net.minecraft.init.Blocks.AIR, old == state);
            mcc$primer().setBlockState(bx, by, bz, state);
            if (change != null) mcc$built().placed(bx, by, bz, change);
            return old;
        }
        if (world != null && World.mcc$oreViewActive()) {
            return world.mcc$chunkWriteState(legacyAbsolute(pos.getX(), pos.getY(), pos.getZ()), state, 2) ? old : null;
        }
        var at = absolute(pos.getX(), pos.getY(), pos.getZ());
        var modernState = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(state);
        var previous = access.setBlockState(at, modernState, false);
        // the halves of a door or a double plant, written one by one
        if (previous != null && org.kylebeep.legacyconnector.core.DoorHalves.halved(modernState)) {
            var made = org.kylebeep.legacyconnector.core.DoorHalves.paired(at, modernState,
                    q -> access.isOutsideBuildHeight(q) ? null : access.getBlockState(q), (q, half) -> access.setBlockState(q, half, false));
            if (made != modernState) access.setBlockState(at, made, false);
        }
        if (previous != null && org.kylebeep.legacyconnector.core.PlacedSpawner.made(previous, modernState)) org.kylebeep.legacyconnector.core.PlacedSpawner.pig(access, at);
        return previous == null ? null : old;
    }

    public int getLightFor(EnumSkyBlock type, BlockPos pos) {
        if (mcc$alone()) return mcc$ownLight().saved(type, pos);
        if (world == null || world.mcc$access() instanceof net.minecraft.server.level.WorldGenRegion || world.mcc$level() == null
                || !type.mcc$stored()) return type.defaultLightValue;
        return world.mcc$level().getBrightness(type.mcc$modern(), absolute(pos.getX(), pos.getY(), pos.getZ()));
    }

    /** See {@code World.setLightFor}. */
    public void setLightFor(EnumSkyBlock type, BlockPos pos, int value) {
        if (mcc$alone()) {
            mcc$ownLight().set(type, pos, value);
            return;
        }
        if (type == EnumSkyBlock.BLOCK && access instanceof net.minecraft.world.level.chunk.LevelChunk && world != null
                && world.mcc$access() instanceof net.minecraft.world.level.Level live) {
            org.kylebeep.legacyconnector.core.network.LightRecheck.written(live, absolute(pos.getX(), pos.getY(), pos.getZ()), value);
        }
    }

    public int getLightSubtracted(BlockPos pos, int amount) {
        if (mcc$alone()) return mcc$ownLight().brightest(pos, amount);
        if (world == null || world.mcc$access() instanceof net.minecraft.server.level.WorldGenRegion || world.mcc$level() == null) return 0;
        var p = absolute(pos.getX(), pos.getY(), pos.getZ());
        return world.mcc$level().getRawBrightness(p, amount);
    }

    /** The entities of a chunk a generator is making, which the world does not have yet, by 16 blocks of height. */
    private legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<Entity>[] mcc$ownEntities;

    @SuppressWarnings("unchecked")
    private legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<Entity>[] mcc$ownEntities() {
        if (mcc$ownEntities == null) {
            mcc$ownEntities = new legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap[16];
            for (int i = 0; i < 16; i++) mcc$ownEntities[i] = new legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<>(Entity.class);
        }
        return mcc$ownEntities;
    }

    /**
     * Puts the entity into the world without asking anybody: 1.12's chunk list, which {@code World.spawnEntity} filled after its join event. One put into a
     * chunk that a generator is making joins the world with that chunk; one that is not where the chunk is dies, as it did.
     */
    public void addEntity(Entity entity) {
        if (entity != null && mcc$alone()) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.enter(this, mcc$ownEntities(), entity);
            return;
        }
        if (entity != null && mcc$isBuilt()) {
            if (net.minecraft.util.Mth.floor(Entity.mcc$get$posX(entity) / 16.0D) != x || net.minecraft.util.Mth.floor(Entity.mcc$get$posZ(entity) / 16.0D) != z) entity.setDead();
            mcc$ownEntities()[Math.max(0, Math.min(15, net.minecraft.util.Mth.floor(Entity.mcc$get$posY(entity) / 16.0D)))].add(entity);
            return;
        }
        if (world != null) world.mcc$addWithoutEvent(entity);
    }

    public void removeEntity(Entity entity) {
        if (entity != null) removeEntityAtIndex(entity, mcc$alone() ? Entity.mcc$get$chunkCoordY(entity) : net.minecraft.util.Mth.floor(Entity.mcc$get$posY(entity) / 16.0D));
    }

    public void removeEntityAtIndex(Entity entity, int index) {
        if (mcc$ownEntities != null) mcc$ownEntities[Math.max(0, Math.min(15, index))].remove(entity);
    }

    public boolean canSeeSky(BlockPos pos) {
        return pos.getY() >= getHeightValue(pos.getX() & 15, pos.getZ() & 15);
    }

    public TileEntity getTileEntity(BlockPos pos, EnumCreateEntityType type) {
        Chunk real = mcc$real(false);
        if (real != null) return real.getTileEntity(pos, type);
        if (mcc$isBuilt()) {
            TileEntity te = mcc$ownTiles().get(pos);
            if (te != null && te.isInvalid()) {
                mcc$ownTiles().remove(pos);
                te = null;
            }
            if (te != null || type != EnumCreateEntityType.IMMEDIATE) return te;
            IBlockState state = getBlockState(pos);
            if (!state.getBlock().hasTileEntity(state)) return null;
            te = state.getBlock().createTileEntity(world, state);
            if (mcc$alone()) world.setTileEntity(pos, te);
            else addTileEntity(pos, te); // the world would load this very chunk for it
            return te;
        }
        if (org.kylebeep.legacyconnector.core.ArrivingChunks.isRead(access)) return getTileEntityMap().get(pos);
        if (access == null) return null;
        var p = absolute(pos.getX(), pos.getY(), pos.getZ());
        // another thread sees what is there: the server's tile entities are made by the server's thread only
        var elsewhere = access instanceof net.minecraft.world.level.chunk.LevelChunk live && live.getLevel() instanceof net.minecraft.server.level.ServerLevel sl
                && !sl.getServer().isSameThread() ? live : null;
        var be = elsewhere != null ? elsewhere.getBlockEntities().get(p) : access.getBlockEntity(p);
        if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l) {
            return elsewhere != null ? org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity.mcc$seenFromElsewhere(elsewhere, p) : l.legacy();
        }
        // the game's own block entities, as World.getTileEntity answers them (a chunk being generated has none that live yet)
        if (world == null || !(access instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) return null;
        if (be != null) return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(world, be);
        return org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.blockView(world, chunk.getLevel(), p);
    }

    public void addTileEntity(TileEntity te) {
        if (te == null || te.getPos() == null) return;
        addTileEntity(te.getPos(), te);
        if (loaded && mcc$alone()) world.addTileEntity(te);
    }

    public void addTileEntity(BlockPos pos, TileEntity te) {
        Chunk real = te == null ? null : mcc$real(true);
        if (real != null) {
            real.addTileEntity(pos, te);
            return;
        }
        if (te != null && mcc$isBuilt()) {
            if (te.getWorld() != world) te.setWorld(world);
            te.setPos(pos);
            IBlockState state = getBlockState(pos);
            if (!state.getBlock().hasTileEntity(state)) return;
            TileEntity before = mcc$ownTiles().get(pos);
            if (before != null) before.invalidate();
            te.validate();
            mcc$ownTiles().put(pos.toImmutable(), te);
            return;
        }
        if (te != null && org.kylebeep.legacyconnector.core.ArrivingChunks.isRead(access)) { // no world has this chunk yet
            if (org.kylebeep.legacyconnector.core.ArrivingChunks.tile(access, absolute(pos.getX(), pos.getY(), pos.getZ()))
                    instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity host) host.mcc$arriveWith(te);
            return;
        }
        if (world != null && te != null) world.setTileEntity(pos, te);
    }

    public void removeTileEntity(BlockPos pos) {
        Chunk real = mcc$real(false);
        if (real != null) {
            real.removeTileEntity(pos);
            return;
        }
        if (mcc$isBuilt()) {
            TileEntity te = loaded ? mcc$ownTiles().remove(pos) : null;
            if (te != null) te.invalidate();
            return;
        }
        var at = absolute(pos.getX(), pos.getY(), pos.getZ());
        if (access != null && !org.kylebeep.legacyconnector.core.ArrivingChunks.takeTile(access, at)) access.removeBlockEntity(at);
    }

    /** Phantom: the chunk's tile entities by position, read as {@link #getTileEntityMap()}. */
    @Deprecated private Map<BlockPos, TileEntity> tileEntities;

    public static Map<BlockPos, TileEntity> mcc$get$tileEntities(Chunk chunk) {
        return chunk.getTileEntityMap();
    }

    /** The live map: reads the chunk each call; put adds or replaces the tile entity at the position, remove removes it (as 1.12's map did). */
    private Map<BlockPos, TileEntity> mcc$liveTiles;

    /** The chunk's tile entities by position: a live view (writes add and remove tile entities in the chunk). */
    public Map<BlockPos, TileEntity> getTileEntityMap() {
        if (mcc$isBuilt()) return mcc$ownTiles();
        if (mcc$liveTiles == null) {
            mcc$liveTiles = org.kylebeep.legacyconnector.core.LiveMaps.map(this::mcc$tileSnapshot, this::addTileEntity, pos -> removeTileEntity(pos));
        }
        return mcc$liveTiles;
    }

    private Map<BlockPos, TileEntity> mcc$tileSnapshot() {
        Map<BlockPos, TileEntity> out = new java.util.LinkedHashMap<>();
        if (access == null) return out;
        org.kylebeep.legacyconnector.core.ArrivingChunks.withTiles(access);
        for (var p : access.getBlockEntitiesPos()) {
            var be = access.getBlockEntity(p);
            if (be instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockEntity l && l.legacy() != null) {
                out.put(BlockPos.mcc$of(p), l.legacy());
            } else if (be != null && org.kylebeep.legacyconnector.core.ArrivingChunks.shows(access, be)) { // the game's own: a chest, a furnace
                var view = org.kylebeep.legacyconnector.v1_12_2.bridge.TileViews1122.view(getWorld(), be);
                if (view != null) out.put(BlockPos.mcc$of(p), view);
            }
        }
        return out;
    }

    public void onLoad() {
        loaded = true;
        if (mcc$alone()) for (var section : mcc$ownEntities()) world.loadEntities(mcc$copy(section));
    }

    private static List<Entity> mcc$copy(Iterable<Entity> section) {
        List<Entity> out = new java.util.ArrayList<>();
        for (Entity e : section) out.add(e);
        return out;
    }

    public void onUnload() {
        loaded = false;
        if (mcc$alone()) for (var section : mcc$ownEntities()) world.unloadEntities(mcc$copy(section));
    }

    public void markDirty() {
        if (access != null) org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkSections1122.settle(access);
        // one that is only read yet is marked when the mod's callback is over
        if (world != null && org.kylebeep.legacyconnector.core.LateWrites.marked(world.mcc$levelObject(), x, z)) return;
        if (access == null) return;
        access.setUnsaved(true);
        // a view a mod kept from the time the chunk was generated: the game made a new chunk of it since, and that one is saved
        if (access instanceof net.minecraft.world.level.chunk.ProtoChunk && world != null && world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level
                && level.getServer().isSameThread()) {
            var full = level.getChunkSource().getChunkNow(x, z);
            if (full != null) full.setUnsaved(true);
        }
    }

    public void setModified(boolean modified) {
        if (modified) markDirty();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public void getEntitiesWithinAABBForEntity(Entity except, AxisAlignedBB box, List list, com.google.common.base.Predicate filter) {
        if (world == null) return;
        if (mcc$alone()) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.inChunk(mcc$ownEntities(), null, except, box, list, filter);
            return;
        }
        for (Object o : world.getEntitiesWithinAABBExcludingEntity(except, box)) {
            // a part is looked at only when the box touches its owner
            if (o instanceof legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart part && part.parent instanceof Entity owner
                    && !owner.getEntityBoundingBox().intersects(box)) continue;
            if (mcc$holds((Entity) o) && (filter == null || filter.apply(o))) list.add(o);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public void getEntitiesOfTypeWithinAABB(Class type, AxisAlignedBB box, List list, com.google.common.base.Predicate filter) {
        if (world == null) return;
        if (mcc$alone()) {
            org.kylebeep.legacyconnector.v1_12_2.bridge.OwnWorldEntities1122.inChunk(mcc$ownEntities(), type, null, box, list, filter);
            return;
        }
        for (Object o : world.getEntitiesWithinAABB(type, box)) {
            if (mcc$holds((Entity) o) && (filter == null || filter.apply(o))) list.add(o);
        }
    }

    /** Whether the entity is in this chunk's lists: 1.12's searched those only. A part of an entity is found through its owner. */
    private boolean mcc$holds(Entity e) {
        if (e instanceof legacyconnector.v1_12_2.net.minecraft.entity.MultiPartEntityPart part && part.parent instanceof Entity owner) e = owner;
        return legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(Entity.mcc$get$posX(e)) >> 4 == x
                && legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper.floor(Entity.mcc$get$posZ(e)) >> 4 == z;
    }

    public boolean needsSaving(boolean all) {
        return access != null && access.isUnsaved();
    }

    public Random getRandomWithSeed(long seed) {
        long worldSeed = world == null ? 0L : world.getSeed();
        return new Random(worldSeed + (long) (x * x * 4987142) + (long) (x * 5947611) + (long) (z * z) * 4392871L + (long) (z * 389711) ^ seed);
    }

    public boolean isEmpty() {
        return false;
    }

    /**
     * Decorates this chunk and the neighbours that were waiting for it: a chunk is decorated once the chunks to its east, south and south-east
     * are there. The game decorates its own chunks; mods call this for chunks of worlds and generators of their own.
     */
    public void populate(IChunkProvider provider, legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator generator) {
        Chunk north = provider.getLoadedChunk(x, z - 1);
        Chunk east = provider.getLoadedChunk(x + 1, z);
        Chunk south = provider.getLoadedChunk(x, z + 1);
        Chunk west = provider.getLoadedChunk(x - 1, z);
        if (east != null && south != null && provider.getLoadedChunk(x + 1, z + 1) != null) populate(generator);
        if (west != null && south != null && provider.getLoadedChunk(x - 1, z + 1) != null) west.populate(generator);
        if (north != null && east != null && provider.getLoadedChunk(x + 1, z - 1) != null) north.populate(generator);
        if (north != null && west != null) {
            Chunk northWest = provider.getLoadedChunk(x - 1, z - 1);
            if (northWest != null) northWest.populate(generator);
        }
    }

    /** 1.12.2 noted here that a chunk was decorated in {@code checkLight}; the layer has no light pass of its own, so it is noted before the call. */
    public void populate(legacyconnector.v1_12_2.net.minecraft.world.gen.IChunkGenerator generator) {
        if (isTerrainPopulated()) {
            if (generator.generateStructures(this, x, z)) markDirty();
            return;
        }
        setTerrainPopulated(true);
        checkLight();
        generator.populate(x, z);
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.registry.GameRegistry.generateWorld(x, z, world, generator, world.getChunkProvider());
        markDirty();
    }

    public BlockPos getPrecipitationHeight(BlockPos pos) {
        Chunk real = mcc$real(false);
        if (real != null) return real.getPrecipitationHeight(pos);
        // 1.12.2 went down to the first block that blocks movement or is a liquid; light has no part in it
        int bx = pos.getX() & 15, bz = pos.getZ() & 15, top = 0;
        if (mcc$isBuilt()) {
            top = mcc$built().rain(bx, bz);
        } else if (access == null) {
            ChunkPrimer primer = this.primer;
            for (int y = primer == null ? -1 : primer.findGroundBlockIdx(bx, bz); y >= 0 && top == 0; y--) {
                var material = primer.getBlockState(bx, y, bz).getMaterial();
                if (material.blocksMovement() || material.isLiquid()) top = y + 1;
            }
            if (top == 0) top = org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK;
        } else {
            int min = access.getMinBuildHeight();
            boolean mapped = access instanceof net.minecraft.world.level.chunk.LevelChunk;
            top = mapped ? access.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, bx, bz) + 1 : mcc$aboveFilled(access);
            var p = new net.minecraft.core.BlockPos.MutableBlockPos(access.getPos().getMinBlockX() + bx, 0, access.getPos().getMinBlockZ() + bz);
            for (; !mapped && top > min; top--) {
                var state = access.getBlockState(p.setY(top - 1));
                if (state.blocksMotion() || !state.getFluidState().isEmpty()) break;
            }
            top = top <= min ? org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK : top;
        }
        return new BlockPos(pos.getX(), top, pos.getZ());
    }

    public void onTick(boolean skipRecheckGaps) {
        var light = skipRecheckGaps ? null : mcc$ownLight();
        if (light != null) light.gaps(world.isRemote);
    }

    /**
     * The chunk whose legacy world generators run on this thread (set by the world-generator bridge). 1.12 flagged a chunk populated
     * before its generators ran, and mods that defer work until a neighbourhood is populated (CustomOreGen) count the chunk itself; the
     * modern chunk reaches the features status only when its decoration ends.
     */
    private static final ThreadLocal<long[]> POPULATING = new ThreadLocal<>();

    public static void mcc$beginPopulating(int chunkX, int chunkZ) {
        POPULATING.set(new long[] {legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos.asLong(chunkX, chunkZ)});
    }

    public static void mcc$endPopulating() {
        POPULATING.remove();
    }

    public boolean isPopulated() {
        if (access == null) return terrainPopulated;
        long[] populating = POPULATING.get();
        if (populating != null && populating[0] == legacyconnector.v1_12_2.net.minecraft.util.math.ChunkPos.asLong(x, z)) return true;
        return access.getPersistedStatus().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES);
    }

    public boolean wasTicked() {
        return loaded;
    }

    public boolean isEmptyBetween(int startY, int endY) {
        if (access == null) return true;
        for (int y = startY; y < endY; y += 16) {
            int index = access.getSectionIndex(y);
            if (index >= 0 && index < access.getSections().length && !access.getSections()[index].hasOnlyAir()) return false;
        }
        return true;
    }

    /** 1.12's per-column biome ids (z << 4 | x), from the biomes at the surface. */
    public byte[] getBiomeArray() {
        if (blockBiomeArray != null) return blockBiomeArray;
        // a loaded server chunk: writing into the array changes the world's biomes
        if (access instanceof net.minecraft.world.level.chunk.LevelChunk chunk && chunk.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            return level.getServer().isSameThread() ? org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkBiomes1122.array(level, chunk, this::mcc$readBiomes)
                    : mcc$readBiomes(); // for another thread to read; kept, it would hide what the chunk gets later
        }
        blockBiomeArray = mcc$readBiomes();
        return blockBiomeArray;
    }

    private byte[] mcc$readBiomes() {
        byte[] out = new byte[256];
        java.util.Arrays.fill(out, (byte) -1);
        if (access != null) {
            var server = access instanceof net.minecraft.world.level.chunk.LevelChunk chunk && chunk.getLevel() instanceof net.minecraft.server.level.ServerLevel sl ? sl : null;
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    int y = Math.max(access.getMinBuildHeight(), Math.min(access.getMaxBuildHeight() - 1, mcc$lightHeight(access, i, j)));
                    var holder = access.getNoiseBiome(((x << 4) + i) >> 2, y >> 2, ((z << 4) + j) >> 2);
                    var legacy = server == null ? null : org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyBiomeSource1122.exact(server,
                            (net.minecraft.world.level.chunk.LevelChunk) access, holder, (x << 4) + i, (z << 4) + j);
                    if (legacy == null) legacy = org.kylebeep.legacyconnector.v1_12_2.bridge.BiomeBridge1122.legacy(holder);
                    out[j << 4 | i] = (byte) (legacy == null ? -1 : legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getIdForBiome(legacy));
                }
            }
        }
        return out;
    }

    public void setBiomeArray(byte[] biomes) {
        if (biomes == null || biomes.length != 256) return;
        if (access instanceof net.minecraft.world.level.chunk.LevelChunk chunk && chunk.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
            if (!level.getServer().isSameThread()) {
                byte[] copy = biomes.clone();
                level.getServer().execute(() -> setBiomeArray(copy));
                return;
            }
            byte[] current = getBiomeArray();
            if (current != biomes) System.arraycopy(biomes, 0, current, 0, 256);
        } else {
            blockBiomeArray = biomes;
        }
    }

    public boolean isLoaded() {
        if (!loaded && !(access instanceof net.minecraft.world.level.chunk.ProtoChunk)) return false;
        return access == null || org.kylebeep.legacyconnector.core.LoadedChunks.loaded(world != null && world.mcc$levelObject() instanceof net.minecraft.world.level.Level level ? level : null, access);
    }

    public void markLoaded(boolean value) {
        loaded = value;
    }

    public boolean isTerrainPopulated() {
        return isPopulated();
    }

    public void setTerrainPopulated(boolean value) {
        terrainPopulated = value;
    }

    public boolean isLightPopulated() {
        return access == null || access.isLightCorrect();
    }

    public void setLightPopulated(boolean value) {
    }

    public void setHasEntities(boolean value) {
    }

    public void setLastSaveTime(long time) {
    }

    public long getInhabitedTime() {
        return access == null ? 0L : access.getInhabitedTime();
    }

    public void setInhabitedTime(long time) {
        if (access != null) access.setInhabitedTime(time);
    }

    @Override
    public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        var providers = org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.attach(this);
        return providers != null && providers.has(capability, facing);
    }

    @Override
    public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability,
            legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
        var providers = org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkCapabilities1122.attach(this);
        return providers == null ? null : providers.get(capability, facing);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Chunk c && c.x == x && c.z == z && c.world == world && (c.access == access || access != null && c.access != null);
    }

    @Override
    public int hashCode() {
        return 31 * x + z;
    }

    /** How {@code getTileEntity} treats a missing tile entity. */
    public enum EnumCreateEntityType {
        IMMEDIATE,
        QUEUED,
        CHECK
    }

    // ------------------------------------------------------------------ area W: sections, biome lookup

    /** 1.12's marker for a section that holds nothing. */
    public static final legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage NULL_BLOCK_STORAGE = null;
    private legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] mcc$sections;

    /**
     * The 16 sections of legacy y 0..255 (views that read and write this chunk); an empty one is {@link #NULL_BLOCK_STORAGE}. For a loaded chunk of
     * the server it is the same array on every call, and a section a mod stores in it becomes the chunk's ({@code ChunkSections1122}). A chunk
     * that is still being generated has no such array: there an empty section is a view too, so a generator needs not store one of its own.
     */
    public legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] getBlockStorageArray() {
        Chunk real = mcc$real(true);
        if (real != null) return real.getBlockStorageArray();
        legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] out;
        if (access instanceof net.minecraft.world.level.chunk.LevelChunk lc && lc.getLevel() instanceof net.minecraft.server.level.ServerLevel sl) {
            out = org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkSections1122.array(sl, lc, this);
        } else {
            if (mcc$sections == null) {
                out = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[16];
                for (int i = 0; i < 16; i++) out[i] = new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage(this, i << 4);
                mcc$sections = out;
            }
            out = mcc$sections.clone();
            if (access instanceof net.minecraft.world.level.chunk.LevelChunk)
                for (int i = 0; i < 16; i++) if (isEmptyBetween(i << 4, (i << 4) + 15)) out[i] = NULL_BLOCK_STORAGE;
        }
        // an index outside 0..15 (a block below y=0 of the modern world) is answered with a view of this chunk at that height
        org.kylebeep.legacyconnector.v1_7_10.bridge.ChunkSections.remember(out, i -> new legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage(this, i << 4),
                () -> org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkSections1122.settle(access));
        return out;
    }

    /** How many blocks of the 16 high slice starting at {@code bottom} are not air. */
    public int mcc$filledBlocks(int bottom) {
        if (access == null) {
            int n = 0;
            for (int i = 0; i < 4096; i++) if (getBlockState(i & 15, bottom + (i >> 8), i >> 4 & 15).getMaterial() != legacyconnector.v1_12_2.net.minecraft.block.material.Material.AIR) n++;
            return n;
        }
        int index = access.getSectionIndex(bottom);
        if (index < 0 || index >= access.getSections().length || access.getSections()[index].hasOnlyAir()) return 0;
        // the section's own count: mods read this around each block they write, and counting the states took tens of seconds for a building
        if ((Object) access.getSections()[index] instanceof org.kylebeep.legacyconnector.core.SectionBottoms.Holder counted) return counted.legacyconnector$filledBlocks();
        int[] n = new int[1];
        access.getSections()[index].getStates().count((state, count) -> {
            if (!state.isAir()) n[0] += count;
        });
        return n[0];
    }

    /**
     * Replaces the chunk's sections (mods' generators fill sections of their own and hand them over): each given section's blocks are
     * written into this chunk; a null section empties that slice. Sections that are views of this chunk at their own height are kept.
     */
    public void setStorageArrays(legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] newArray) {
        if (newArray == null || newArray.length != 16) return;
        var air = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.airState();
        for (int i = 0; i < 16; i++) {
            var section = newArray[i];
            int base = i << 4;
            if (section != null && section.mcc$chunk() == this && section.getYLocation() == base) continue;
            if (section == null && isEmptyBetween(base, base + 15)) continue;
            try {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            var state = section == null ? air : section.get(x, y, z);
                            setBlockState(new BlockPos((this.x << 4) + x, base + y, (this.z << 4) + z), state == null ? air : state);
                        }
                    }
                }
            } catch (RuntimeException e) {
                // a section outside the generation region: left as it is
            }
        }
        var light = mcc$ownLight();
        if (light != null) for (int i = 0; i < 16; i++) if (newArray[i] != null) newArray[i].mcc$lightInto(light, i);
        mcc$sections = null;
    }

    /**
     * The chunk's entities by 16-block section (legacy y 0..255; entities below go to the first, above to the last): a snapshot
     * of the live entities, as the modern game keeps them in its own entity sections.
     */
    /** Phantom: {@link #getEntityLists()}. */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<Entity>[] entityLists;

    public static legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<Entity>[] mcc$get$entityLists(Chunk c) {
        return c.getEntityLists();
    }

    public static void mcc$set$entityLists(Chunk c, legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<Entity>[] lists) {
    }

    /** Re-lights the column at (x, z) after a block moved: the modern light engine does it on the block change. */
    public void relightBlock(int x, int y, int z) {
        if (world != null) world.checkLight(new BlockPos((this.x << 4) + (x & 15), y, (this.z << 4) + (z & 15)));
    }

    /** Skylight occlusion follows the blocks in the modern light engine; nothing to propagate. */
    public void propagateSkylightOcclusion(int x, int z) {
        var light = mcc$ownLight();
        if (light != null) light.gap(x, z);
    }

    @SuppressWarnings("unchecked")
    public legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<Entity>[] getEntityLists() {
        if (mcc$isBuilt() || mcc$alone()) return mcc$ownEntities();
        var out = new legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap[16];
        for (int i = 0; i < 16; i++) out[i] = new legacyconnector.v1_12_2.net.minecraft.util.ClassInheritanceMultiMap<>(Entity.class);
        if (world != null && world.mcc$levelObject() != null) {
            // presence check only: the entity query itself is guarded (empty off the server thread)
            int bx = x << 4, bz = z << 4;
            var box = new AxisAlignedBB(bx, -4096, bz, bx + 16, 4096, bz + 16);
            for (Object o : world.getEntitiesWithinAABB(Entity.class, box)) {
                if (!(o instanceof Entity e)) continue;
                int sx = net.minecraft.util.Mth.floor(Entity.mcc$get$posX(e)) >> 4, sz = net.minecraft.util.Mth.floor(Entity.mcc$get$posZ(e)) >> 4;
                if (sx != x || sz != z) continue;
                int section = Math.max(0, Math.min(15, net.minecraft.util.Mth.floor(Entity.mcc$get$posY(e)) >> 4));
                out[section].add(e);
            }
        }
        return out;
    }

    public legacyconnector.v1_12_2.net.minecraft.world.biome.Biome getBiome(BlockPos pos, legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider provider) {
        if (access == null && blockBiomeArray != null) { // a chunk of a mod's own, with biomes it was given
            var own = legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getBiomeForId(blockBiomeArray[(pos.getZ() & 15) << 4 | pos.getX() & 15] & 255);
            if (own != null) return own;
        }
        if (world != null && (access != null || world.mcc$level() != null)) return world.getBiomeForCoordsBody(pos); // not the provider: it may be the one asking
        return provider == null ? legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS : provider.getBiome(pos, legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS);
    }

    // ------------------------------------------------------------------ area W: legacy fields

    /** Phantom: redirected to {@link #mcc$get$dirty} (whether the chunk has unsaved changes; setting it marks the chunk). */
    @Deprecated
    public boolean dirty;
    /** Phantom: redirected to {@link #mcc$get$storageArrays} (the 16 sections, see {@link #getBlockStorageArray}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] storageArrays;
    /** Phantom: redirected to {@link #mcc$get$precipitationHeightMap} (per column: the y where rain and snow land). */
    @Deprecated
    public int[] precipitationHeightMap;

    public static boolean mcc$get$dirty(Chunk c) {
        return c.needsSaving(false);
    }

    public static void mcc$set$dirty(Chunk c, boolean v) {
        if (v) c.markDirty();
    }

    public static legacyconnector.v1_12_2.net.minecraft.world.chunk.storage.ExtendedBlockStorage[] mcc$get$storageArrays(Chunk c) {
        return c.getBlockStorageArray();
    }

    public static int[] mcc$get$precipitationHeightMap(Chunk c) {
        if (c.mcc$isBuilt()) return c.mcc$built().rain();
        int[] out = new int[256];
        if (c.access instanceof net.minecraft.world.level.chunk.LevelChunk live) { // read around each block a mod writes: no objects per column
            int min = live.getMinBuildHeight();
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    int top = live.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, i, j) + 1;
                    out[j << 4 | i] = top <= min ? org.kylebeep.legacyconnector.core.worldgen.WorldFloor.NO_BLOCK : top;
                }
            }
            return out;
        }
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                out[j << 4 | i] = c.getPrecipitationHeight(new BlockPos((c.x << 4) + i, 0, (c.z << 4) + j)).getY();
            }
        }
        return out;
    }
}
