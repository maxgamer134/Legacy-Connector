package org.kylebeep.legacyconnector;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;

/** A server level's only chunk, at 2, 3: stone up to 40, as it stands on the disk. The game has read it, or handed it out, or let go of it. Nobody may wait for it. */
public final class ReadChunk extends ServerChunkCache {
    public static final int X = 2, Z = 3;

    private BlocksLevel level;
    private Holder holder;
    private Lights lights;
    private LevelChunk chunk;
    private ChunkAccess seen;

    private ReadChunk() {
        super(null, null, null, null, null, null, 0, 0, false, null, null, null);
    }

    public static ReadChunk of(BlocksLevel level) throws ReflectiveOperationException {
        ReadChunk source = Allocated.of(ReadChunk.class);
        source.level = level;
        source.holder = Allocated.of(Holder.class);
        source.holder.source = source;
        // the game's holder always has it: asked when a block entity is set and the players around are to be told
        Allocated.set(source.holder, ChunkHolder.class, "tickingChunkFuture", java.util.concurrent.CompletableFuture.completedFuture(ChunkHolder.UNLOADED_LEVEL_CHUNK));
        source.lights = Allocated.of(Lights.class);
        source.lights.asked = new ArrayList<>();
        source.lights.level = level;
        Allocated.set(level, BlocksLevel.class, "chunks", source);
        Allocated.set(level, ServerLevel.class, "chunkSource", source);
        Allocated.set(level, net.minecraft.world.level.Level.class, "thread", Thread.currentThread());
        level.asksItsChunks = true;
        Allocated.set(level, ServerLevel.class, "capListenerHolder", new net.neoforged.neoforge.capabilities.CapabilityListenerHolder());
        return source;
    }

    /** The game reads the finished chunk; it is not in the world yet. */
    public LevelChunk isRead() throws ReflectiveOperationException {
        chunk = fromDisk();
        ImposterProtoChunk read = Allocated.of(ImposterProtoChunk.class);
        Allocated.set(read, ImposterProtoChunk.class, "wrapped", chunk);
        seen = read;
        return chunk;
    }

    /** The game's own reading of what a save wrote; the level needs biomes and structures for it ({@link SavedLand}). */
    public LevelChunk isReadFrom(net.minecraft.nbt.CompoundTag tag) {
        seen = net.minecraft.world.level.chunk.storage.ChunkSerializer.read(level, level.places, null, new ChunkPos(X, Z), tag);
        chunk = ((ImposterProtoChunk) seen).getWrapped();
        return chunk;
    }

    /** The chunk was saved before it was finished. */
    public void isReadHalfFinished() throws ReflectiveOperationException {
        isRead();
        seen = Allocated.of(ProtoChunk.class);
        Allocated.set(seen, ChunkAccess.class, "chunkPos", new ChunkPos(X, Z));
    }

    /** It enters the world. */
    public void isNeeded() {
        chunk.loaded = true;
        seen = chunk;
        org.kylebeep.legacyconnector.core.LateWrites.entered(level, chunk); // (the load event)
    }

    /** The game lets go of it. */
    public void isGone() {
        chunk.loaded = false;
        seen = null;
    }

    /** The chunk as the game's table holds it. */
    public ChunkAccess seen() {
        return seen;
    }

    /** What the game asks before it writes a chunk to the disk. */
    public boolean wouldBeSaved() {
        return seen != null && seen.isUnsaved();
    }

    public List<BlockPos> lightAskedFor() {
        return lights.asked;
    }

    public int count(Block block) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(X * 16, -64, Z * 16, X * 16 + 15, 60, Z * 16 + 15)) if (chunk.getBlockState(p).is(block)) n++;
        return n;
    }

    private LevelChunk fromDisk() throws ReflectiveOperationException {
        LevelChunk c = Allocated.of(LevelChunk.class);
        Allocated.set(c, ChunkAccess.class, "chunkPos", new ChunkPos(X, Z));
        Allocated.set(c, ChunkAccess.class, "blockEntities", new HashMap<>());
        Allocated.set(c, ChunkAccess.class, "pendingBlockEntities", new HashMap<>());
        Allocated.set(c, ChunkAccess.class, "heightmaps", new HashMap<>());
        Allocated.set(c, ChunkAccess.class, "levelHeightAccessor", level);
        Allocated.set(c, LevelChunk.class, "level", level);
        LevelChunkSection[] sections = new LevelChunkSection[level.getSectionsCount()];
        for (int i = 0; i < sections.length; i++) {
            int bottom = level.getMinBuildHeight() + i * 16;
            var blocks = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
            for (int y = 0; y < 16 && bottom + y <= 40; y++) {
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) blocks.getAndSetUnchecked(x, y, z, Blocks.STONE.defaultBlockState());
            }
            sections[i] = new LevelChunkSection(blocks, null);
        }
        Allocated.set(c, ChunkAccess.class, "sections", sections);
        Allocated.set(c, ChunkAccess.class, "postProcessing", new it.unimi.dsi.fastutil.shorts.ShortList[sections.length]);
        Allocated.set(c, ChunkAccess.class, "skyLightSources", new ChunkSkyLightSources(level));
        Heightmap.primeHeightmaps(c, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR,
                Heightmap.Types.WORLD_SURFACE));
        c.setLightCorrect(true);
        c.setUnsaved(false);
        return c;
    }

    @Override
    public ChunkHolder getVisibleChunkIfPresent(long at) {
        return seen != null && at == ChunkPos.asLong(X, Z) ? holder : null;
    }

    @Override
    public LevelChunk getChunkNow(int x, int z) {
        return seen instanceof LevelChunk ready && x == X && z == Z ? ready : null;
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
    public ThreadedLevelLightEngine getLightEngine() {
        return lights;
    }

    @Override
    public ChunkGenerator getGenerator() {
        return null;
    }

    private static final class Lights extends ThreadedLevelLightEngine {
        private List<BlockPos> asked;
        private BlocksLevel level;

        private Lights() {
            super(null, null, false, null, null);
        }

        @Override
        public void checkBlock(BlockPos pos) {
            asked.add(pos);
        }

        @Override
        public void updateSectionStatus(net.minecraft.core.SectionPos pos, boolean empty) {}

        @Override
        public void retainData(ChunkPos chunk, boolean keep) {}

        @Override
        public void queueSectionData(net.minecraft.world.level.LightLayer layer, net.minecraft.core.SectionPos pos, net.minecraft.world.level.chunk.DataLayer data) {}

        @Override
        public net.minecraft.world.level.lighting.LayerLightEventListener getLayerListener(net.minecraft.world.level.LightLayer layer) {
            return net.minecraft.world.level.lighting.LayerLightEventListener.DummyLightLayerEventListener.INSTANCE;
        }

        @Override
        public int getMinLightSection() {
            return level.getMinSection() - 1;
        }

        @Override
        public int getMaxLightSection() {
            return level.getMaxSection() + 1;
        }
    }

    private static final class Holder extends ChunkHolder {
        private ReadChunk source;

        private Holder() {
            super(null, 0, null, null, null, null);
        }

        @Override
        public ChunkAccess getChunkIfPresent(ChunkStatus wanted) {
            return source.seen instanceof LevelChunk || wanted != ChunkStatus.FULL ? source.seen : null;
        }

        @Override
        public ChunkAccess getLatestChunk() {
            return source.seen;
        }

        @Override
        public int getTicketLevel() {
            return 33;
        }
    }
}
