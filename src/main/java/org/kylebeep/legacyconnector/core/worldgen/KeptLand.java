package org.kylebeep.legacyconnector.core.worldgen;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.ReadyChunks;

/**
 * The live land under a generation region a mod kept: once the region's step is over the game lets go of its chunks, and the region refuses every read with a
 * whole crash report. 1.7.10 and 1.12.2 had the live world there. It is read from threads of the mods' own, for which the server may be waiting, so only
 * chunks that are ready are read and nothing is loaded, made or waited for: a chunk that is not ready is empty. On the server thread one that is on its way
 * out is there too, and for a mod's late generator one that is only read yet ({@link ReadyChunks#atHand}).
 */
public final class KeptLand implements LevelReader {
    private final ServerLevel level;

    private KeptLand(ServerLevel level) {
        this.level = level;
    }

    /** What answers for a chunk the region has let go of; null when it has not, when it never had the chunk, or when the level has not got it ready. */
    public static KeptLand over(LevelReader region, int cx, int cz) {
        return RegionChunks.letGo(region, cx, cz) == null ? null : new KeptLand(((WorldGenRegion) region).getLevel());
    }

    /** The chunk a read finds: ready, or at hand ({@link ReadyChunks#atHand}). */
    private static LevelChunk here(ServerLevel level, int cx, int cz) {
        LevelChunk chunk = ReadyChunks.now(level, cx, cz);
        return chunk != null ? chunk : ReadyChunks.atHand(level, cx, cz);
    }

    /** What answers for a chunk that is not ready and still, or already, whole ({@link ReadyChunks#atHand}), else null. */
    public static KeptLand leaving(LevelAccessor level, int cx, int cz) {
        return level instanceof ServerLevel server && ReadyChunks.now(server, cx, cz) == null && ReadyChunks.atHand(server, cx, cz) != null ? new KeptLand(server) : null;
    }

    /**
     * What the reads round a block entity go through: {@link #leaving} where the level would load the chunk and wait for it, else {@code level}. A mod
     * can hold the block entity of such a chunk, so its views must not ask the level.
     */
    public static LevelReader at(LevelAccessor level, BlockPos pos) {
        KeptLand land = leaving(level, pos.getX() >> 4, pos.getZ() >> 4);
        return land != null ? land : level;
    }

    /**
     * What a read of this chunk may ask: the live land where a region has let go of it, null where a region has nothing to answer with, else
     * {@code level} itself.
     */
    public static LevelReader or(LevelReader level, int cx, int cz) {
        return !(level instanceof WorldGenRegion) || RegionChunks.readable(level, cx, cz) ? level : over(level, cx, cz);
    }

    /** Where a write to this place goes: the live level where a region has let go of the chunk, else {@code level} itself. */
    public static LevelAccessor live(LevelAccessor level, BlockPos pos) {
        return level instanceof WorldGenRegion region && RegionChunks.letGo(region, pos.getX() >> 4, pos.getZ() >> 4) != null ? region.getLevel() : level;
    }

    /** The block that stands there now, read without loading or waiting for a chunk; null where none can be read. */
    public static BlockState state(LevelAccessor level, BlockPos pos) {
        if (level == null || pos == null) return null;
        if (level instanceof ServerLevel server) {
            LevelChunk chunk = here(server, pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? null : server.isOutsideBuildHeight(pos) ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
        }
        LevelReader land = or(level, pos.getX() >> 4, pos.getZ() >> 4);
        return land == null ? null : land.getBlockState(pos);
    }

    private LevelChunk ready(BlockPos pos) {
        return here(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean must) {
        LevelChunk chunk = here(level, x, z);
        if (chunk != null || !must) return chunk;
        var pos = new ChunkPos(x, z);
        return new EmptyLevelChunk(level, pos, getUncachedNoiseBiome(pos.getMinBlockX() >> 2, getSeaLevel() >> 2, pos.getMinBlockZ() >> 2));
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return here(level, x, z) != null;
    }

    @Override
    public BlockState getBlockState(BlockPos pos) {
        LevelChunk chunk = isOutsideBuildHeight(pos) ? null : ready(pos);
        return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
    }

    @Override
    public FluidState getFluidState(BlockPos pos) {
        return getBlockState(pos).getFluidState();
    }

    /** What is there: the chunk's own question would also finish the waiting ones. */
    @Override
    public BlockEntity getBlockEntity(BlockPos pos) {
        LevelChunk chunk = ready(pos);
        return chunk == null ? null : chunk.getBlockEntities().get(pos);
    }

    /** A finished chunk has no height maps of world generation any more. */
    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        LevelChunk chunk = here(level, x >> 4, z >> 4);
        if (chunk == null) return getMinBuildHeight();
        Heightmap.Types kept = type == Heightmap.Types.WORLD_SURFACE_WG ? Heightmap.Types.WORLD_SURFACE
                : type == Heightmap.Types.OCEAN_FLOOR_WG ? Heightmap.Types.OCEAN_FLOOR : type;
        return chunk.getHeight(kept, x & 15, z & 15) + 1;
    }

    @Override
    public BiomeManager getBiomeManager() {
        return level.getBiomeManager().withDifferentSource(this);
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return level.getUncachedNoiseBiome(x, y, z);
    }

    @Override
    public BlockGetter getChunkForCollisions(int x, int z) {
        return here(level, x, z);
    }

    @Override
    public List<VoxelShape> getEntityCollisions(Entity entity, AABB box) {
        return List.of();
    }

    @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
    @Override public float getShade(Direction direction, boolean shade) { return level.getShade(direction, shade); }
    @Override public WorldBorder getWorldBorder() { return level.getWorldBorder(); }
    @Override public int getSkyDarken() { return level.getSkyDarken(); }
    @Override public boolean isClientSide() { return false; }
    @Override public int getSeaLevel() { return level.getSeaLevel(); }
    @Override public DimensionType dimensionType() { return level.dimensionType(); }
    @Override public RegistryAccess registryAccess() { return level.registryAccess(); }
    @Override public FeatureFlagSet enabledFeatures() { return level.enabledFeatures(); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
}
