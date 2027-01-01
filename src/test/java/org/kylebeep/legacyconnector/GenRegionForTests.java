package org.kylebeep.legacyconnector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.material.FluidState;

/** A generation region over a map of blocks that notes the block ticks it is asked to keep. As in the game, a write calls nothing on the block. */
public class GenRegionForTests extends WorldGenRegion {
    public Map<BlockPos, BlockState> blocks;
    /** {@code x y z block delay}, in the order they were asked for. */
    public List<String> ticks;
    /** The entities spawned into it. */
    public List<net.minecraft.world.entity.Entity> entities;
    private Map<ChunkPos, ChunkAccess> chunks;
    private ServerLevel level;

    private GenRegionForTests() {
        super(null, null, null, null);
    }

    private static class Chunk extends ProtoChunk {
        /** Whether it holds block entities ({@link GenRegionForTests#withTiles}). */
        private boolean tiles;
        /** Whether a write asks for one ({@link GenRegionForTests#withTiles(int, int)}). */
        private boolean wanted;

        Chunk(ChunkPos pos, int bottom, int height) {
            super(pos, net.minecraft.world.level.chunk.UpgradeData.EMPTY, sections(height / 16), new net.minecraft.world.ticks.ProtoChunkTicks<>(),
                    new net.minecraft.world.ticks.ProtoChunkTicks<>(), net.minecraft.world.level.LevelHeightAccessor.create(bottom, height), null, null);
        }

        private static net.minecraft.world.level.chunk.LevelChunkSection[] sections(int count) {
            var sections = new net.minecraft.world.level.chunk.LevelChunkSection[count];
            for (int i = 0; i < count; i++) {
                sections[i] = new net.minecraft.world.level.chunk.LevelChunkSection(new net.minecraft.world.level.chunk.PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,
                        Blocks.AIR.defaultBlockState(), net.minecraft.world.level.chunk.PalettedContainer.Strategy.SECTION_STATES), null);
            }
            return sections;
        }

        @Override public void markPosForPostprocessing(BlockPos pos) { }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return tiles ? super.getBlockEntity(pos) : null; }
        @Override public void removeBlockEntity(BlockPos pos) { if (tiles) super.removeBlockEntity(pos); }
    }

    /** A chunk's place in the region's cache, with its terrain done. */
    private static class Holder extends net.minecraft.server.level.GenerationChunkHolder {
        private final ChunkAccess chunk;

        Holder(ChunkAccess chunk) {
            super(chunk.getPos());
            this.chunk = chunk;
        }

        @Override public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) { return chunk; }
        @Override public int getTicketLevel() { return 0; }
        @Override public int getQueueLevel() { return 0; }
    }

    public static GenRegionForTests empty() throws ReflectiveOperationException {
        return empty(0);
    }

    private static GenRegionForTests empty(int beyond) throws ReflectiveOperationException {
        var region = Allocated.of(GenRegionForTests.class);
        region.below = region.above = beyond;
        region.blocks = new HashMap<>();
        region.ticks = new ArrayList<>();
        region.entities = new ArrayList<>();
        region.chunks = new HashMap<>();
        // what the features step may read: the terrain of the chunks beside the center
        var dependencies = new net.minecraft.world.level.chunk.status.ChunkDependencies(com.google.common.collect.ImmutableList.of(ChunkStatus.CARVERS, ChunkStatus.CARVERS));
        Allocated.set(region, WorldGenRegion.class, "generatingStep",
                new net.minecraft.world.level.chunk.status.ChunkStep(ChunkStatus.FEATURES, dependencies, dependencies, 1, (context, step, cache, chunk) -> null));
        Allocated.set(region, WorldGenRegion.class, "cache", net.minecraft.util.StaticCache2D.create(0, 0, 2, (x, z) -> new Holder(region.getChunk(x, z))));
        region.level = Allocated.of(ServerLevel.class);
        Allocated.set(region.level, net.minecraft.world.level.Level.class, "dimension", net.minecraft.world.level.Level.END); // its sea level needs no generator
        Allocated.set(region.level, ServerLevel.class, "server", Allocated.of(net.minecraft.server.dedicated.DedicatedServer.class));
        Allocated.set(region.level, net.minecraft.world.level.Level.class, "dimensionTypeRegistration", net.minecraft.core.Holder.direct(new net.minecraft.world.level.dimension.DimensionType(
                java.util.OptionalLong.empty(), true, false, false, true, 1.0, true, false, 0, 256, 256, net.minecraft.tags.BlockTags.INFINIBURN_OVERWORLD,
                net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0.0F,
                new net.minecraft.world.level.dimension.DimensionType.MonsterSettings(false, true, net.minecraft.util.valueproviders.ConstantInt.of(0), 0))));
        return region;
    }

    /** A region whose chunks count as there ({@code RegionChunks.readable}), so that the height of a column is read from its blocks. */
    public static GenRegionForTests readable() throws ReflectiveOperationException {
        var region = empty();
        Allocated.set(region, WorldGenRegion.class, "generatingStep", net.minecraft.world.level.chunk.status.ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES));
        return region;
    }

    /** Its step is over and the game has let go of its chunks: as in the game every read of one is refused. {@code live} is the level it was made for. */
    public GenRegionForTests over(ServerLevel live) throws ReflectiveOperationException {
        level = live;
        Allocated.set(this, WorldGenRegion.class, "cache", net.minecraft.util.StaticCache2D.create(0, 0, 1, (x, z) -> new Holder(getChunk(x, z)) {
            @Override public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) { return null; }
        }));
        over = true;
        return this;
    }

    /** A region of {@code live}, the level it is made for: asked for its sea level, its generator and its light as in the game. */
    public GenRegionForTests in(ServerLevel live) {
        level = live;
        try {
            Allocated.set(this, WorldGenRegion.class, "level", live);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return this;
    }

    /** Its dimension has no sky, so nothing is lit but by lamps. */
    public GenRegionForTests unlit() {
        var d = dimensionType();
        try {
            Allocated.set(this, WorldGenRegion.class, "dimensionType", new net.minecraft.world.level.dimension.DimensionType(d.fixedTime(), false, d.hasCeiling(), d.ultraWarm(), d.natural(),
                    d.coordinateScale(), d.bedWorks(), d.respawnAnchorWorks(), d.minY(), d.height(), d.logicalHeight(), d.infiniburn(), d.effectsLocation(), d.ambientLight(), d.monsterSettings()));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return this;
    }

    /** Puts {@code chunk} in its place in the region. */
    public GenRegionForTests with(ChunkAccess chunk) {
        chunks.put(chunk.getPos(), chunk);
        return this;
    }

    @Override public net.minecraft.world.level.lighting.LevelLightEngine getLightEngine() { return level.getLightEngine(); }

    private boolean over;

    /** Whether a read past the chunks around its middle is refused, as in the game. */
    public boolean ends;

    /** From here on its middle chunk holds block entities, and as in the game a block without one takes away what stood in its place. */
    public GenRegionForTests withTiles() {
        ((Chunk) getChunk(0, 0)).tiles = true;
        return this;
    }

    /** Makes this a region of the same dimension as the other one. */
    public GenRegionForTests beside(GenRegionForTests other) {
        level = other.level;
        return this;
    }

    /** The same for another chunk, whose block entities are made as in the game: a write leaves a note that one is wanted, the first question makes it. */
    public GenRegionForTests withTiles(int x, int z) {
        var chunk = (Chunk) getChunk(x, z);
        chunk.tiles = chunk.wanted = true;
        return this;
    }

    /** The biome everywhere; null: none is asked for. */
    public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome;

    /** Blocks the world has below y=0 and above y=256. */
    private int below, above;

    /** A region that has the modern overworld's bottom and top, y -64 to 320. */
    public static GenRegionForTests modernHeights() throws ReflectiveOperationException {
        return empty(64);
    }

    /** Whether its chunks save an entity the moment it is spawned, as in the game. */
    public boolean saves;

    @Override public boolean addFreshEntity(net.minecraft.world.entity.Entity entity) {
        if (saves) getChunk(entity.blockPosition()).addEntity(entity);
        return entities.add(entity);
    }
    @Override public net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> getBiome(BlockPos pos) { return biome; }
    @Override public ChunkPos getCenter() { return new ChunkPos(0, 0); }
    /** Whether it has only the chunks up to eight away, as the game's features step; false: it says yes to every chunk. */
    public boolean edge;
    @Override public boolean hasChunk(int x, int z) { return !edge || getCenter().getChessboardDistance(x, z) <= 8; }
    @Override public ServerLevel getLevel() { return level; }
    @Override public int getMinBuildHeight() { return -below; }
    @Override public int getMaxBuildHeight() { return 256 + above; }
    @Override public int getHeight() { return 256 + below + above; }
    @Override public ChunkAccess getChunk(int x, int z) {
        if (over) throw new AssertionError("a whole crash report for chunk " + x + ", " + z);
        return chunk(x, z);
    }
    private ChunkAccess chunk(int x, int z) { return chunks.computeIfAbsent(new ChunkPos(x, z), at -> new Chunk(at, -below, 256 + below + above)); }
    @Override public ChunkAccess getChunk(BlockPos pos) { return getChunk(pos.getX() >> 4, pos.getZ() >> 4); }
    @Override public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean must) { return chunk(x, z); }
    @Override public int getHeight(net.minecraft.world.level.levelgen.Heightmap.Types type, int x, int z) {
        int y = 256;
        while (y > 0 && !type.isOpaque().test(getBlockState(new BlockPos(x, y - 1, z)))) y--;
        return y;
    }
    @Override public BlockState getBlockState(BlockPos pos) {
        if (over) throw new AssertionError("a whole crash report for " + pos);
        if (ends && (Math.abs(pos.getX() >> 4) > 1 || Math.abs(pos.getZ() >> 4) > 1)) throw new IllegalStateException("Requested chunk unavailable during world generation: " + pos);
        return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
    }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public boolean setBlock(BlockPos pos, BlockState state, int flags, int limit) {
        BlockState before = blocks.put(pos.immutable(), state);
        if (before != null && before.hasBlockEntity() && !state.hasBlockEntity()) getChunk(pos).removeBlockEntity(pos);
        // generators' reads go past the region to the chunk's sections
        ChunkAccess chunk = getChunk(pos);
        if (state.hasBlockEntity() && chunk instanceof Chunk c && c.wanted) {
            var later = new net.minecraft.nbt.CompoundTag();
            later.putInt("x", pos.getX());
            later.putInt("y", pos.getY());
            later.putInt("z", pos.getZ());
            later.putString("id", "DUMMY");
            chunk.setBlockEntityNbt(later);
        }
        int section = chunk.getSectionIndex(pos.getY());
        if (section >= 0 && section < chunk.getSectionsCount()) chunk.getSection(section).setBlockState(pos.getX() & 15, pos.getY() & 15, pos.getZ() & 15, state, false);
        return true;
    }
    @Override public boolean setBlock(BlockPos pos, BlockState state, int flags) { return setBlock(pos, state, flags, 512); }
    @Override public void scheduleTick(BlockPos pos, net.minecraft.world.level.material.Fluid fluid, int delay) {
        ticks.add(pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid).getPath() + " " + delay);
    }
    @Override public void scheduleTick(BlockPos pos, Block block, int delay) {
        ticks.add(pos.getX() + " " + pos.getY() + " " + pos.getZ() + " " + (block == getBlockState(pos).getBlock() ? "itself" : block) + " " + delay);
    }
    @Override public void scheduleTick(BlockPos pos, Block block, int delay, net.minecraft.world.ticks.TickPriority priority) { scheduleTick(pos, block, delay); }
}
