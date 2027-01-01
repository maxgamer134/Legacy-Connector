package org.kylebeep.legacyconnector;

import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;

/** A server level's only chunk, at 2, 3: stone up to 40. The game hands it out, or only keeps it, or has let go of it. Nobody may ask for it to be loaded. */
public final class LeavingChunk extends ServerChunkCache {
    public static final int X = 2, Z = 3;

    /** Stands at 9, 41, 9 of the chunk, a note block on it. */
    public static final BlockState LEVER = Blocks.LEVER.defaultBlockState().setValue(net.minecraft.world.level.block.LeverBlock.FACE,
            net.minecraft.world.level.block.state.properties.AttachFace.FLOOR).setValue(net.minecraft.world.level.block.LeverBlock.POWERED, true);

    /** The chunk's blocks at two places of it for the level, which is read where the game hands the chunk out: a column of stone and the lever's. */
    public static java.util.Map<BlockPos, BlockState> blocks(int x, int z) {
        var blocks = new HashMap<BlockPos, BlockState>();
        for (int y = -64; y <= 40; y++) for (var at : new BlockPos[] {new BlockPos(x, y, z), new BlockPos(X * 16 + 9, y, Z * 16 + 9)}) blocks.put(at, Blocks.STONE.defaultBlockState());
        blocks.put(new BlockPos(X * 16 + 9, 41, Z * 16 + 9), LEVER);
        blocks.put(new BlockPos(X * 16 + 9, 42, Z * 16 + 9), Blocks.NOTE_BLOCK.defaultBlockState());
        return blocks;
    }

    private Whole chunk;
    private Holder holder;
    private boolean ready, kept;

    private LeavingChunk() {
        super(null, null, null, null, null, null, 0, 0, false, null, null, null);
    }

    public static LeavingChunk of(BlocksLevel level) throws ReflectiveOperationException {
        LeavingChunk source = Allocated.of(LeavingChunk.class);
        source.chunk = Allocated.of(Whole.class);
        Allocated.set(source.chunk, ChunkAccess.class, "chunkPos", new ChunkPos(X, Z));
        Allocated.set(source.chunk, ChunkAccess.class, "blockEntities", new HashMap<>());
        Allocated.set(source.chunk, ChunkAccess.class, "pendingBlockEntities", new HashMap<>());
        Allocated.set(source.chunk, LevelChunk.class, "tickersInLevel", new HashMap<>());
        source.chunk.others = new HashMap<>();
        Allocated.set(source.chunk, LevelChunk.class, "level", level);
        Allocated.set(source.chunk, ChunkAccess.class, "levelHeightAccessor", level);
        source.holder = Allocated.of(Holder.class);
        source.holder.source = source;
        Allocated.set(level, BlocksLevel.class, "chunks", source);
        Allocated.set(level, ServerLevel.class, "chunkSource", source);
        // what a block entity made in a chunk is told to, and the level that will run its first step
        Allocated.set(level, ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        Allocated.set(level, net.minecraft.world.level.Level.class, "freshBlockEntities", new java.util.ArrayList<>());
        Allocated.set(level, net.minecraft.world.level.Level.class, "pendingFreshBlockEntities", new java.util.ArrayList<>());
        source.isNeeded();
        return source;
    }

    /** A player is near: the first time, and when one comes back in time. */
    public void isNeeded() {
        ready = kept = chunk.loaded = true;
    }

    /** Nobody needs it fully loaded any more; its unload event has not been posted. */
    public void isOnItsWay() {
        ready = false;
    }

    /** The game has dropped it, and has not come to saving it. */
    public void isDropped() throws ReflectiveOperationException {
        ready = kept = false;
        var map = Allocated.of(Dropped.class);
        map.dropped = new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();
        map.dropped.put(ChunkPos.asLong(X, Z), holder);
        Allocated.set(this, ServerChunkCache.class, "chunkMap", map);
    }

    /** The game's chunk map with the chunks it dropped. */
    private static final class Dropped extends net.minecraft.server.level.ChunkMap implements org.kylebeep.legacyconnector.mixin.ChunkMapDroppedChunksAccess {
        private it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ChunkHolder> dropped;

        private Dropped() {
            super(null, null, null, null, null, null, null, null, null, null, null, 0, false);
        }

        @Override
        public it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ChunkHolder> legacyconnector$droppedChunks() {
            return dropped;
        }
    }

    /** The game takes the mark off, posts the unload event, saves it and lets go. */
    public void isGone() {
        ready = kept = chunk.loaded = false;
    }

    public void put(BlockEntity tile) {
        chunk.getBlockEntities().put(tile.getBlockPos(), tile);
    }

    /** A block of the chunk itself, without its block entity. */
    public void put(BlockPos pos, BlockState state) {
        chunk.others.put(pos, state);
    }

    /** The data of a block entity nobody has asked for since the chunk was read. */
    public void waits(BlockPos pos, BlockState state, net.minecraft.nbt.CompoundTag data) {
        put(pos, state);
        chunk.waits(pos, data);
    }

    public LevelChunk chunk() {
        return chunk;
    }

    @Override
    public ChunkHolder getVisibleChunkIfPresent(long at) {
        return kept && at == ChunkPos.asLong(X, Z) ? holder : null;
    }

    @Override
    public LevelChunk getChunkNow(int x, int z) {
        return ready && x == X && z == Z ? chunk : null;
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return getChunkNow(x, z) != null;
    }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
        if (load && !hasChunk(x, z)) throw new AssertionError("the server thread would wait for chunk " + x + "," + z);
        return getChunkNow(x, z);
    }

    @Override
    public ChunkGenerator getGenerator() {
        return null;
    }

    private static final class Holder extends ChunkHolder {
        private LeavingChunk source;

        private Holder() {
            super(null, 0, null, null, null, null);
        }

        @Override
        public ChunkAccess getChunkIfPresent(ChunkStatus wanted) {
            return source.ready ? source.chunk : null;
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus wanted) {
            return source.chunk;
        }

        @Override
        public ChunkAccess getLatestChunk() {
            return source.chunk;
        }

        @Override
        public int getTicketLevel() {
            return source.ready ? 33 : 34;
        }
    }

    private static final class Whole extends LevelChunk {
        private HashMap<BlockPos, BlockState> others;

        private Whole() {
            super(null, (ChunkPos) null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            if (others.containsKey(pos)) return others.get(pos);
            if ((pos.getX() & 15) == 9 && (pos.getZ() & 15) == 9) {
                if (pos.getY() == 41) return LEVER;
                if (pos.getY() == 42) return Blocks.NOTE_BLOCK.defaultBlockState();
            }
            return (pos.getY() <= 40 ? Blocks.STONE : Blocks.AIR).defaultBlockState();
        }

        private void waits(BlockPos pos, net.minecraft.nbt.CompoundTag data) {
            pendingBlockEntities.put(pos, data);
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return 40;
        }
    }
}
