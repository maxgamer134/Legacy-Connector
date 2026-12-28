package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ConfiguredSurfaceBuilder1165;
import org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A 1.16 mod's noise generator in a world made with 1.16's terrain. 1.16 world types built {@code new NoiseChunkGenerator(source, seed, settings)}
 * (or a subclass: Quark's realistic type overrides {@code fillNoiseColumn}); the layer turns that into 1.21.1's noise generator, whose density router
 * never calls 1.16's column method. In a world whose generator carries the marker ({@link WorldTypeGenerator1165}, new worlds) this generator
 * stands in front of the mod's and runs 1.16's own steps ({@link NoiseTerrain1165}):
 * <ul>
 *   <li>noise: 1.16's noises seeded from the world seed as 1.16 seeded them, the mod's {@code fillNoiseColumn} override per noise column (else
 *       1.16's: the 5x5 biome depth and scale blend; from the 1.16 biome number when 1.16's layers give the biomes), 1.16's trilinear interpolation,
 *       stone below positive density, water up to the sea level; structures adapt the terrain through 1.21.1's beardifier (the same kernel 1.16
 *       used);</li>
 *   <li>surface: each column's 1.16 surface builder (the biome's) with 1.16's surface noise and chunk random, then 1.16's bedrock floor;</li>
 *   <li>carvers: 1.16's carver loop ({@link GeneratorBridge1165#defaultCarvers}: no aquifers, as 1.16 had none);</li>
 *   <li>heights for structures and spawn: 1.16's column, y 0 to 256 inside the level's -64 to 320 (below 0 is empty, as under 1.16's floor).</li>
 * </ul>
 * The biome source answers 1.16's layers when it is 1.16's overworld source ({@link OverworldBiomeSource1165#useLayers}). A step the mod's class
 * overrides (its own surface, carvers, biomes or decoration) stays the mod's. A generator with its own {@code fillFromNoise} is not wrapped: its
 * calls of 1.16's noise methods answer from its 1.16 terrain instead ({@link #forWorldType}). Never saved: the world type's generator is.
 */
public final class NoiseGenerator1165 extends ChunkGenerator {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    /** The 1.16 terrain of each mod generator in a world with 1.16 terrain, by identity (a mod's calls of 1.16's noise methods read it). */
    private static final Map<Object, NoiseTerrain1165> TERRAINS = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();

    /** Never decoded: the world type's generator ({@link WorldTypeGenerator1165}) is what a world saves. */
    private static final MapCodec<NoiseGenerator1165> CODEC = new MapCodec<>() {
        @Override
        public <T> Stream<T> keys(DynamicOps<T> ops) {
            return Stream.empty();
        }

        @Override
        public <T> DataResult<NoiseGenerator1165> decode(DynamicOps<T> ops, MapLike<T> input) {
            return DataResult.error(() -> "1.16 terrain is saved by its world type's generator");
        }

        @Override
        public <T> RecordBuilder<T> encode(NoiseGenerator1165 input, DynamicOps<T> ops, RecordBuilder<T> prefix) {
            return prefix;
        }
    };

    private final NoiseBasedChunkGenerator mod;
    private final NoiseTerrain1165 terrain;
    private final NoiseGeneratorSettings settings;
    private final BlockState block;
    private final BlockState fluid;
    /** The mod's own {@code fillNoiseColumn}, or null. */
    private final MethodHandle column;
    private final boolean ownSurface;
    private final boolean ownCarvers;
    private final boolean ownBiomes;
    private final boolean ownDecoration;

    NoiseGenerator1165(NoiseBasedChunkGenerator mod, long seed) {
        super(mod.getBiomeSource());
        this.mod = mod;
        this.settings = mod.generatorSettings().value();
        this.block = settings.defaultBlock();
        this.fluid = settings.defaultFluid();
        this.terrain = TERRAINS.computeIfAbsent(mod, g -> terrainFor(mod, seed));
        if (biomeSource instanceof OverworldBiomeSource1165 overworld) overworld.useLayers();
        Class<?> c = mod.getClass();
        this.column = COLUMN_OVERRIDES.get(c).orElse(null);
        this.ownSurface = overrides(c, "buildSurface", WorldGenRegion.class, StructureManager.class, RandomState.class, ChunkAccess.class);
        this.ownCarvers = overrides(c, "applyCarvers", WorldGenRegion.class, long.class, RandomState.class, BiomeManager.class, StructureManager.class,
                ChunkAccess.class, GenerationStep.Carving.class);
        this.ownBiomes = overrides(c, "createBiomes", RandomState.class, Blender.class, StructureManager.class, ChunkAccess.class);
        this.ownDecoration = overrides(c, "applyBiomeDecoration", WorldGenLevel.class, ChunkAccess.class, StructureManager.class);
    }

    /**
     * The generator a world type's {@code built} generator runs as in a world with 1.16's terrain: this one in front of a 1.16 noise generator whose
     * biomes are 1.16's (any source but 1.21.1's climate source: its biomes follow the 1.21 terrain, not depth and scale) and which fills itself
     * the 1.16 way. A noise generator that fills chunks itself keeps doing so, with 1.16's noise methods answered from its 1.16 terrain. 1.16's
     * overworld source answers 1.16's layers in either case (and under a generator of the mod's own, such as a sky world's).
     */
    public static ChunkGenerator forWorldType(ChunkGenerator built, long seed) {
        if (built == null) return null;
        if (built instanceof NoiseBasedChunkGenerator noise) {
            TERRAINS.computeIfAbsent(noise, g -> terrainFor(noise, seed));
            if (hostable(noise)) return new NoiseGenerator1165(noise, seed);
        }
        if (built.getBiomeSource() instanceof OverworldBiomeSource1165 overworld) overworld.useLayers();
        return built;
    }

    /** Whether 1.16's steps can run in front of {@code g} (see {@link #forWorldType}). */
    static boolean hostable(NoiseBasedChunkGenerator g) {
        return g.getBiomeSource().getClass() != MultiNoiseBiomeSource.class
                && !overrides(g.getClass(), "fillFromNoise", Blender.class, RandomState.class, StructureManager.class, ChunkAccess.class);
    }

    /** 1.16's terrain of a 1.16 noise generator: its settings' 1.16 values (the game's settings: 1.16 vanilla's of that kind, 256 high). */
    static NoiseTerrain1165 terrainFor(NoiseBasedChunkGenerator g, long seed) {
        NoiseGeneratorSettings s = g.generatorSettings().value();
        NoiseSettings noise = s.noiseSettings();
        NoiseSettings1165.Legacy own = NoiseSettings1165.own(noise);
        NoiseSettings1165.Legacy legacy = NoiseSettings1165.legacy(noise);
        int height = own != null || legacy != NoiseSettings1165.OVERWORLD ? noise.height() : 256;
        return new NoiseTerrain1165(legacy, height, noise.noiseSizeHorizontal(), noise.noiseSizeVertical(), s.seaLevel(), seed);
    }

    /** Whether {@code c} (a subclass of the noise generator) declares {@code name(params)} itself. */
    static boolean overrides(Class<?> c, String name, Class<?>... params) {
        for (Class<?> k = c; k != null && k != NoiseBasedChunkGenerator.class && k != ChunkGenerator.class; k = k.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(k, name, params)) return true;
        }
        return false;
    }

    /** A mod class's own 1.16 {@code fillNoiseColumn(double[], int, int)}, as (generator, column, x, z). */
    private static final ClassValue<Optional<MethodHandle>> COLUMN_OVERRIDES = new ClassValue<>() {
        @Override
        protected Optional<MethodHandle> computeValue(Class<?> c) {
            for (Class<?> k = c; k != null && k != NoiseBasedChunkGenerator.class && k != ChunkGenerator.class; k = k.getSuperclass()) {
                MethodHandle m = org.kylebeep.legacyconnector.util.OwnMethods.own(k, "fillNoiseColumn", double[].class, int.class, int.class);
                if (m != null && m.type().returnType() == void.class) {
                    return Optional.of(m.asType(MethodType.methodType(void.class, Object.class, double[].class, int.class, int.class)));
                }
            }
            return Optional.empty();
        }
    };

    private void failed(String step, Throwable t) {
        if (FAILED.add(mod.getClass().getName() + "." + step)) {
            LOG.error("1.16 terrain of {}: {} failed; the chunk keeps what it has (logged once)", mod.getClass().getName(), step, t);
        }
    }

    // --- the biome part of a column ---

    /** The 1.16 depth and scale of a 1.16 biome number: 1.16.5's for its biomes, the recorded or inferred ones of a mod's biome. */
    static long terrainOfNumber(int number) {
        long vanilla = NoiseTerrain1165.vanilla(number);
        if (vanilla != NoiseTerrain1165.NONE) return vanilla;
        net.minecraft.resources.ResourceKey<Biome> key = LegacyBiomeIds1165.key(number);
        String id = key == null ? null : key.identifier().toString();
        return NoiseTerrain1165.pack(BiomeTerrain1165.depth(id), BiomeTerrain1165.scale(id));
    }

    /** The 1.16 depth and scale at noise cell {@code x, z} of {@code source} (1.16 asked the biome at the sea level's quart height). */
    static long terrainAt(BiomeSource source, int seaLevel, int x, int z, Climate.Sampler sampler) {
        if (source instanceof OverworldBiomeSource1165 overworld && overworld.layered()) return terrainOfNumber(overworld.legacyNumber(x, z));
        Biome biome = sampler != null ? source.getNoiseBiome(x, seaLevel, z, sampler).value() : Biomes1165.getNoiseBiome(source, x, seaLevel, z);
        return NoiseTerrain1165.pack(Biomes1165.getDepth(biome), Biomes1165.getScale(biome));
    }

    /** The columns of this generator: the mod's override when it has one, else 1.16's, reading biomes through {@code terrainLookup}. */
    private NoiseTerrain1165.Columns columns(NoiseTerrain1165.Terrain terrainLookup) {
        if (column != null) {
            return (values, x, z) -> {
                try {
                    column.invokeExact((Object) mod, values, x, z);
                } catch (Throwable t) {
                    failed("fillNoiseColumn", t);
                    terrain.fillNoiseColumn(values, x, z, terrainLookup);
                }
            };
        }
        return (values, x, z) -> terrain.fillNoiseColumn(values, x, z, terrainLookup);
    }

    private NoiseTerrain1165.Columns columns(Climate.Sampler sampler) {
        return columns((x, z) -> terrainAt(biomeSource, terrain.seaLevel, x, z, sampler));
    }

    // --- the steps ---

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        try {
            fill(chunk, structures, random.sampler());
        } catch (RuntimeException | LinkageError e) {
            failed("fillFromNoise", e);
        }
        return CompletableFuture.completedFuture(chunk);
    }

    /** 1.16's {@code fillFromNoise}: the chunk's noise cells, interpolated in slices along x, as 1.16 filled them. */
    void fill(ChunkAccess chunk, StructureManager structures, Climate.Sampler sampler) {
        ChunkPos pos = chunk.getPos();
        int cw = terrain.cellWidth;
        int ch = terrain.cellHeight;
        int cy = terrain.cellCountY;
        int cells = 16 / cw;
        int x0 = pos.x * cells;
        int z0 = pos.z * cells;
        // the depth and scale of the cells the chunk's columns blend (5x5 around each), read once
        int gx = x0 - 2;
        int gz = z0 - 2;
        int size = cells + 5;
        long[] grid = new long[size * size];
        for (int i = 0; i < size; i++) {
            for (int k = 0; k < size; k++) grid[i * size + k] = terrainAt(biomeSource, terrain.seaLevel, gx + i, gz + k, sampler);
        }
        NoiseTerrain1165.Columns columns = columns((x, z) -> {
            int i = x - gx;
            int k = z - gz;
            return i >= 0 && i < size && k >= 0 && k < size ? grid[i * size + k] : terrainAt(biomeSource, terrain.seaLevel, x, z, sampler);
        });
        double[][][] slices = new double[2][cells + 1][cy + 1];
        for (int k = 0; k <= cells; k++) columns.fill(slices[0][k], x0, z0 + k);
        Beardifier beard = structures == null ? null : Beardifier.forStructuresInChunk(structures, pos);
        Heightmap oceanFloor = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        int minY = chunk.getMinY();
        int maxY = (chunk.getMaxY() + 1);
        int baseX = pos.getMinBlockX();
        int baseZ = pos.getMinBlockZ();
        for (int i = 0; i < cells; i++) {
            for (int k = 0; k <= cells; k++) columns.fill(slices[1][k], x0 + i + 1, z0 + k);
            for (int k = 0; k < cells; k++) {
                for (int j = cy - 1; j >= 0; j--) {
                    double x0z0y0 = slices[0][k][j];
                    double x0z1y0 = slices[0][k + 1][j];
                    double x1z0y0 = slices[1][k][j];
                    double x1z1y0 = slices[1][k + 1][j];
                    double x0z0y1 = slices[0][k][j + 1];
                    double x0z1y1 = slices[0][k + 1][j + 1];
                    double x1z0y1 = slices[1][k][j + 1];
                    double x1z1y1 = slices[1][k + 1][j + 1];
                    for (int yy = ch - 1; yy >= 0; yy--) {
                        int y = j * ch + yy;
                        if (y < minY || y >= maxY) continue;
                        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
                        double ty = (double) yy / ch;
                        double z0x0 = net.minecraft.util.Mth.lerp(ty, x0z0y0, x0z0y1);
                        double z0x1 = net.minecraft.util.Mth.lerp(ty, x1z0y0, x1z0y1);
                        double z1x0 = net.minecraft.util.Mth.lerp(ty, x0z1y0, x0z1y1);
                        double z1x1 = net.minecraft.util.Mth.lerp(ty, x1z1y0, x1z1y1);
                        for (int xx = 0; xx < cw; xx++) {
                            int x = baseX + i * cw + xx;
                            int lx = x & 15;
                            double tx = (double) xx / cw;
                            double z0v = net.minecraft.util.Mth.lerp(tx, z0x0, z0x1);
                            double z1v = net.minecraft.util.Mth.lerp(tx, z1x0, z1x1);
                            for (int zz = 0; zz < cw; zz++) {
                                int z = baseZ + k * cw + zz;
                                int lz = z & 15;
                                double tz = (double) zz / cw;
                                double d = net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.lerp(tz, z0v, z1v) / 200.0, -1.0, 1.0);
                                d = d / 2.0 - d * d * d / 24.0;
                                if (beard != null) d += beard.compute(new DensityFunction.SinglePointContext(x, y, z));
                                BlockState state = terrain.baseState(d, y, block, fluid);
                                if (state == AIR) continue;
                                section.setBlockState(lx, y & 15, lz, state, false);
                                oceanFloor.update(lx, y, lz, state);
                                surface.update(lx, y, lz, state);
                            }
                        }
                    }
                }
            }
            double[][] swap = slices[0];
            slices[0] = slices[1];
            slices[1] = swap;
        }
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        if (ownSurface) {
            mod.buildSurface(region, structures, random, chunk);
            return;
        }
        try {
            surface(region, chunk);
        } catch (RuntimeException | LinkageError e) {
            failed("buildSurface", e);
        }
    }

    /** 1.16's {@code buildSurfaceAndBedrock}: each column's surface builder (the biome's, 1.16's surface noise, the chunk's random), then bedrock. */
    void surface(WorldGenRegion region, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        java.util.Random random = new java.util.Random((long) pos.x * 341873128712L + (long) pos.z * 132897987541L);
        long seed = region.getSeed();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = pos.getMinBlockX() + lx;
                int z = pos.getMinBlockZ() + lz;
                int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, lx, lz) + 1;
                double noise = terrain.surfaceNoise(x, z);
                Biome biome = region.getBiome(at.set(x, height, z)).value();
                ConfiguredSurfaceBuilder1165 builder = BiomeTerrain1165.surfaceOf(biome);
                try {
                    builder.initNoise(seed);
                    builder.apply(random, chunk, biome, x, z, height, noise, block, fluid, terrain.seaLevel, seed);
                } catch (RuntimeException | LinkageError e) {
                    failed("surface builder " + builder, e);
                }
            }
        }
        bedrock(chunk, random);
    }

    /** 1.16's {@code setBedrock}: five layers at the floor (and the roof), each placed when its depth is at most {@code random.nextInt(5)}. */
    void bedrock(ChunkAccess chunk, java.util.Random random) {
        int floor = NoiseSettings1165.bedrockFloorPosition(settings);
        int roof = terrain.height - 1 - NoiseSettings1165.bedrockRoofPosition(settings);
        boolean hasRoof = roof + 4 >= 0 && roof < terrain.height;
        boolean hasFloor = floor + 4 >= 0 && floor < terrain.height;
        if (!hasRoof && !hasFloor) return;
        ChunkPos pos = chunk.getPos();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (BlockPos column : BlockPos.betweenClosed(pos.getMinBlockX(), 0, pos.getMinBlockZ(), pos.getMinBlockX() + 15, 0, pos.getMinBlockZ() + 15)) {
            if (hasRoof) {
                for (int i = 0; i < 5; i++) {
                    if (i <= random.nextInt(5)) setIn(chunk, at.set(column.getX(), roof - i, column.getZ()), BEDROCK);
                }
            }
            if (hasFloor) {
                for (int i = 4; i >= 0; i--) {
                    if (i <= random.nextInt(5)) setIn(chunk, at.set(column.getX(), floor + i, column.getZ()), BEDROCK);
                }
            }
        }
    }

    private static void setIn(ChunkAccess chunk, BlockPos pos, BlockState state) {
        if (pos.getY() >= chunk.getMinY() && pos.getY() < (chunk.getMaxY() + 1)) chunk.setBlockState(pos, state, false ? 64 : 0);
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
            GenerationStep.Carving step) {
        if (ownCarvers) {
            mod.applyCarvers(region, seed, random, biomes, structures, chunk, step);
            return;
        }
        GeneratorBridge1165.defaultCarvers(this, region, seed, random, biomes, structures, chunk, step);
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState random, Blender blender, StructureManager structures, ChunkAccess chunk) {
        return ownBiomes ? mod.createBiomes(random, blender, structures, chunk) : super.createBiomes(random, blender, structures, chunk);
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        if (ownDecoration) mod.applyBiomeDecoration(level, chunk, structures);
        else super.applyBiomeDecoration(level, chunk, structures);
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        mod.spawnOriginalMobs(region);
    }

    /** 1.16's {@code getBaseHeight(x, z, type)}: the height above the column's first block from the top the heightmap counts (0: none). */
    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return terrain.iterateColumn(x, z, columns(random.sampler()), block, fluid, null, type.isOpaque());
    }

    /** 1.16's {@code getBaseColumn(x, z)}: its 256 states from y 0, the rest of the level's height air. */
    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        BlockState[] states = new BlockState[terrain.height];
        terrain.iterateColumn(x, z, columns(random.sampler()), block, fluid, states, null);
        int minY = level.getMinY();
        BlockState[] all = new BlockState[level.getHeight()];
        java.util.Arrays.fill(all, AIR);
        for (int y = 0; y < terrain.height; y++) {
            int i = y - minY;
            if (i >= 0 && i < all.length && states[y] != null) all[i] = states[y];
        }
        return new NoiseColumn(minY, all);
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getGenDepth() {
        return terrain.height;
    }

    @Override
    public int getSeaLevel() {
        return terrain.seaLevel;
    }

    @Override
    public void addDebugScreenInfo(List<String> lines, RandomState random, BlockPos pos) {
        lines.add("1.16 terrain: " + mod.getClass().getName());
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** The mod's generator this one runs 1.16's steps for. */
    public NoiseBasedChunkGenerator mod() {
        return mod;
    }

    /** Whether the mod's class has its own {@code fillNoiseColumn} (its columns, not 1.16's). */
    public boolean modColumns() {
        return column != null;
    }

    /** Its 1.16 terrain. */
    public NoiseTerrain1165 terrain() {
        return terrain;
    }

    // --- 1.16's noise generator members a mod reads (rows in forward/1.16.5/mc-calls.tsv, mc-fields.tsv) ---
    // A generator outside a world with 1.16 terrain has none: the answers are the empty defaults the calls had before (a world keeps its terrain).

    /** 1.16 {@code generator.sampleAndClampNoise(x, y, z, xzScale, yScale, xzFactor, yFactor)}. */
    public static double sampleAndClampNoise(NoiseBasedChunkGenerator generator, int x, int y, int z, double xzScale, double yScale, double xzFactor,
            double yFactor) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null ? 0.0 : t.sampleAndClampNoise(x, y, z, xzScale, yScale, xzFactor, yFactor);
    }

    /** 1.16 {@code generator.getRandomDensity(x, z)}. */
    public static double getRandomDensity(NoiseBasedChunkGenerator generator, int x, int z) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null ? 0.0 : t.getRandomDensity(x, z);
    }

    /** 1.16 {@code generator.fillNoiseColumn(column, x, z)} of a generator that does not declare it (1.16's own column). */
    public static void fillNoiseColumn(NoiseBasedChunkGenerator generator, double[] column, int x, int z) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        if (t == null) return;
        BiomeSource source = generator.getBiomeSource();
        t.fillNoiseColumn(column, x, z, (cx, cz) -> terrainAt(source, t.seaLevel, cx, cz, null));
    }

    /** 1.16 {@code generator.islandNoise}. */
    public static SimplexNoise islandNoise(NoiseBasedChunkGenerator generator) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null ? null : t.island;
    }

    /** 1.16 {@code generator.chunkCountY}: the noise cells in height. */
    public static int chunkCountY(NoiseBasedChunkGenerator generator) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null ? 0 : t.cellCountY;
    }

    /** 1.16 {@code generator.chunkHeight}: the height of a noise cell in blocks. */
    public static int chunkHeight(NoiseBasedChunkGenerator generator) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null ? 0 : t.cellHeight;
    }

    /** 1.16 {@code generator.chunkWidth}: the width of a noise cell in blocks. */
    public static int chunkWidth(NoiseBasedChunkGenerator generator) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null ? 0 : t.cellWidth;
    }

    /** 1.16 {@code generator.chunkCountX} (and {@code chunkCountZ}): the noise cells across a chunk, 16 / the cell width. */
    public static int chunkCountX(NoiseBasedChunkGenerator generator) {
        NoiseTerrain1165 t = TERRAINS.get(generator);
        return t == null || t.cellWidth == 0 ? 0 : 16 / t.cellWidth;
    }

    /**
     * 1.16 {@code generator.generateBaseState(density, y)}: the settings' default block where the density is positive, else the default fluid below
     * the sea level, else air.
     */
    public static BlockState generateBaseState(NoiseBasedChunkGenerator generator, double density, int y) {
        if (density > 0.0) return generator.generatorSettings().value().defaultBlock();
        if (y < generator.getSeaLevel()) return generator.generatorSettings().value().defaultFluid();
        return AIR;
    }

    /** 1.16 {@code generator.settings}: a supplier of its settings (1.21.1 keeps a holder). */
    public static Supplier<NoiseGeneratorSettings> settings(NoiseBasedChunkGenerator generator) {
        Holder<NoiseGeneratorSettings> holder = generator.generatorSettings();
        return holder::value;
    }

    /** 1.16 {@code NoiseChunkGenerator.BIOME_WEIGHTS}. */
    public static float[] biomeWeights() {
        return NoiseTerrain1165.BIOME_WEIGHTS;
    }

    /** For tests: the 1.16 terrain of a generator, if any. */
    static NoiseTerrain1165 terrainOf(Object generator) {
        return TERRAINS.get(generator);
    }
}
