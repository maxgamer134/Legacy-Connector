package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A generator that builds the real one from the world seed. 1.21.1 decodes a generator without a seed (data files hold none; the seed reaches a
 * generator at run time, {@link #createState}, from the world's options), but legacy generators were made from it (1.16's {@code
 * ForgeWorldType.createChunkGenerator(biomes, settings, seed)}, {@code DimensionType.defaultDimensions(..., seed)}: Biomes O' Plenty's layers are
 * seeded there). A subclass decodes from what names the legacy generator alone and builds it in {@link #build} for a seed (once per seed, kept), and
 * every generator method is forwarded to it, so each world gets its own seeded layout, as in the legacy version. Its biome source forwards to the
 * built generator's.
 * <p>
 * Before {@code createState} (the server asks a few heights while it builds the level) the generator of the running server's world seed answers. A
 * subclass returns vanilla's overworld generator ({@link #vanilla}) or null when the legacy one cannot be built (logged): a generator never throws.
 */
public abstract class SeededChunkGenerator extends ChunkGenerator implements LevelBoundGenerator {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Worldgen");

    /** The built generators by seed (public for tests, which put stand-ins in). */
    public final Map<Long, ChunkGenerator> bySeed = new ConcurrentHashMap<>();
    private volatile ChunkGenerator current;

    protected SeededChunkGenerator(Source source) {
        super(source);
        source.owner = this;
    }

    /** A 1.15 mod's generator is made from its level, and every one from the server's registries. */
    @Override
    public void releaseLevel(net.minecraft.server.level.ServerLevel level) {
        current = null;
        bySeed.clear();
        states.clear();
    }

    /** The legacy generator for {@code seed} (built once per seed; null: none, the methods answer neutral defaults). */
    protected abstract ChunkGenerator build(long seed);

    /** One line for the debug screen and the log: what this generator stands for. */
    protected abstract String describe();

    /** The legacy generator of {@code seed}, built once. */
    public ChunkGenerator forSeed(long seed) {
        ChunkGenerator g = bySeed.computeIfAbsent(seed, this::build);
        currentSeed = seed;
        current = g;
        return g;
    }

    private volatile long currentSeed;
    /** The random state of each noise delegate, made from its own settings (see {@link #state}). */
    private final Map<ChunkGenerator, RandomState> states = java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /**
     * The random state to hand {@code g}. The level makes its random state from its generator's noise settings only when that generator is a
     * {@code NoiseBasedChunkGenerator} ({@code ServerChunkCache}: any other generator gets {@code NoiseGeneratorSettings.dummy()}, a router of
     * constant zero density); this generator is not one, so a noise delegate gets a random state of its own settings and the world seed, or it
     * fills every chunk from that dummy router (1.16 Biomes O' Plenty's world: water from y -50 up to the sea, trees on floating leaves).
     */
    protected RandomState state(ChunkGenerator g, RandomState given) {
        if (!(g instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator noise)) return given;
        RandomState known = states.get(g);
        if (known != null) return known;
        RegistryAccess registries = serverRegistries();
        if (registries == null) return given;
        try {
            RandomState made = RandomState.create(noise.generatorSettings().value(), registries.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE),
                    currentSeed);
            states.put(g, made);
            return made;
        } catch (RuntimeException e) {
            LOG.warn("{}: no random state of the generator's own noise settings ({}); the level's is used", describe(), e.toString());
            return given;
        }
    }

    /** The generator of this world: the one {@link #createState} chose, else the running server's seed's, else null (no server yet). */
    protected ChunkGenerator delegate() {
        ChunkGenerator g = current;
        if (g != null) return g;
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.getWorldData() == null) return null;
        return forSeed(server.getWorldData().worldGenOptions().seed());
    }

    /** The running server's registries, or null. */
    protected static RegistryAccess serverRegistries() {
        MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.registryAccess() : null;
    }

    /** Vanilla's overworld generator (the stand-in when the legacy one cannot be built), or null. */
    protected static ChunkGenerator vanilla(RegistryAccess registries) {
        if (registries == null) return null;
        try {
            var parameters = registries.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
            var settings = registries.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
            return new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(parameters), settings);
        } catch (RuntimeException e) {
            LOG.error("The vanilla overworld generator could not be built", e);
            return null;
        }
    }

    // --- the seeded step and everything forwarded ---

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structureSets, RandomState random, long seed) {
        ChunkGenerator g = forSeed(seed);
        if (g == null) return super.createState(structureSets, random, seed);
        // the level is made after the biome modifiers ran; a delegate asked for its feature list before (validate at the world's load) keeps the
        // unmodified biomes' features, and vanilla's decoration step then finds the modified biomes' features in no step (index -1)
        g.refreshFeaturesPerStep();
        logLayout(g, state(g, random), seed);
        return g.createState(structureSets, state(g, random), seed);
    }

    /** One line per world: the biomes at eight points 1024 blocks apart, so worlds with different seeds can be told apart in a log. */
    private void logLayout(ChunkGenerator g, RandomState random, long seed) {
        try {
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                Holder<Biome> biome = g.getBiomeSource().getNoiseBiome(i * 256, 16, 0, state(g, random).sampler());
                if (i > 0) s.append(", ");
                s.append(biome.unwrapKey().map(k -> k.location().toString()).orElse("?"));
            }
            LOG.info("{} with seed {}: biomes along x (every 1024 blocks) {}", describe(), seed, s);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("{} with seed {}: the biome sample failed: {}", describe(), seed, e.toString());
        }
    }

    @Override
    public void refreshFeaturesPerStep() {
        // every delegate built so far (the biome modifiers ran again: a data pack reload)
        for (ChunkGenerator g : bySeed.values()) if (g != null) g.refreshFeaturesPerStep();
    }

    @Override
    public void validate() {
        ChunkGenerator g = delegate();
        if (g != null) g.validate();
    }

    @Override
    public Optional<ResourceKey<MapCodec<? extends ChunkGenerator>>> getTypeNameForDataFixer() {
        return Optional.empty();
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(RandomState random, Blender blender, StructureManager structures, ChunkAccess chunk) {
        ChunkGenerator g = delegate();
        return g != null ? g.createBiomes(state(g, random), blender, structures, chunk) : CompletableFuture.completedFuture(chunk);
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk,
            GenerationStep.Carving step) {
        ChunkGenerator g = delegate();
        if (g != null) g.applyCarvers(level, seed, state(g, random), biomes, structures, chunk, step);
    }

    @Override
    public Pair<BlockPos, Holder<Structure>> findNearestMapStructure(ServerLevel level, HolderSet<Structure> structure, BlockPos pos, int radius,
            boolean skipKnown) {
        ChunkGenerator g = delegate();
        return g != null ? g.findNearestMapStructure(level, structure, pos, radius, skipKnown) : null;
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        ChunkGenerator g = delegate();
        if (g == null) return;
        try {
            g.applyBiomeDecoration(level, chunk, structures);
        } catch (IndexOutOfBoundsException | net.minecraft.ReportedException e) {
            if (e instanceof net.minecraft.ReportedException r && !(r.getCause() instanceof IndexOutOfBoundsException)) throw r;
            // vanilla's step reads each biome's features by their place in the generator's per-step list, built from the biome source's possible
            // biomes: a biome the legacy source places but never declared has features that list lacks (index -1). The chunk keeps what it has
            // (a generator never throws); the biomes at fault are named once
            if (DECORATION_WARNED.add(describe())) LOG.error("{}: a chunk at {} was not decorated: its biomes {} are not among the biome source's possible biomes "
                    + "(the legacy source places biomes it does not declare); features of its biomes missing from the per-step list: {}", describe(), chunk.getPos(),
                    undeclared(g, around(level, chunk)), unlisted(g, around(level, chunk)), e);
        }
    }

    private static final java.util.Set<String> DECORATION_WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The chunk and its eight neighbours: vanilla's decoration step reads the biomes of all nine. */
    private static java.util.List<ChunkAccess> around(WorldGenLevel level, ChunkAccess chunk) {
        java.util.List<ChunkAccess> out = new java.util.ArrayList<>();
        try {
            net.minecraft.world.level.ChunkPos.rangeClosed(chunk.getPos(), 1).forEach(p -> out.add(level.getChunk(p.x, p.z)));
        } catch (RuntimeException e) {
            out.add(chunk);
        }
        return out;
    }

    /** The features of the chunk's biomes the per-step list built from the source's possible biomes does not hold (biome, step, feature), a few. */
    private static java.util.List<String> unlisted(ChunkGenerator g, java.util.List<ChunkAccess> chunks) {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            var steps = net.minecraft.world.level.biome.FeatureSorter.buildFeaturesPerStep(java.util.List.copyOf(g.getBiomeSource().possibleBiomes()),
                    h -> h.value().getGenerationSettings().features(), true);
            java.util.Set<Holder<Biome>> biomes = new java.util.LinkedHashSet<>();
            for (ChunkAccess chunk : chunks) for (var section : chunk.getSections()) section.getBiomes().getAll(biomes::add);
            for (Holder<Biome> biome : biomes) {
                var features = biome.value().getGenerationSettings().features();
                for (int k = 0; k < features.size() && k < steps.size(); k++) {
                    var mapping = steps.get(k).indexMapping();
                    for (var f : features.get(k)) {
                        if (mapping.applyAsInt(f.value()) >= 0) continue;
                        boolean equalElsewhere = false;
                        for (var s : steps) if (s.features().contains(f.value())) equalElsewhere = true;
                        if (out.size() < 6) out.add(biome.unwrapKey().map(Object::toString).orElse("?") + " step " + k + ": "
                                + f.unwrapKey().map(Object::toString).orElse(String.valueOf(f.value().feature().value().feature())) + (equalElsewhere ? " (listed in another step)" : ""));
                    }
                }
            }
        } catch (RuntimeException ex) {
            out.add("(diagnosis failed: " + ex + ")");
        }
        return out;
    }

    /** The chunk's biomes the generator's source does not declare (ids, or the biome's text for one without an id). */
    private static java.util.Set<String> undeclared(ChunkGenerator g, java.util.List<ChunkAccess> chunks) {
        java.util.Set<String> out = new java.util.TreeSet<>();
        try {
            var possible = g.getBiomeSource().possibleBiomes();
            java.util.Set<Biome> values = new java.util.HashSet<>();
            for (Holder<Biome> h : possible) values.add(h.value());
            for (ChunkAccess chunk : chunks) for (var section : chunk.getSections()) {
                section.getBiomes().getAll(h -> {
                    if (!possible.contains(h) && !values.contains(h.value())) out.add(h.unwrapKey().map(k -> k.location().toString()).orElse("unregistered " + h.value()));
                    else if (!possible.contains(h)) out.add(h.unwrapKey().map(k -> k.location().toString()).orElse("?") + " (a holder the source does not list)");
                });
            }
        } catch (RuntimeException ignored) {
            // the diagnosis only
        }
        return out;
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structures, RandomState random, ChunkAccess chunk) {
        ChunkGenerator g = delegate();
        if (g != null) g.buildSurface(level, structures, state(g, random), chunk);
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
        ChunkGenerator g = delegate();
        if (g != null) g.spawnOriginalMobs(level);
    }

    @Override
    public int getSpawnHeight(LevelHeightAccessor level) {
        ChunkGenerator g = delegate();
        return g != null ? g.getSpawnHeight(level) : 64;
    }

    @Override
    public BiomeSource getBiomeSource() {
        ChunkGenerator g = delegate();
        return g != null ? g.getBiomeSource() : biomeSource;
    }

    @Override
    public int getGenDepth() {
        ChunkGenerator g = delegate();
        return g != null ? g.getGenDepth() : 384;
    }

    @Override
    public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structures, MobCategory category,
            BlockPos pos) {
        ChunkGenerator g = delegate();
        return g != null ? g.getMobsAt(biome, structures, category, pos) : biome.value().getMobSettings().getMobs(category);
    }

    @Override
    public void createStructures(RegistryAccess registries, ChunkGeneratorStructureState state, StructureManager structures, ChunkAccess chunk,
            StructureTemplateManager templates) {
        ChunkGenerator g = delegate();
        if (g != null) g.createStructures(registries, state, structures, chunk, templates);
    }

    @Override
    public void createReferences(WorldGenLevel level, StructureManager structures, ChunkAccess chunk) {
        ChunkGenerator g = delegate();
        if (g != null) g.createReferences(level, structures, chunk);
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        ChunkGenerator g = delegate();
        return g != null ? g.fillFromNoise(blender, state(g, random), structures, chunk) : CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getSeaLevel() {
        ChunkGenerator g = delegate();
        return g != null ? g.getSeaLevel() : 63;
    }

    @Override
    public int getMinY() {
        ChunkGenerator g = delegate();
        return g != null ? g.getMinY() : -64;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        ChunkGenerator g = delegate();
        return g != null ? g.getBaseHeight(x, z, type, level, state(g, random)) : level.getMinBuildHeight();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
        ChunkGenerator g = delegate();
        return g != null ? g.getBaseColumn(x, z, height, state(g, random))
                : new NoiseColumn(height.getMinBuildHeight(), new net.minecraft.world.level.block.state.BlockState[0]);
    }

    @Override
    public int getFirstFreeHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        ChunkGenerator g = delegate();
        return g != null ? g.getFirstFreeHeight(x, z, type, level, state(g, random)) : level.getMinBuildHeight();
    }

    @Override
    public int getFirstOccupiedHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        ChunkGenerator g = delegate();
        return g != null ? g.getFirstOccupiedHeight(x, z, type, level, state(g, random)) : level.getMinBuildHeight() - 1;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add(describe());
        ChunkGenerator g = delegate();
        if (g != null) g.addDebugScreenInfo(info, state(g, random), pos);
    }

    @Override
    @SuppressWarnings("deprecation")
    public BiomeGenerationSettings getBiomeGenerationSettings(Holder<Biome> biome) {
        ChunkGenerator g = delegate();
        return g != null ? g.getBiomeGenerationSettings(biome) : biome.value().getGenerationSettings();
    }

    /**
     * The biome source the generator was constructed with (1.21.1's field is final and set before the legacy generator exists): the built
     * generator's source, forwarded. Its codec is the subclass's (it writes what the generator's codec writes).
     */
    public static final class Source extends BiomeSource {
        private final MapCodec<? extends BiomeSource> codec;
        private volatile SeededChunkGenerator owner;

        public Source(MapCodec<? extends BiomeSource> codec) {
            this.codec = codec;
        }

        /** The generator this source belongs to. */
        public SeededChunkGenerator owner() {
            return owner;
        }

        private BiomeSource target() {
            SeededChunkGenerator o = owner;
            ChunkGenerator g = o == null ? null : o.delegate();
            return g == null ? null : g.getBiomeSource();
        }

        @Override
        protected MapCodec<? extends BiomeSource> codec() {
            return codec;
        }

        @Override
        protected Stream<Holder<Biome>> collectPossibleBiomes() {
            BiomeSource t = target();
            return t == null ? Stream.empty() : t.possibleBiomes().stream();
        }

        @Override
        public Set<Holder<Biome>> possibleBiomes() {
            BiomeSource t = target();
            return t == null ? Set.of() : t.possibleBiomes();
        }

        @Override
        public Set<Holder<Biome>> getBiomesWithin(int x, int y, int z, int radius, Climate.Sampler sampler) {
            BiomeSource t = target();
            return t == null ? Set.of() : t.getBiomesWithin(x, y, z, radius, sampler);
        }

        @Override
        public Pair<BlockPos, Holder<Biome>> findBiomeHorizontal(int x, int y, int z, int radius, Predicate<Holder<Biome>> filter,
                net.minecraft.util.RandomSource random, Climate.Sampler sampler) {
            BiomeSource t = target();
            return t == null ? null : t.findBiomeHorizontal(x, y, z, radius, filter, random, sampler);
        }

        @Override
        public Pair<BlockPos, Holder<Biome>> findClosestBiome3d(BlockPos pos, int radius, int horizontalStep, int verticalStep,
                Predicate<Holder<Biome>> filter, Climate.Sampler sampler, net.minecraft.world.level.LevelReader level) {
            BiomeSource t = target();
            return t == null ? null : t.findClosestBiome3d(pos, radius, horizontalStep, verticalStep, filter, sampler, level);
        }

        @Override
        public Pair<BlockPos, Holder<Biome>> findBiomeHorizontal(int x, int y, int z, int radius, int increment, Predicate<Holder<Biome>> filter,
                net.minecraft.util.RandomSource random, boolean findClosest, Climate.Sampler sampler) {
            BiomeSource t = target();
            return t == null ? null : t.findBiomeHorizontal(x, y, z, radius, increment, filter, random, findClosest, sampler);
        }

        @Override
        public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            BiomeSource t = target();
            if (t != null) return t.getNoiseBiome(x, y, z, sampler);
            MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            return server.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        }

        @Override
        public void addDebugInfo(List<String> info, BlockPos pos, Climate.Sampler sampler) {
            BiomeSource t = target();
            if (t != null) t.addDebugInfo(info, pos, sampler);
        }
    }
}
