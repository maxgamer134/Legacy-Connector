package org.kylebeep.legacyconnector.core.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkDependencies;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.ticks.TickPriority;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/**
 * The generation region a chunk's late population gets when the features step of another chunk runs it ({@link LatePopulation}). Its centre is the
 * populated chunk, so legacy code finds everything where the chunk's own step would have it. Only the chunks the running step holds take blocks:
 * those beside its own chunk. The ones further off may be finished, or be worked on by another thread; a block set there waits for its chunk
 * like any write past a region ({@link RegionChunks#writable}), one of a modern feature that a legacy generator runs too. {@link #ensureCanWrite}
 * says no for them all the same: the game's ores ask it and then write into the chunk itself.
 *
 * <p>Limit: so a modern feature that asks first (an ore vein, or any feature that starts in such a chunk) places nothing there.
 */
final class LateRegion extends WorldGenRegion {
    /** The running step's region; null for a chunk that holds itself alone ({@link #alone}). */
    private final WorldGenRegion held;
    private final int stood;

    /** @param stood the chunks beside the centre that were finished before it ({@link LatePopulation.Waiting#stood}) */
    LateRegion(WorldGenRegion held, ChunkAccess centre, int stood) {
        super(held.getLevel(), held.cache, PopulationOrder.stepAround(held, centre), centre);
        this.held = held;
        this.stood = stood;
    }

    private LateRegion(ServerLevel level, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess centre, int stood) {
        super(level, cache, aloneStep(), centre);
        this.held = null;
        this.stood = stood;
    }

    /**
     * The region of a population that runs in a later step of its own chunk ({@link LatePopulation#leftOver}). Such a step holds that chunk only: one beside it
     * may be finished, which takes no block from generation, or get its light on another thread right now. Blocks for all of them wait.
     */
    static LateRegion alone(ServerLevel level, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess centre, int stood) {
        return new LateRegion(level, cache, centre, stood);
    }

    /** The features step as far as the chunks beside the centre: a later step is given no others (C2ME makes its cache no wider). */
    static ChunkStep aloneStep() {
        ChunkStep step = ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES);
        return new ChunkStep(step.targetStatus(), new ChunkDependencies(step.directDependencies().asList().subList(0, 2)), step.accumulatedDependencies(),
                step.blockStateWriteRadius(), step.task());
    }

    /** Whether the chunk lies beside the centre and was finished before the centre had its features: no block may wait for it. */
    boolean stoodBefore(int cx, int cz) {
        int dx = cx - getCenter().x, dz = cz - getCenter().z;
        return Math.abs(dx) <= 1 && Math.abs(dz) <= 1 && (stood & LatePopulation.beside(dx, dz)) != 0;
    }

    /** Whether the running step may write into the chunk. */
    boolean holds(int cx, int cz) {
        return held == null ? getCenter().x == cx && getCenter().z == cz : held.getCenter().getChessboardDistance(cx, cz) <= 1;
    }

    @Override
    public boolean ensureCanWrite(BlockPos pos) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        if (getCenter().getChessboardDistance(cx, cz) <= 1 && !holds(cx, cz)) return false;
        return super.ensureCanWrite(pos);
    }

    @Override
    public boolean setBlock(BlockPos pos, BlockState state, int flags, int limit) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        if (getCenter().getChessboardDistance(cx, cz) > 1 || holds(cx, cz)) return super.setBlock(pos, state, flags, limit);
        if (isOutsideBuildHeight(pos) || RegionChunks.oldLand(this, pos)) return false;
        DeferredGenWrites.block(getLevel(), pos.immutable(), state);
        return true;
    }

    /** Whether a tick waits for its chunk like a block there ({@link DeferredGenWrites#tick}); one for land that stood before is dropped with its block. */
    private boolean waits(BlockPos pos, Object blockOrFluid, int delay, TickPriority priority) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        if (getCenter().getChessboardDistance(cx, cz) > 1 || holds(cx, cz)) return false;
        if (!RegionChunks.oldLand(this, pos)) DeferredGenWrites.tick(getLevel(), pos, blockOrFluid, delay, priority);
        return true;
    }

    @Override
    public void scheduleTick(BlockPos pos, Block block, int delay) {
        if (!waits(pos, block, delay, TickPriority.NORMAL)) super.scheduleTick(pos, block, delay);
    }

    @Override
    public void scheduleTick(BlockPos pos, Block block, int delay, TickPriority priority) {
        if (!waits(pos, block, delay, priority)) super.scheduleTick(pos, block, delay, priority);
    }

    @Override
    public void scheduleTick(BlockPos pos, Fluid fluid, int delay) {
        if (!waits(pos, fluid, delay, TickPriority.NORMAL)) super.scheduleTick(pos, fluid, delay);
    }

    @Override
    public void scheduleTick(BlockPos pos, Fluid fluid, int delay, TickPriority priority) {
        if (!waits(pos, fluid, delay, priority)) super.scheduleTick(pos, fluid, delay, priority);
    }

    @Override
    public boolean addFreshEntity(net.minecraft.world.entity.Entity entity) {
        return DeferredGenWrites.beyond(this, entity) ? DeferredGenWrites.entity(this, entity) : super.addFreshEntity(entity);
    }

    /** A chunk beside the centre that the running step does not hold can be at any stage: it is handed out as it is, where the region would throw. */
    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
        if (getCenter().getChessboardDistance(x, z) <= 1 && !holds(x, z)) {
            ChunkAccess chunk = present(x, z);
            if (chunk != null) return chunk;
        }
        return super.getChunk(x, z, status, load);
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ) {
        int cx = QuartPos.toSection(quartX), cz = QuartPos.toSection(quartZ);
        if (getCenter().getChessboardDistance(cx, cz) <= 1 && !holds(cx, cz)) {
            ChunkAccess chunk = present(cx, cz);
            if (chunk == null || !chunk.getPersistedStatus().isOrAfter(ChunkStatus.BIOMES)) return getUncachedNoiseBiome(quartX, quartY, quartZ);
        }
        return super.getNoiseBiome(quartX, quartY, quartZ);
    }

    private ChunkAccess present(int cx, int cz) {
        GenerationChunkHolder holder = cache.get(cx, cz);
        return holder == null ? null : holder.getChunkIfPresentUnchecked(ChunkStatus.EMPTY);
    }
}
