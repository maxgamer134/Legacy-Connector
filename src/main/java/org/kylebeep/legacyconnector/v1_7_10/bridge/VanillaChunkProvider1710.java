package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.kylebeep.legacyconnector.core.worldgen.LegacyWorldGenFeature;

/**
 * The terrain of a dimension the modern game generates (vanilla or a modern mod's), as 1.7.10's chunk generator of the world
 * ({@code ChunkProviderServer.currentChunkProvider}). Mods read it to regenerate or inspect a chunk's original terrain: they call
 * {@code provideChunk} for a fresh copy of the chunk, copy blocks from it into the world, then {@code populate} and
 * {@code GameRegistry.generateWorld}.
 *
 * <p>{@link #provide} runs the level's own {@link ChunkGenerator} on a detached proto chunk (biomes, noise, surface) and hands it
 * out as a detached legacy array chunk: the terrain matches the world's, and nothing is written to the world. {@link #populate}
 * decorates a loaded chunk of the world with the level's features, without the legacy world generators: in 1.7.10 those ran from
 * {@code GameRegistry.generateWorld}, which the caller runs separately.
 */
public final class VanillaChunkProvider1710 {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/ModernTerrain");
    private static final java.util.concurrent.atomic.AtomicInteger FAILURES = new java.util.concurrent.atomic.AtomicInteger();

    private final World world;

    VanillaChunkProvider1710(World world) {
        this.world = world;
    }

    /**
     * The generator a server world of a modern-generated dimension shows mods (an instance of the vanilla generator class 1.7.10 had
     * in that dimension, see {@link GeneratorProviders1710}), or null for a world that is no server world.
     */
    public static IChunkProvider providerFor(World world) {
        if (world == null || !(world.mcc$levelObject() instanceof ServerLevel)) return null;
        return GeneratorProviders1710.backed(world, new VanillaChunkProvider1710(world));
    }

    /** A detached copy of the chunk as the level's generator makes it (biomes, noise, surface), or the empty chunk when that fails. */
    Chunk provide(int cx, int cz) {
        if (!(world.mcc$levelObject() instanceof ServerLevel level)) return new EmptyChunk(world, cx, cz);
        try {
            ProtoChunk proto = generate(level, cx, cz);
            return toLegacy(proto, cx, cz);
        } catch (RuntimeException | LinkageError e) {
            int n = FAILURES.incrementAndGet();
            if (n <= 3 || n % 200 == 0) LOG.error("Could not regenerate chunk {},{} of {} for a legacy mod ({} failures so far)", cx, cz, level.dimension().location(), n, e);
            return new EmptyChunk(world, cx, cz);
        }
    }

    private static ProtoChunk generate(ServerLevel level, int cx, int cz) {
        var source = level.getChunkSource();
        ChunkGenerator generator = source.getGenerator();
        RandomState random = source.randomState();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        StructureManager structures = new DetachedStructures(level);
        ProtoChunk proto = new ProtoChunk(new ChunkPos(cx, cz), UpgradeData.EMPTY, level, biomes, null);
        // each step marks the chunk as the chunk system would (reading its biomes needs BIOMES)
        org.kylebeep.legacyconnector.core.LegacyModLocks.join(generator.createBiomes(random, Blender.empty(), structures, proto));
        proto.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES);
        org.kylebeep.legacyconnector.core.LegacyModLocks.join(generator.fillFromNoise(Blender.empty(), random, structures, proto));
        proto.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.NOISE);
        if (generator instanceof NoiseBasedChunkGenerator noise) {
            BiomeManager biomeManager = new BiomeManager((x, y, z) -> generator.getBiomeSource().getNoiseBiome(x, y, z, random.sampler()),
                    BiomeManager.obfuscateSeed(level.getSeed()));
            noise.buildSurface(proto, new WorldGenerationContext(generator, level), random, structures, biomeManager, biomes, Blender.empty());
        }
        proto.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.SURFACE);
        return proto;
    }

    /** The proto chunk as a 1.7.10 array chunk: legacy y 0-255 are the same heights in the modern level. */
    private Chunk toLegacy(ProtoChunk proto, int cx, int cz) {
        Block air = legacyconnector.v1_7_10.net.minecraft.init.Blocks.air;
        Block[] blocks = new Block[65536];
        byte[] meta = new byte[65536];
        Arrays.fill(blocks, air);
        Map<BlockState, Block> blockOf = new IdentityHashMap<>();
        Map<BlockState, Integer> metaOf = new IdentityHashMap<>();
        int min = Math.max(0, proto.getMinBuildHeight());
        int max = Math.min(256, proto.getMaxBuildHeight());
        for (int y = min; y < max; y++) {
            var section = proto.getSection(proto.getSectionIndex(y));
            if (section.hasOnlyAir()) {
                y |= 15;
                continue;
            }
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    BlockState state = section.getBlockState(x, y & 15, z);
                    if (state.isAir()) continue;
                    Block block = blockOf.computeIfAbsent(state, BlockBridge::legacyBlock);
                    int i = (x * 16 + z) * 256 + y;
                    blocks[i] = block == null ? air : block;
                    meta[i] = (byte) (int) metaOf.computeIfAbsent(state, BlockBridge::legacyMeta);
                }
            }
        }
        Chunk chunk = new Chunk(world, blocks, meta, cx, cz);
        byte[] ids = new byte[256];
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int y = proto.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                var holder = proto.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(Math.max(proto.getMinBuildHeight(), y)), QuartPos.fromBlock(z));
                var legacy = LegacyEntitySpawns.legacyBiome(holder.unwrapKey().map(k -> k.location()).orElse(null));
                ids[z << 4 | x] = (byte) (legacy == null ? 1 : legacy.biomeID);
            }
        }
        chunk.setBiomeArray(ids);
        return chunk;
    }

    /**
     * 1.7.10's populate: the level's biome decoration (features and structure pieces) of a loaded chunk, on the server thread. The legacy
     * world generators are left out: in 1.7.10 they ran from {@code GameRegistry.generateWorld}, not from the generator's populate.
     */
    void populate(int cx, int cz) {
        if (!(world.mcc$liveLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        ChunkAccess chunk = level.getChunkSource().getChunkNow(cx, cz);
        if (chunk == null) return;
        try {
            LegacyWorldGenFeature.withoutLegacyGenerators(
                    () -> level.getChunkSource().getGenerator().applyBiomeDecoration(level, chunk, level.structureManager()));
        } catch (RuntimeException | LinkageError e) {
            int n = FAILURES.incrementAndGet();
            if (n <= 3 || n % 200 == 0) LOG.error("Could not populate chunk {},{} of {} for a legacy mod ({} failures so far)", cx, cz, level.dimension().location(), n, e);
        }
    }

    /**
     * The level's structures for the noise of a detached chunk (terrain adapts to structures: the beardifier). Off the server thread the
     * level's chunks cannot be asked for (a worker waiting for the main thread may deadlock), so there the terrain ignores structures.
     */
    private static final class DetachedStructures extends StructureManager {
        private final ServerLevel level;

        DetachedStructures(ServerLevel level) {
            super(level, level.getServer().getWorldData().worldGenOptions(), null);
            this.level = level;
        }

        @Override
        public List<StructureStart> startsForStructure(ChunkPos pos, Predicate<Structure> predicate) {
            return level.getServer().isSameThread() ? level.structureManager().startsForStructure(pos, predicate) : List.of();
        }
    }
}
