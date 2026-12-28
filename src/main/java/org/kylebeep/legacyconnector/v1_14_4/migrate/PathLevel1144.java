package org.kylebeep.legacyconnector.v1_14_4.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.pathfinder.NodeEvaluator;
import net.minecraft.world.level.pathfinder.PathfindingContext;

/**
 * The chunks around a mob that path finding reads: 1.14's region was a {@code LevelReader}, and a mod's node evaluator takes and keeps it as one
 * ({@code prepare(level, mob)}, its {@code level} field). Since 1.15 it is a {@code PathNavigationRegion}, which is none; this is both. Like the game's
 * region it only reads chunks that are loaded.
 */
public final class PathLevel1144 extends PathNavigationRegion implements LevelReader {
    private PathLevel1144(Mob mob, int range) {
        super(mob.level(), mob.blockPosition().offset(-range, -range, -range), mob.blockPosition().offset(range, range, range));
    }

    private static PathLevel1144 around(Mob mob) {
        AttributeInstance follow = mob.getAttribute(Attributes.FOLLOW_RANGE);
        // the game's navigation asks for the follow range and 8 or 16 blocks more
        return new PathLevel1144(mob, (int) Math.min(follow == null ? 16.0 : follow.getValue(), 128.0) + 16);
    }

    /** Bridge argument: the region the game prepares a mod's evaluator with, as the level the mod's {@code prepare} takes. */
    public static LevelReader reader(PathNavigationRegion region, Mob mob) {
        return region instanceof PathLevel1144 own ? own : around(mob);
    }

    /** {@code super.prepare(level, mob)}, {@code evaluator.prepare(level, mob)}: the level a mod hands on, as the game's region. */
    public static PathNavigationRegion region(LevelReader level, Mob mob) {
        return level instanceof PathNavigationRegion region ? region : around(mob);
    }

    /** {@code evaluator.level} (null while the evaluator is not prepared). */
    public static LevelReader levelOf(NodeEvaluator evaluator) {
        var context = evaluator.currentContext;
        if (context == null) return null;
        if (context.level() instanceof LevelReader level) return level;
        return FOR_CONTEXT.computeIfAbsent(context, c -> around(evaluator.mob));
    }

    /** The level made for an evaluator whose class has no {@code prepare} of its own; gone with the evaluator's context, when the path is found. */
    private static final Map<PathfindingContext, PathLevel1144> FOR_CONTEXT = Collections.synchronizedMap(new WeakHashMap<>());

    private ChunkAccess loaded(int x, int z) {
        int i = x - centerX;
        int j = z - centerZ;
        return i >= 0 && i < chunks.length && j >= 0 && j < chunks[i].length ? chunks[i][j] : null;
    }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean required) {
        ChunkAccess chunk = loaded(x, z);
        if (chunk != null || !required) return chunk;
        return new EmptyLevelChunk(level, new ChunkPos(x, z), registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS));
    }

    // the region has private methods of these two shapes: a call on this class must find these

    @Override
    public ChunkAccess getChunk(int x, int z) {
        return getChunk(x, z, ChunkStatus.FULL, true);
    }

    @Override
    public ChunkAccess getChunk(BlockPos pos) {
        return getChunk(pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Override
    public boolean hasChunk(int x, int z) {
        return loaded(x, z) != null;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        ChunkAccess chunk = loaded(x >> 4, z >> 4);
        return chunk == null ? getMinY() : chunk.getHeight(type, x & 15, z & 15) + 1;
    }

    @Override
    public int getSkyDarken() {
        return level.getSkyDarken();
    }

    @Override
    public BiomeManager getBiomeManager() {
        return level.getBiomeManager();
    }

    @Override
    public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
        return level.getUncachedNoiseBiome(x, y, z);
    }

    @Override
    public boolean isClientSide() {
        return level.isClientSide();
    }

    @Override
    public int getSeaLevel() {
        return level.getSeaLevel();
    }

    @Override
    public DimensionType dimensionType() {
        return level.dimensionType();
    }

    @Override
    public RegistryAccess registryAccess() {
        return level.registryAccess();
    }

    @Override
    public FeatureFlagSet enabledFeatures() {
        return level.enabledFeatures();
    }

    @Override
    public float getShade(Direction direction, boolean shade) {
        return level.getShade(direction, shade);
    }

    @Override
    public LevelLightEngine getLightEngine() {
        return level.getLightEngine();
    }
}
