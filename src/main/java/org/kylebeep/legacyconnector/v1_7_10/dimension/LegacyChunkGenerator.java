package org.kylebeep.legacyconnector.v1_7_10.dimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.WorldGenBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chunk generator of a mod dimension: runs the legacy {@code IChunkProvider} of the mod's world provider. Terrain
 * comes from {@code provideChunk} (block and metadata arrays copied into the chunk); structures, trees and ores
 * from {@code populate}, run against the generation region.
 */
public class LegacyChunkGenerator extends ChunkGenerator
        implements org.kylebeep.legacyconnector.core.worldgen.LevelBoundGenerator, org.kylebeep.legacyconnector.core.worldgen.OldStructures, org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.Host {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Dimensions");
    public static final MapCodec<LegacyChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.INT.fieldOf("dimension").forGetter(g -> g.dimension),
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource),
            Codec.STRING.optionalFieldOf("world_type", "").forGetter(g -> g.worldType)).apply(i, LegacyChunkGenerator::new));

    private final int dimension;
    /** Name of the legacy world type this generator is the overworld of ("" for a mod dimension; then {@code dimension} is its id, else 0). */
    private final String worldType;
    private volatile IChunkProvider legacy;
    private boolean failed;
    /** Set while the mod's generator is being constructed (a constructor reading currentChunkProvider must not recurse). */
    private boolean creating;
    /** The level this generator belongs to (two levels of one id each have their own generator and world provider). */
    private final LevelBinding<net.minecraft.server.level.ServerLevel> binding = new LevelBinding<>();

    public LegacyChunkGenerator(int dimension, BiomeSource biomeSource) {
        this(dimension, biomeSource, "");
    }

    public LegacyChunkGenerator(int dimension, BiomeSource biomeSource, String worldType) {
        super(biomeSource);
        this.dimension = dimension;
        this.worldType = worldType;
    }

    /** What the land of a replaced Nether gets of the modern game (set as the level is built), or null. */
    private volatile org.kylebeep.legacyconnector.core.worldgen.NetherAdditions additions;

    public LegacyChunkGenerator mcc$adding(org.kylebeep.legacyconnector.core.worldgen.NetherAdditions additions) {
        this.additions = additions;
        return this;
    }

    @Override
    public org.kylebeep.legacyconnector.core.worldgen.NetherAdditions mcc$netherAdditions() {
        return additions;
    }

    /** The world generators of old mods of other versions, around this version's own ({@code LegacyGenerators.ofOtherVersions}). */
    public void mcc$otherGenerators(WorldGenLevel level, int chunkX, int chunkZ, boolean before) {
        org.kylebeep.legacyconnector.core.worldgen.LegacyGenerators.ofOtherVersions(level, dimension, chunkX, chunkZ,
                legacyconnector.v1_7_10.cpw.mods.fml.common.IWorldGenerator.class, before);
    }

    /** All land of a replaced Nether counts as the game's plain Nether for the modern features and structures. */
    @Override
    public net.minecraft.world.level.biome.BiomeGenerationSettings getBiomeGenerationSettings(net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> biome) {
        return additions != null ? additions.settings() : super.getBiomeGenerationSettings(biome);
    }

    @Override
    public void createStructures(net.minecraft.core.RegistryAccess registries, net.minecraft.world.level.chunk.ChunkGeneratorStructureState state, StructureManager structures,
            ChunkAccess chunk, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager templates) {
        super.createStructures(registries, state, structures, chunk, templates);
        if (additions != null) org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.withoutFortress(chunk);
    }

    /** What the game itself finds; the fortresses of a replaced Nether are the mod's. */
    private com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> modernStructure(
            net.minecraft.server.level.ServerLevel level, net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures, BlockPos pos,
            int radius, boolean skipKnown) {
        var asked = additions == null ? structures : org.kylebeep.legacyconnector.core.worldgen.NetherAdditions.locatable(structures);
        return asked.size() == 0 ? null : super.findNearestMapStructure(level, asked, pos, radius, skipKnown);
    }

    /** Whether a level's terrain comes from a legacy chunk provider. */
    public static boolean isLegacy(net.minecraft.server.level.ServerLevel level) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        return generator instanceof LegacyChunkGenerator || generator instanceof LegacyEndChunkGenerator;
    }

    /**
     * The legacy chunk provider of the world's level when a legacy mod's generator makes its terrain (created now if needed), else null.
     * {@code ChunkProviderServer.currentChunkProvider} answers with it.
     */
    public static IChunkProvider legacyProviderOf(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        if (world == null || !(world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level)) return null;
        return level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator generator ? generator.legacy() : null;
    }

    /** Whether the world's level is a server level whose terrain a legacy chunk provider makes. */
    public static boolean legacyGenerated(legacyconnector.v1_7_10.net.minecraft.world.World world) {
        return world != null && world.mcc$levelObject() instanceof net.minecraft.server.level.ServerLevel level && isLegacy(level);
    }

    /** The mod's chunk provider (created now when nothing generated a chunk yet: spawns in already generated chunks after a restart), null if it cannot be made. */
    public IChunkProvider mcc$provider() {
        return legacy();
    }

    /** The legacy world type of a world preset whose overworld this generates ("" for a mod dimension). */
    public String mcc$worldType() {
        return worldType;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /**
     * Binds this generator to the level that loads with it ({@code LevelEvent.Load}). A save can load two levels of one mod dimension (the named
     * key and the old {@code legacyconnector:dim_<id>}); found by id, both generators used the named level's world provider, so the old key's
     * terrain, decoration and population ran over the other level's world. A mod chunk provider already made over another level is made
     * again over this one.
     */
    public void bind(net.minecraft.server.level.ServerLevel level) {
        if (!worldType.isEmpty()) return;
        boolean remade;
        synchronized (this) {
            remade = binding.bind(level);
            if (remade) {
                LOG.info("Dimension {}: its generator is made again over its own level {}", LegacyDimensions.label(dimension), level.dimension().location());
                legacy = null;
                failed = false;
                binding.dropped();
            }
        }
        // after this monitor, not inside it: modernTerrain holds decideLock while it asks legacy() (this)
        if (remade) {
            synchronized (decideLock) {
                modern = null;
            }
        }
        if (getBiomeSource() instanceof LegacyBiomeSource b) b.bind(level);
    }

    @Override
    public void releaseLevel(net.minecraft.server.level.ServerLevel level) {
        synchronized (this) {
            if (!binding.release(level)) return;
            legacy = null;
            failed = false;
        }
        synchronized (decideLock) {
            modern = null;
        }
        terrainRandom = null;
        terrainRandomOf = null;
    }

    /** The level this generator is bound to (null before one loaded with it); for checks. */
    public net.minecraft.server.level.ServerLevel mcc$boundLevel() {
        return binding.own();
    }

    /** The world provider of this generator's level: the bound level's, else the dimension's level found by id. */
    private legacyconnector.v1_7_10.net.minecraft.world.WorldProvider worldProvider() {
        var own = binding.own();
        return own != null ? LegacyDimensions.provider(own, dimension) : LegacyDimensions.provider(dimension);
    }

    /** The generator could not be made while the dimension was only a placeholder (LegacyDimensions.placeholderId): tried again once a mod registers it. */
    private boolean failedAsPlaceholder;

    /** The mod's chunk provider (created once, from the provider of the generator's level). */
    private synchronized IChunkProvider legacy() {
        if (failed && failedAsPlaceholder && !LegacyDimensions.placeholderId(dimension)) failed = failedAsPlaceholder = false; // registered since
        if (legacy == null && !failed && !creating) {
            var provider = worldProvider();
            if (provider != null) {
                creating = true;
                try {
                    legacy = provider.createChunkGenerator();
                    binding.made(binding.own());
                    if (legacy == null) {
                        LOG.warn("The world provider of dimension {} has no chunk generator", org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.label(dimension));
                        failed = true;
                    } else if (provider.worldObj != null && provider.worldObj.getChunkProvider()
                            instanceof legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer server && server.mcc$generatorIfSet() == null) {
                        // 1.7.10's ChunkProviderServer holds the generator: mods read WorldServer.theChunkProviderServer.currentChunkProvider
                        // and cast it to theirs (The Betweenlands' DecorationHelper: null here, every chunk's decoration threw).
                        legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderServer.mcc$set$currentChunkProvider(server, legacy);
                    }
                } catch (RuntimeException | LinkageError e) {
                    failedAsPlaceholder = LegacyDimensions.placeholderFailed(dimension, e);
                    if (!failedAsPlaceholder) LOG.error("The chunk generator of dimension {} could not be created", LegacyDimensions.label(dimension), e);
                    failed = true;
                } finally {
                    creating = false;
                }
            }
        }
        return legacy;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        org.kylebeep.legacyconnector.core.worldgen.OwnLand.made(chunk, dimension);
        return CompletableFuture.supplyAsync(() -> org.kylebeep.legacyconnector.core.ServerWork.step(() -> fill(chunk, false)), Util.backgroundExecutor());
    }

    private org.kylebeep.legacyconnector.core.worldgen.TerrainRandom terrainRandom;
    private IChunkProvider terrainRandomOf;

    /** What is known of the provider's random numbers; under the provider's lock. */
    private org.kylebeep.legacyconnector.core.worldgen.TerrainRandom terrainRandom(IChunkProvider provider) {
        if (terrainRandomOf != provider) {
            terrainRandomOf = provider;
            terrainRandom = new org.kylebeep.legacyconnector.core.worldgen.TerrainRandom();
        }
        return terrainRandom;
    }

    private World legacyWorld() {
        var wp = worldProvider();
        return wp == null ? null : wp.worldObj;
    }

    private long chunkSeed(int cx, int cz) {
        World world = legacyWorld();
        return org.kylebeep.legacyconnector.core.worldgen.TerrainRandom.seed(world == null ? 0L : world.getSeed(), cx, cz);
    }

    /**
     * The legacy {@code provideChunk} of one chunk, copied into the modern chunk. {@code additive}: only into air (the legacy
     * terrain is added to terrain something else generated, see {@link LegacyEndChunkGenerator}).
     */
    ChunkAccess fill(ChunkAccess chunk, boolean additive) {
        IChunkProvider provider = legacy();
        if (provider == null) {
            if (!LegacyDimensions.placeholderId(dimension)) diagnose("has no legacy chunk provider (generator creation failed or the world provider is missing): empty chunks");
            return chunk;
        }
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        if (!additive) {
            ModernTerrain1710 modern = modernTerrain().terrain();
            if (modern != null) {
                try {
                    Object[] arrays = modern.generate(cx, cz);
                    copyInto(chunk, (Block[]) arrays[0], (byte[]) arrays[1], 256, false);
                    return chunk;
                } catch (RuntimeException | LinkageError e) {
                    // the mod's own terrain for this chunk rather than a hole
                    if (modern.failures.incrementAndGet() <= 3) LOG.error("Modern terrain of dimension {} failed at chunk {},{}; the mod's terrain stands in", org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.label(dimension), cx, cz, e);
                }
            }
        }
        Chunk generated;
        try {
            try (org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.Turn turn165 = LegacyGeneration.turn(LegacyGeneration.monitor(provider), dimension, cx, cz)) { // nearest a player first
                synchronized (LegacyGeneration.monitor(provider)) {
                    synchronized (provider) {
                        synchronized (LegacyGeneration.monitor(biomeLock(provider))) { // the manager's module monitor, in the one order every path takes
                            synchronized (biomeLock(provider)) {
                                Chunk.mcc$beginDetached();
                                try {
                                    generated = terrainRandom(provider).terrain(provider, chunkSeed(cx, cz), () -> org.kylebeep.legacyconnector.core.worldgen.GenerationCall.get(
                                            org.kylebeep.legacyconnector.core.worldgen.GenerationCall.Kind.TERRAIN, () -> provider.provideChunk(cx, cz)));
                                } finally {
                                    Chunk.mcc$endDetached();
                                }
                            }
                        }
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            if (diagnosed == null) diagnosed = "terrain threw " + e;
            org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "terrain of dimension " + LegacyDimensions.label(dimension), provider, "chunk " + cx + "," + cz, e);
            return chunk;
        }
        if (generated == null || !generated.mcc$hasArrays()) {
            diagnose(generated == null ? "provideChunk returned null: empty chunks"
                    : "provideChunk returned a chunk that has no block arrays (built from " + generated.getClass().getName() + "): empty chunks");
            return chunk;
        }
        copyInto(chunk, generated.mcc$blocks(), generated.mcc$meta(), generated.mcc$arrayHeight(), additive);
        org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge.intoChunk(chunk, generated);
        if (chunk instanceof net.minecraft.world.level.chunk.ProtoChunk proto) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.intoChunk(proto, generated);
        if (!additive && getBiomeSource() instanceof LegacyBiomeSource source) {
            source.rememberGenerated(cx, cz, generated.mcc$ownBiomes());
            source.placeGenerated(chunk, generated.mcc$ownBiomes());
        }
        return chunk;
    }

    /** Legacy block and metadata arrays (index {@code (x * 16 + z) * height + y}) into the modern chunk. */
    private void copyInto(ChunkAccess chunk, Block[] blocks, byte[] meta, int height, boolean additive) {
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int column = (x * 16 + z) * height;
                for (int y = 0; y < height && y < 256; y++) {
                    Block block = blocks[column | y];
                    if (block == null) continue;
                    BlockState state = BlockBridge.toModern(block, meta[column | y] & 15);
                    if (state.isAir() && org.kylebeep.legacyconnector.v1_7_10.adapter.AirWithMetadata.metadata(state) == 0) continue;
                    pos.set((cx << 4) + x, y, (cz << 4) + z);
                    if (additive && !chunk.getBlockState(pos).isAir()) continue;
                    chunk.setBlockState(pos, state, false);
                }
                if (!additive && !worldType.isEmpty()) fillBelowLegacyFloor(chunk, (cx << 4) + x, (cz << 4) + z, pos);
            }
        }
    }

    private volatile ModernTerrain1710.Decision modern;
    private final Object decideLock = new Object();

    /**
     * Whether this mod dimension generates modern terrain ({@code worldgen.modernDimensionTerrain}, {@link ModernTerrain1710}):
     * decided once, on first use or at server start, and logged.
     */
    public ModernTerrain1710.Decision modernTerrain() {
        ModernTerrain1710.Decision d = modern;
        if (d != null) return d;
        synchronized (decideLock) {
            if (modern == null) {
                if (!worldType.isEmpty() || dimension >= -1 && dimension <= 1) {
                    modern = new ModernTerrain1710.Decision(null, "off (not a mod dimension)");
                } else {
                    IChunkProvider provider = legacy();
                    modern = ModernTerrain1710.decide(dimension, provider, worldProvider());
                }
            }
            return modern;
        }
    }

    /** The modern terrain once decided on (never triggers the decision: callers may hold the legacy generation lock). */
    private ModernTerrain1710 decidedModern() {
        ModernTerrain1710.Decision d = modern;
        return d == null ? null : d.terrain();
    }

    public int legacyDimension() {
        return dimension;
    }

    /**
     * The overworld of a legacy world type is 256 blocks high from legacy y=0, while the 1.21.1 overworld reaches down to -64: below a column whose legacy
     * floor (bedrock at y=0) is solid the deep part is filled with deepslate and a bedrock floor, as the modern overworld has, so nothing falls into a void.
     */
    private static void fillBelowLegacyFloor(ChunkAccess chunk, int worldX, int worldZ, BlockPos.MutableBlockPos pos) {
        int min = chunk.getMinBuildHeight();
        if (min >= 0 || chunk.getBlockState(pos.set(worldX, 0, worldZ)).isAir()) return;
        BlockState deep = net.minecraft.world.level.block.Blocks.DEEPSLATE.defaultBlockState();
        for (int y = -1; y > min; y--) chunk.setBlockState(pos.set(worldX, y, worldZ), deep, false);
        chunk.setBlockState(pos.set(worldX, min, worldZ), net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(), false);
    }

    private volatile String diagnosed;

    /** Why chunks of this dimension came out without the mod's terrain, or null when nothing went wrong (a void world is one on purpose then). */
    public String mcc$emptyBecause() {
        return diagnosed;
    }

    /** One line per dimension, never per chunk. */
    private void diagnose(String what) {
        if (diagnosed != null) return;
        diagnosed = what;
        LOG.warn("Dimension {} {}", org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.label(dimension), what);
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.inPreview() && org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(level)) {
            org.kylebeep.legacyconnector.core.worldgen.RegionChunks.previewing(level, () -> applyBiomeDecoration(level, chunk, structures));
            return;
        }
        // a preview has no neighbours of the level to be populated with
        if (!(level instanceof net.minecraft.server.level.WorldGenRegion region) || org.kylebeep.legacyconnector.core.worldgen.RegionChunks.inPreview()) {
            populate(level, chunk, true);
        } else {
            org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.populate(this,
                    org.kylebeep.legacyconnector.core.worldgen.PopulationOrder.Game.V1_7_10, region, chunk, (own, c) -> populate(own, c, true), () -> {
                        // populated with a neighbour already; what other chunks have put into it since goes in now
                        LevelAccessor previous = World.mcc$enterRegion(level);
                        try {
                            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.applyDuringGeneration(level, chunk.getPos().x, chunk.getPos().z);
                        } finally {
                            World.mcc$leaveRegion(previous);
                        }
                    }, populated -> {
                        if (additions != null) additions.step(region, this, structures, chunk, populated);
                    });
        }
    }

    private static final ThreadLocal<Boolean> LOCATING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    /**
     * Eyes of ender and {@code /locate} in a dimension whose mod chunk provider answers {@code findClosestStructure} itself: as in 1.7.10
     * ({@code ItemEnderEye} asked {@code World.findClosestStructure("Stronghold", ...)}, which asked the dimension's chunk provider), the
     * vanilla structures of the request are looked up by their legacy names ("Stronghold", "Village", "Mineshaft", "Temple", "Fortress",
     * "Monument") through the provider, and its answer is the answer for them. Other structures of the request (modern mods') and every
     * dimension whose provider has no answer of its own go through the modern locator. Maps that skip known structures (explorer maps,
     * which 1.7.10 did not have) always do.
     */
    @Override
    public com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> findNearestMapStructure(
            net.minecraft.server.level.ServerLevel level,
            net.minecraft.core.HolderSet<net.minecraft.world.level.levelgen.structure.Structure> structures, BlockPos pos, int radius, boolean skipKnown) {
        IChunkProvider provider = skipKnown || LOCATING.get() ? null : legacy();
        if (provider == null) return modernStructure(level, structures, pos, radius, skipKnown);
        java.util.Map<String, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> byName = new java.util.LinkedHashMap<>();
        List<net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> modern = new java.util.ArrayList<>();
        for (var holder : structures) {
            String name = holder.unwrapKey().map(k -> legacyStructureName(k.location())).orElse(null);
            if (name == null || !answersLocate(provider, name)) modern.add(holder);
            else byName.putIfAbsent(name, holder);
        }
        if (byName.isEmpty()) return modernStructure(level, structures, pos, radius, skipKnown);
        com.mojang.datafixers.util.Pair<BlockPos, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure>> best = null;
        double bestDistance = Double.MAX_VALUE;
        World world = World.mcc$wrap(level);
        LOCATING.set(Boolean.TRUE);
        try {
            for (var entry : byName.entrySet()) {
                legacyconnector.v1_7_10.net.minecraft.world.ChunkPosition at;
                try {
                    at = org.kylebeep.legacyconnector.core.worldgen.LegacySearches.run(provider, entry.getKey(), pos.getX(), pos.getZ(), true,
                            () -> provider.findClosestStructure(world, entry.getKey(), pos.getX(), pos.getY(), pos.getZ()));
                } catch (RuntimeException | LinkageError failure) {
                    org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("legacy findClosestStructure", provider, failure);
                    continue;
                }
                if (at == null) continue;
                BlockPos found = new BlockPos(at.chunkPosX, at.chunkPosY, at.chunkPosZ);
                double distance = found.distSqr(pos);
                if (distance < bestDistance) {
                    bestDistance = distance;
                    best = com.mojang.datafixers.util.Pair.of(found, entry.getValue());
                }
            }
        } finally {
            LOCATING.set(Boolean.FALSE);
        }
        if (!modern.isEmpty()) {
            var other = modernStructure(level, net.minecraft.core.HolderSet.direct(modern), pos, radius, skipKnown);
            if (other != null && other.getFirst().distSqr(pos) < bestDistance) best = other;
        }
        return best;
    }

    /**
     * Runs the modern locator without asking the mod's chunk provider again: what the game itself knows, the default answer of a provider
     * that has none of its own (a provider's {@code findClosestStructure} that falls back to its parent ends here, never in itself).
     */
    public static <T> T locateNatively(java.util.function.Supplier<T> locate) {
        boolean previous = LOCATING.get();
        LOCATING.set(Boolean.TRUE);
        try {
            return locate.get();
        } finally {
            LOCATING.set(previous);
        }
    }

    /** The 1.7.10 name of a vanilla structure (the names {@code World.findClosestStructure} took), null for any other. */
    static String legacyStructureName(net.minecraft.resources.ResourceLocation id) {
        if (!"minecraft".equals(id.getNamespace())) return null;
        String path = id.getPath();
        if (path.equals("stronghold")) return "Stronghold";
        if (path.startsWith("village_")) return "Village";
        if (path.startsWith("mineshaft")) return "Mineshaft";
        if (path.equals("desert_pyramid") || path.equals("jungle_pyramid") || path.equals("swamp_hut") || path.equals("igloo")) return "Temple";
        if (path.equals("fortress")) return "Fortress";
        if (path.equals("monument")) return "Monument";
        return null;
    }

    private static final ClassValue<Boolean> OVERRIDES_LOCATE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Class<?> declaring = Declared.publicOwner(type, "findClosestStructure", World.class, String.class, int.class, int.class, int.class);
                return !declaring.getName().startsWith("legacyconnector.") && !declaring.getName().startsWith("org.kylebeep.");
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether a mod's chunk provider answers {@code findClosestStructure} itself (the shim's and the layer's providers defer to the modern locator). */
    public static boolean providerOverridesLocate(IChunkProvider provider) {
        return OVERRIDES_LOCATE.get(provider.getClass());
    }

    /** Whether the provider answers for the structure of a 1.7.10 name: a mod's own answer, or the strongholds the overworld's old generator places in a mod's dimension. */
    public static boolean answersLocate(IChunkProvider provider, String name) {
        return providerOverridesLocate(provider)
                || "Stronghold".equals(name) && provider instanceof legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderGenerate own && own.mcc$ownStrongholds();
    }

    private static final ClassValue<Boolean> OVERRIDES_SEED = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Class<?> declaring = Declared.publicOwner(type, "getSeed");
                return !declaring.getName().startsWith("legacyconnector.") && !declaring.getName().startsWith("org.kylebeep.");
            } catch (ReflectiveOperationException | LinkageError e) {
                return false;
            }
        }
    };

    /** Whether a mod's world provider answers {@code getSeed} itself (Forge's {@code World.getSeed()} asks the provider). */
    public static boolean providerOverridesSeed(legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider) {
        return OVERRIDES_SEED.get(provider.getClass());
    }

    // ------------------------------------------------------------------ recreateStructures

    /** Chunks loaded from disk whose structure starts the mod's provider is to rebuild ({@code IChunkProvider.recreateStructures}), per level. */
    private static final java.util.Map<net.minecraft.server.level.ServerLevel, java.util.Queue<Long>> RECREATE = new java.util.WeakHashMap<>();
    private static final int RECREATE_PER_TICK = 8;
    private static final int RECREATE_QUEUE_MAX = 8192;
    /** 0 = unknown, 1 = the provider overrides recreateStructures, 2 = it does not. */
    private volatile int overridesRecreate;
    private static int recreateFailures;
    private static long recreateNanos;
    private static int recreateChunks;
    private static long recreateWorstNanos;

    /**
     * 1.7.10's {@code ChunkProviderServer.loadChunk} called {@code recreateStructures} for a chunk read from disk, so the provider's structure
     * generators knew the starts around it (mob spawn lists asked for a fortress or a temple, structure lookups). A chunk the game generated
     * ran {@code provideChunk}, which records them. The listener only queues; the server thread drains the queue a few chunks per tick.
     */
    public static void register(net.neoforged.bus.api.IEventBus gameBus) {
        gameBus.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.isNewChunk() || !(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
            if (!(level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator)) return;
            java.util.Queue<Long> queue;
            synchronized (RECREATE) {
                queue = RECREATE.computeIfAbsent(level, k -> new java.util.concurrent.ConcurrentLinkedQueue<>());
            }
            if (queue.size() < RECREATE_QUEUE_MAX) queue.add(e.getChunk().getPos().toLong());
        });
        gameBus.addListener((net.neoforged.neoforge.event.tick.LevelTickEvent.Post e) -> {
            if (!(e.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
            if (level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator ticked) ticked.unloadQueued(Util.backgroundExecutor());
            java.util.Queue<Long> queue;
            synchronized (RECREATE) {
                queue = RECREATE.get(level);
            }
            if (queue == null || queue.isEmpty() || !(level.getChunkSource().getGenerator() instanceof LegacyChunkGenerator generator)) return;
            generator.drainRecreate(level, queue);
        });
    }

    /** The provider classes whose own {@code unloadQueuedChunks} does something: nearly every mod's only returns false. */
    private static final ClassValue<Boolean> UNLOADS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "unloadQueuedChunks")) {
                    return !org.kylebeep.legacyconnector.util.OwnMethods.onlyReturns(c, "unloadQueuedChunks", "()Z");
                }
            }
            return false;
        }
    };
    private final java.util.concurrent.atomic.AtomicBoolean unloading = new java.util.concurrent.atomic.AtomicBoolean();
    private int unloadFailures;

    /**
     * 1.7.10's {@code ChunkProviderServer.unloadQueuedChunks}, called at every tick of the world, ended with the generator's own: a mod drops what it
     * remembers of chunks there. The generator's threads use the same provider under its monitors, so it runs under them too, and not on the server thread,
     * which must not wait for a chunk in the making. While one call waits the next ticks add none.
     */
    void unloadQueued(java.util.concurrent.Executor executor) {
        IChunkProvider provider = legacy; // not made for this: a world nobody has generated in has nothing to drop
        if (provider == null || !UNLOADS.get(provider.getClass()) || !unloading.compareAndSet(false, true)) return;
        try {
            executor.execute(() -> {
                try {
                    synchronized (LegacyGeneration.monitor(provider)) {
                        synchronized (provider) {
                            provider.unloadQueuedChunks();
                        }
                    }
                } catch (RuntimeException | LinkageError e) {
                    if (unloadFailures++ < 3) LOG.error("unloadQueuedChunks of the generator of dimension {} failed", LegacyDimensions.label(dimension), e);
                } finally {
                    unloading.set(false);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            unloading.set(false); // the server is stopping
        }
    }

    /** Whether a provider lays its structures out again for a chunk read from disk: a mod's own, and the old overworld, Nether and superflat generators (and what extends them). */
    static boolean rebuildsStructures(Class<?> provider) {
        try {
            Class<?> declaring = Declared.publicOwner(provider, "recreateStructures", int.class, int.class);
            return declaring == legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderGenerate.class
                    || declaring == legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderHell.class
                    || declaring == legacyconnector.v1_7_10.net.minecraft.world.gen.ChunkProviderFlat.class
                    || !declaring.getName().startsWith("legacyconnector.") && !declaring.getName().startsWith("org.kylebeep.");
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return false; // no such method: nothing to call
        }
    }

    private void drainRecreate(net.minecraft.server.level.ServerLevel level, java.util.Queue<Long> queue) {
        if (overridesRecreate == 2) {
            queue.clear();
            return;
        }
        IChunkProvider provider = legacy();
        if (provider == null) {
            queue.clear();
            return;
        }
        if (overridesRecreate == 0) {
            boolean own = rebuildsStructures(provider.getClass());
            overridesRecreate = own ? 1 : 2;
            if (!own) {
                queue.clear();
                return;
            }
        }
        {
            for (int n = 0; n < RECREATE_PER_TICK; n++) {
                Long packed = queue.poll();
                if (packed == null) break;
                if (!level.hasChunk(net.minecraft.world.level.ChunkPos.getX(packed), net.minecraft.world.level.ChunkPos.getZ(packed))) continue;
                long started = System.nanoTime();
                try {
                    synchronized (LegacyGeneration.monitor(provider)) {
                        synchronized (provider) {
                            provider.recreateStructures(net.minecraft.world.level.ChunkPos.getX(packed), net.minecraft.world.level.ChunkPos.getZ(packed));
                        }
                    }
                    long took = System.nanoTime() - started;
                    recreateNanos += took;
                    recreateWorstNanos = Math.max(recreateWorstNanos, took);
                    if (++recreateChunks % 128 == 0 || recreateChunks == 1) {
                        LOG.info("recreateStructures: {} chunks so far, {} ms in total, worst chunk {} ms (the monitor wait counts)", recreateChunks,
                                recreateNanos / 1_000_000L, recreateWorstNanos / 1_000_000L);
                    }
                } catch (RuntimeException | LinkageError failure) {
                    if (recreateFailures++ < 3) LOG.warn("recreateStructures of {} failed for chunk {}", provider.getClass().getName(), new net.minecraft.world.level.ChunkPos(packed), failure);
                    org.kylebeep.legacyconnector.core.degraded.Ledgers.swallowed("legacy recreateStructures", provider, failure);
                }
            }
        }
    }

    /** A population has sand fall at once and ends that itself, but not when it throws: then sand would never fall as an entity again. */
    static void falling(Runnable population) {
        try {
            population.run();
        } finally {
            legacyconnector.v1_7_10.net.minecraft.block.BlockFalling.mcc$set$fallInstantly(false);
        }
    }

    /** The legacy {@code populate} of one chunk, then (unless a vanilla feature runs them in this dimension) the mods' world generators. */
    void populate(WorldGenLevel level, ChunkAccess chunk, boolean worldGenerators) {
        IChunkProvider provider = legacy();
        // a placeholder without a provider is no world of any mod: other mods' generators would ask its provider for the missing dimension
        if (provider == null && LegacyDimensions.placeholderId(dimension)) return;
        LevelAccessor previous = World.mcc$enterRegion(level);
        try {
            try {
                org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710.earlyLoad(level, chunk.getPos().x, chunk.getPos().z);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "chunk load events of dimension " + dimension, null, "chunk " + chunk.getPos(), e);
            }
            boolean[] stopped = {false};
            // blocks that populators of neighbouring chunks wrote into this one earlier (a tree that grew across the border) go in first,
            // as 1.7.10 wrote them into the chunk the moment it was generated; waiting for the chunk's load placed them late or, after a restart, never
            org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites.applyDuringGeneration(level, chunk.getPos().x, chunk.getPos().z);
            if (provider != null) {
                var buildings = org.kylebeep.legacyconnector.core.worldgen.LegacyDimensionStructures.begin(level, null); // for /locate
                try {
                    org.kylebeep.legacyconnector.core.LegacyModLocks.population(provider, mcc$boundLevel(), chunk.getPos().x, chunk.getPos().z, () -> {
                        try (org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.Turn turn267 = LegacyGeneration.turn(LegacyGeneration.monitor(provider), dimension, chunk.getPos().x, chunk.getPos().z)) { // nearest a player first
                            synchronized (LegacyGeneration.monitor(provider)) {
                                synchronized (provider) {
                                    synchronized (LegacyGeneration.monitor(biomeLock(provider))) { // the manager's module monitor, in the one order every path takes
                                        synchronized (biomeLock(provider)) {
                                            World shared = legacyWorld();
                                            org.kylebeep.legacyconnector.core.worldgen.TerrainRandom.population(provider, chunkSeed(chunk.getPos().x, chunk.getPos().z), shared == null ? null : shared.rand);
                                            falling(() -> provider.populate(provider, chunk.getPos().x, chunk.getPos().z));
                                            ModernTerrain1710 modern = decidedModern();
                                            if (modern != null) modern.populated.incrementAndGet();
                                            stopped[0] = intercept(chunk.getPos().x, chunk.getPos().z, provider);
                                        }
                                    }
                                }
                            }
                        }
                    });
                } catch (RuntimeException | LinkageError e) {
                    org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "population of dimension " + LegacyDimensions.label(dimension), provider, "chunk " + chunk.getPos(), e);
                } finally {
                    org.kylebeep.legacyconnector.core.worldgen.LegacyDimensionStructures.end(buildings);
                }
            }
            boolean intercepted = stopped[0];
            // Chunk.populateChunk ran the mods' IWorldGenerators right after the provider's populate, in every dimension
            // (Thaumcraft's Outer Lands maze, ores and structures other mods add to a mod's dimension).
            // a coremod's check before that pass (ChunkProviderServer.populate) may skip it for the chunk
            if (!intercepted && worldGenerators && org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.SKIP_GENERATORS.listed()) {
                var wp = worldProvider();
                World world = wp == null ? null : wp.worldObj;
                IChunkProvider own = world == null ? null : world.getChunkProvider();
                intercepted = org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesGen.generatorsSkipped(chunk.getPos().x, chunk.getPos().z, world,
                        provider, own != null ? own : provider);
            }
            if (worldGenerators) mcc$otherGenerators(level, chunk.getPos().x, chunk.getPos().z, true);
            if (!intercepted && worldGenerators) WorldGenBridge.decorateModDimension(level, chunk.getPos().x, chunk.getPos().z, provider);
            if (worldGenerators) mcc$otherGenerators(level, chunk.getPos().x, chunk.getPos().z, false);
        } finally {
            World.mcc$leaveRegion(previous);
        }
    }

    /**
     * Code that coremods patched into {@code ChunkProviderServer.populate} around the IWorldGenerator pass (the call to
     * {@code GameRegistry.generateWorld}), run here at the same point: after the provider's populate, with the dimension's
     * world (its writes reach the generation region, see {@code World.mcc$enterRegion}). Returning true skips the pass, as a
     * cancelled hook did.
     */
    public interface PopulationInterceptor {
        boolean intercept(World world, int chunkX, int chunkZ, IChunkProvider generator);
    }

    private static final List<PopulationInterceptor> INTERCEPTORS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void addPopulationInterceptor(PopulationInterceptor interceptor) {
        INTERCEPTORS.add(interceptor);
    }

    private boolean intercept(int chunkX, int chunkZ, IChunkProvider provider) {
        if (INTERCEPTORS.isEmpty()) return false;
        var wp = worldProvider();
        World world = wp == null ? null : wp.worldObj;
        if (world == null) return false;
        boolean skip = false;
        for (PopulationInterceptor i : INTERCEPTORS) {
            try {
                skip |= i.intercept(world, chunkX, chunkZ, provider);
            } catch (RuntimeException | LinkageError e) {
                org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "population hook of dimension " + dimension, i, "chunk " + chunkX + "," + chunkZ, e);
            }
        }
        return skip;
    }

    /** The chunk manager's own monitor, held inside {@link LegacyGeneration#monitor} (mods synchronize on it too). */
    private Object biomeLock(IChunkProvider provider) {
        var wp = worldProvider();
        return wp != null && wp.worldChunkMgr != null ? wp.worldChunkMgr : provider;
    }

    /**
     * The structure sets of a mod dimension without the concentric-ring placements (the game's strongholds). Their 128 ring positions per
     * level are found by sampling the biome source around each one (about a hundred thousand legacy biome lookups per level, all under
     * the legacy generation lock), which every mod dimension of a pack ran at once when the server started: the spawn area waited
     * behind them (26 s of a 22-dimension pack). 1.7.10 put no game strongholds into mod dimensions; a mod whose chunk provider builds
     * strongholds still does from its own {@code populate}. The overworld of a legacy world type keeps them.
     */
    @Override
    public net.minecraft.world.level.chunk.ChunkGeneratorStructureState createState(net.minecraft.core.HolderLookup<net.minecraft.world.level.levelgen.structure.StructureSet> lookup,
            RandomState random, long seed) {
        if (!worldType.isEmpty() || dimension == 0) return super.createState(lookup, random, seed);
        // the Nether of a mod's provider: its generator builds the fortresses, the game's other structures come on top (NetherAdditions)
        if (additions != null) return additions.structures(lookup, random, seed);
        if (dimension == -1) return net.minecraft.world.level.chunk.ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, java.util.stream.Stream.empty());
        return net.minecraft.world.level.chunk.ChunkGeneratorStructureState.createForFlat(random, seed, biomeSource, lookup.listElements()
                .filter(set -> !(set.value().placement() instanceof net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement))
                .map(set -> (net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.StructureSet>) set));
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures,
            ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
    }

    @Override
    public int getGenDepth() {
        return additions != null ? 128 : 256; // the game's Nether: its features count their heights from the top of 128
    }

    @Override
    public int getSeaLevel() {
        ModernTerrain1710 m = decidedModern();
        return m != null ? m.seaLevel() : additions != null ? 32 : 63;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        ModernTerrain1710 m = decidedModern();
        return m != null ? m.baseHeight(x, z, type) : 64;
    }

    /**
     * The terrain column the legacy provider makes at a position: a populator's read past its generation region ({@code
     * GenerationFarReads}) generated that chunk in 1.7.10, and populators walk such columns down to the ground (ChromatiCraft's glow
     * caves: an all-air column was a loop of four billion reads that held up the world). Taken from {@code provideChunk} of the chunk,
     * kept for the last {@value #PREDICTED_CHUNKS} chunks; an empty column when the provider fails or is generating itself.
     */
    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        ModernTerrain1710 modern = decidedModern();
        if (modern != null) return new NoiseColumn(0, modern.baseColumn(x, z));
        int min = level.getMinBuildHeight();
        Terrain predicted = predicted(x >> 4, z >> 4);
        if (predicted == null) return new NoiseColumn(min, new BlockState[0]);
        Block[] blocks = predicted.blocks();
        byte[] meta = predicted.meta();
        int height = predicted.height();
        int top = Math.min(Math.min(height, 256), level.getMaxBuildHeight());
        BlockState air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        BlockState[] states = new BlockState[Math.max(0, top - min)];
        int column = ((x & 15) * 16 + (z & 15)) * height;
        for (int y = min; y < top; y++) {
            Block block = y < 0 ? null : blocks[column | y];
            states[y - min] = block == null ? air : BlockBridge.toModern(block, meta[column | y] & 15);
        }
        return new NoiseColumn(min, states);
    }

    private static final int PREDICTED_CHUNKS = 16;
    /** A copy of a provided chunk's arrays (providers may reuse their buffers between calls). */
    private record Terrain(Block[] blocks, byte[] meta, int height) {}

    private final java.util.Map<Long, Terrain> predictedChunks = new java.util.LinkedHashMap<>(32, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Terrain> eldest) {
            return size() > PREDICTED_CHUNKS;
        }
    };
    /** Set while this thread predicts a chunk: a provider that reads around itself while it generates gets empty columns. */
    private static final ThreadLocal<int[]> PREDICTING = ThreadLocal.withInitial(() -> new int[1]);

    private Terrain predicted(int cx, int cz) {
        long key = net.minecraft.world.level.ChunkPos.asLong(cx, cz);
        synchronized (predictedChunks) {
            Terrain known = predictedChunks.get(key);
            if (known != null) return known;
        }
        int[] depth = PREDICTING.get();
        if (depth[0] > 0) return null;
        IChunkProvider provider = legacy();
        if (provider == null) return null;
        Chunk generated;
        depth[0]++;
        try {
            try (org.kylebeep.legacyconnector.core.worldgen.GenerationTurns.Turn turn433 = LegacyGeneration.turn(LegacyGeneration.monitor(provider), dimension, cx, cz)) { // nearest a player first
                synchronized (LegacyGeneration.monitor(provider)) {
                    synchronized (provider) {
                        synchronized (LegacyGeneration.monitor(biomeLock(provider))) { // the manager's module monitor, in the one order every path takes
                            synchronized (biomeLock(provider)) {
                                Chunk.mcc$beginDetached();
                                try {
                                    // in the middle of this provider's populate: its random goes on where it was
                                    generated = org.kylebeep.legacyconnector.core.worldgen.OwnRandoms.run(provider, chunkSeed(cx, cz), () -> provider.provideChunk(cx, cz));
                                } finally {
                                    Chunk.mcc$endDetached();
                                }
                            }
                        }
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            return null;
        } finally {
            depth[0]--;
        }
        if (generated == null || !generated.mcc$hasArrays()) return null;
        Terrain terrain = new Terrain(generated.mcc$blocks().clone(), generated.mcc$meta().clone(), generated.mcc$arrayHeight());
        synchronized (predictedChunks) {
            predictedChunks.put(key, terrain);
        }
        return terrain;
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("Legacy dimension " + dimension + (decidedModern() != null ? " (modern terrain)" : ""));
    }
}
