package org.kylebeep.legacyconnector.v1_15_2.world;

import com.mojang.serialization.MapCodec;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.kylebeep.legacyconnector.v1_15_2.migrate.Misc1152;
import org.kylebeep.legacyconnector.v1_16_5.world.GeneratorBridge1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The super class of a chunk generator a 1.15 mod makes ({@code extends ChunkGenerator}, {@code super(level, biomeSource, settings)};
 * {@code SuperStandIn1165Pass} puts it between). It has 1.15's generation steps, each called from 1.21.1's step of the same purpose; the base step does
 * what the game's does, with the arguments 1.15 did not pass kept for the thread while the mod's step runs. A step that throws is logged once per class
 * and leaves the chunk as it is: a generator must never throw. 1.15 worlds were the blocks 0 to 255.
 */
public abstract class LegacyChunkGenerator1152 extends ChunkGenerator {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.15.2");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    protected final LevelAccessor level;
    protected final long seed;
    protected final LegacyGeneratorSettings1152 settings;

    protected LegacyChunkGenerator1152(LevelAccessor level, BiomeSource source, LegacyGeneratorSettings1152 settings) {
        super(source);
        this.level = level;
        this.seed = Misc1152.worldSeed(level);
        this.settings = settings == null ? new LegacyGeneratorSettings1152() : settings;
    }

    /** The 1.21.1 arguments of the step running on this thread. */
    private static final class Step {
        WorldGenRegion region;
        BiomeManager biomes;
        RandomState random;
        StructureManager structures;
        ChunkAccess chunk;
        RegistryAccess registries;
        ChunkGeneratorStructureState state;
        Holder<Biome> biome;
    }

    private static final ThreadLocal<Step> STEP = new ThreadLocal<>();
    /** The world's random state, from the last step that had one (the height questions of 1.15 pass none). */
    private volatile RandomState lastRandom;

    private void run(String name, Step step, Runnable body) {
        if (step.random != null) lastRandom = step.random;
        Step was = STEP.get();
        STEP.set(step);
        try {
            body.run();
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(getClass().getName() + "." + name)) {
                LOG.error("The 1.15 chunk generator {} failed in {}; the chunk keeps what it has", getClass().getName(), name, e);
            }
        } finally {
            if (was == null) STEP.remove(); else STEP.set(was);
        }
    }

    private static Step step(RandomState random, StructureManager structures, ChunkAccess chunk) {
        Step s = new Step();
        s.random = random;
        s.structures = structures;
        s.chunk = chunk;
        return s;
    }

    // ------------------------------------------------------------------ 1.15's methods

    public void createBiomes(ChunkAccess chunk) {
        RandomState random = lastRandom;
        chunk.fillBiomesFromNoise(biomeSource, random == null ? Climate.empty() : random.sampler());
    }

    // 1.14.4's forms of the steps 1.15 gave a biome manager or a region: 1.15's form does what 1.14.4's does until a mod overrides one of them, so the
    // override of either version is asked and its super call reaches the step

    protected Biome getCarvingBiome(ChunkAccess chunk) {
        return chunk.getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(chunk.getPos().getMinBlockX()), 0,
                net.minecraft.core.QuartPos.fromBlock(chunk.getPos().getMinBlockZ())).value();
    }

    protected Biome getDecorationBiome(WorldGenRegion region, BlockPos pos) {
        return region.getBiome(pos).value();
    }

    public void applyCarvers(ChunkAccess chunk, GenerationStep.Carving carving) {
        Step s = STEP.get();
        if (s == null || s.region == null) return;   // outside the step there is no region to carve with
        BiomeManager biomes = s.biomes != null ? s.biomes : s.region.getBiomeManager();
        GeneratorBridge1165.carvers(this, s.region, seed, s.random, biomes, s.structures, chunk, carving);
    }

    public void buildSurfaceAndBedrock(ChunkAccess chunk) {}

    public void createStructures(ChunkAccess chunk, ChunkGenerator generator, StructureTemplateManager templates) {
        Step s = STEP.get();
        if (s != null && s.state != null) super.createStructures(s.registries, s.state, s.structures, chunk, templates);
    }

    /** The region of the step running on this thread, null outside one that has it. */
    protected static WorldGenRegion stepRegion() {
        Step s = STEP.get();
        return s == null ? null : s.region;
    }

    protected Biome getCarvingOrDecorationBiome(BiomeManager biomes, BlockPos pos) {
        return biomes.getBiome(pos).value();
    }

    public void applyCarvers(BiomeManager biomes, ChunkAccess chunk, GenerationStep.Carving carving) {
        Step s = STEP.get();
        if (s != null) s.biomes = biomes;
        applyCarvers(chunk, carving);
    }

    public BlockPos findNearestMapFeature(Level level, String name, BlockPos pos, int radius, boolean skipKnown) {
        return null;
    }

    public void applyBiomeDecoration(WorldGenRegion region) {
        Step s = STEP.get();
        if (s != null && s.chunk != null) super.applyBiomeDecoration(region, s.chunk, s.structures);
        else {
            super.applyBiomeDecoration(region, region.getChunk(region.getCenter().x(), region.getCenter().z()),
                    region.getLevel().structureManager().forWorldGenRegion(region));
        }
    }

    public void buildSurfaceAndBedrock(WorldGenRegion region, ChunkAccess chunk) {
        buildSurfaceAndBedrock(chunk);
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        baseSpawnOriginalMobs(region);
    }

    public LegacyGeneratorSettings1152 getSettings() {
        return settings;
    }

    public abstract int getSpawnHeight();

    public void tickCustomSpawners(ServerLevel level, boolean monsters, boolean animals) {}

    public long getSeed() {
        return seed;
    }

    @Override
    public int getGenDepth() {
        return baseGenDepth();
    }

    @Override
    public int getSeaLevel() {
        return baseSeaLevel();
    }

    public List<MobSpawnSettings.SpawnerData> getMobsAt(MobCategory category, BlockPos pos) {
        Step s = STEP.get();
        if (s != null && s.biome != null) return super.getMobsAt(s.biome, s.structures, category, pos).unwrap();
        return level.getBiome(pos).value().getMobSettings().getMobs(category).unwrap();
    }

    public void createStructures(BiomeManager biomes, ChunkAccess chunk, ChunkGenerator generator, StructureTemplateManager templates) {
        createStructures(chunk, generator, templates);
    }

    public void createReferences(LevelAccessor level, ChunkAccess chunk) {
        Step s = STEP.get();
        if (s != null && level instanceof WorldGenLevel w) super.createReferences(w, s.structures, chunk);
    }

    public abstract void fillFromNoise(LevelAccessor level, ChunkAccess chunk);

    /** The height above the highest block of the kind. */
    public abstract int getBaseHeight(int x, int z, Heightmap.Types type);

    public int getFirstFreeHeight(int x, int z, Heightmap.Types type) {
        return getBaseHeight(x, z, type);
    }

    public int getFirstOccupiedHeight(int x, int z, Heightmap.Types type) {
        return getBaseHeight(x, z, type) - 1;
    }

    // ------------------------------------------------------------------ what the base answers (also for the methods the loader adds to a
    // generator that never wrote them, forward/1.16.5/mc-defaults.tsv: GeneratorBridge1165 asks here)

    public int baseGenDepth() {
        return 256;
    }

    public int baseSeaLevel() {
        return 63;
    }

    public void baseSpawnOriginalMobs(WorldGenRegion region) {}

    // ------------------------------------------------------------------ 1.21.1's steps

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return MapCodec.unit(this);   // never written: the dimension's file names the mod's dimension (CodeDimensionGenerator)
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState random, Blender blender, StructureManager structures, ChunkAccess chunk) {
        run("createBiomes", step(random, structures, chunk), () -> createBiomes(chunk));
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
            GenerationStep.Carving carving) {
        carve(region, random, biomes, structures, chunk, carving);
    }

    /** The carving step: the mod's {@code applyCarvers(biomes, chunk, carving)}. */
    public final void carve(WorldGenRegion region, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
            GenerationStep.Carving carving) {
        Step s = step(random, structures, chunk);
        s.region = region;
        run("applyCarvers", s, () -> applyCarvers(biomes, chunk, carving));
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel region, ChunkAccess chunk, StructureManager structures) {
        if (!(region instanceof WorldGenRegion r)) {
            super.applyBiomeDecoration(region, chunk, structures);
            return;
        }
        run("applyBiomeDecoration", step(null, structures, chunk), () -> applyBiomeDecoration(r));
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        Step s = step(random, structures, chunk);
        s.region = region;
        run("buildSurfaceAndBedrock", s, () -> buildSurfaceAndBedrock(region, chunk));
    }

    @Override
    public int getSpawnHeight(LevelHeightAccessor height) {
        return getSpawnHeight();
    }

    @Override
    public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structures, MobCategory category, BlockPos pos) {
        Step s = step(null, structures, null);
        s.biome = biome;
        List<?>[] out = new List<?>[1];
        run("getMobsAt", s, () -> out[0] = getMobsAt(category, pos));
        @SuppressWarnings("unchecked")
        List<MobSpawnSettings.SpawnerData> list = (List<MobSpawnSettings.SpawnerData>) out[0];
        return list == null ? WeightedRandomList.create() : WeightedRandomList.create(list);
    }

    @Override
    public void createStructures(RegistryAccess registries, ChunkGeneratorStructureState state, StructureManager structures, ChunkAccess chunk,
            StructureTemplateManager templates) {
        Step s = step(state.randomState(), structures, chunk);
        s.registries = registries;
        s.state = state;
        BiomeManager biomes = level == null ? null : level.getBiomeManager();
        run("createStructures", s, () -> createStructures(biomes, chunk, this, templates));
    }

    @Override
    public void createReferences(WorldGenLevel region, StructureManager structures, ChunkAccess chunk) {
        run("createReferences", step(null, structures, chunk), () -> createReferences((LevelAccessor) region, chunk));
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        LevelAccessor region = levelOf(structures);
        run("fillFromNoise", step(random, structures, chunk), () -> fillFromNoise(region, chunk));
        return CompletableFuture.completedFuture(chunk);
    }

    private LevelAccessor levelOf(StructureManager structures) {
        LevelAccessor of = structures == null ? null : ((org.kylebeep.legacyconnector.mixin.StructureManagerLevelAccess) structures).legacyconnector$level();
        return of == null ? level : of;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor height, RandomState random) {
        if (random != null) lastRandom = random;
        int[] out = {height.getMinY()};
        run("getBaseHeight", step(random, null, null), () -> out[0] = getBaseHeight(x, z, type));
        return out[0];
    }

    /** 1.15 generators answered heights only: the column is the settings' block up to the ground and their fluid up to the sea. */
    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
        int ground = getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, height, random);
        int sea = getSeaLevel();
        BlockState[] states = new BlockState[Math.max(1, Math.min(getGenDepth(), 256))];
        Arrays.fill(states, Blocks.AIR.defaultBlockState());
        for (int y = 0; y < states.length; y++) {
            if (y < ground) states[y] = settings.getDefaultBlock();
            else if (y < sea) states[y] = settings.getDefaultFluid();
        }
        return new NoiseColumn(0, states);
    }

    @Override
    public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {}
}
