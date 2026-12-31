package org.kylebeep.legacyconnector.v1_12_2.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import com.mojang.serialization.Lifecycle;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.neoforged.neoforge.attachment.AttachmentHolder;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.ChunkBiomes1122;

/** Biomes a mod writes into a chunk of a dimension whose biomes its own provider makes: 1.12.2 kept what was written, whatever it was. */
class WrittenBiomes1122Test {
    /** A chunk whose biomes are a map of cells. */
    private static final class Cells extends LevelChunk {
        private ServerLevel in;
        private Map<Long, Holder<Biome>> cells;

        private Cells() {
            super(null, null);
        }

        @Override public net.minecraft.world.level.Level getLevel() { return in; }
        @Override public int getMinBuildHeight() { return 0; }
        @Override public int getHeight() { return 256; }
        @Override public int getHeight(Heightmap.Types type, int x, int z) { return -1; }
        @Override public Holder<Biome> getNoiseBiome(int x, int y, int z) { return cells.get(ChunkPos.asLong(x & 3, z & 3)); }

        @Override
        public void fillBiomesFromNoise(BiomeResolver resolver, Climate.Sampler sampler) {
            var next = new HashMap<Long, Holder<Biome>>();
            for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) next.put(ChunkPos.asLong(x, z), resolver.getNoiseBiome(x, 0, z, sampler));
            cells = next;
        }
    }

    private static final class Source extends ServerChunkCache {
        private ChunkGenerator generator;
        private RandomState random;

        private Source() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override public ChunkGenerator getGenerator() { return generator; }
        @Override public RandomState randomState() { return random; }
    }

    private static final class Unwatched extends ChunkMap {
        private Unwatched() {
            super(null, null, null, null, null, null, null, null, null, null, null, 0, false);
        }

        @Override public void resendBiomesForChunks(List<ChunkAccess> chunks) {}
    }

    private static AttachmentType<Integer> type;
    private Cells chunk;
    private Chunk view;
    private final byte desert = (byte) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getIdForBiome(Biomes.DESERT);
    private final byte plains = (byte) legacyconnector.v1_12_2.net.minecraft.world.biome.Biome.getIdForBiome(Biomes.PLAINS);

    /** The chunk's own list of what a mod wrote; null for one that has none. */
    private static void list(Supplier<AttachmentType<Integer>> cells) throws Exception {
        for (var field : ChunkBiomes1122.class.getDeclaredFields()) {
            if (!field.getName().equals("writtenCells")) continue;
            field.setAccessible(true);
            field.set(null, cells);
        }
    }

    @BeforeEach
    @SuppressWarnings("deprecation")
    void aDimension() throws Exception {
        GameForTests.boot();
        if (type == null) {
            var made = AttachmentType.builder(() -> 0).build();
            var types = (MappedRegistry<AttachmentType<?>>) NeoForgeRegistries.ATTACHMENT_TYPES;
            types.unfreeze();
            net.minecraft.core.Registry.register(types, ResourceLocation.parse("test:written"), made);
            type = made;
        }
        list(() -> type);
        var biomes = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        Holder<Biome> dry = biomes.register(ResourceKey.create(Registries.BIOME, ResourceLocation.parse("desert")), Allocated.of(Biome.class), RegistrationInfo.BUILT_IN);
        Holder<Biome> green = biomes.register(ResourceKey.create(Registries.BIOME, ResourceLocation.parse("plains")), Allocated.of(Biome.class), RegistrationInfo.BUILT_IN);
        var level = BlocksLevel.of(Map.of()).withServer();
        Allocated.set(level, BlocksLevel.class, "registries", new RegistryAccess.ImmutableRegistryAccess(List.of(biomes)));
        var source = new LegacyBiomeSource1122(20, HolderSet.direct(dry, green));
        Allocated.set(source, LegacyBiomeSource1122.class, "provider", new ExactBiomes1122Test.Border());
        var generator = Allocated.of(NoiseBasedChunkGenerator.class);
        Allocated.set(generator, ChunkGenerator.class, "biomeSource", (BiomeSource) source);
        var chunks = Allocated.of(Source.class);
        chunks.generator = generator;
        chunks.random = Allocated.of(RandomState.class);
        Allocated.set(chunks, ServerChunkCache.class, "chunkMap", Allocated.of(Unwatched.class));
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
        chunk = Allocated.of(Cells.class);
        chunk.in = level;
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        Allocated.set(chunk, ChunkAccess.class, "sections", new net.minecraft.world.level.chunk.LevelChunkSection[0]);
        Allocated.set(chunk, ChunkAccess.class, "attachmentHolder", new AttachmentHolder.AsField(chunk));
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> source.getNoiseBiome(x, y, z, sampler), null);
        view = Chunk.mcc$of(new World(level) {}, chunk);
    }

    @AfterEach
    void leave() throws Exception {
        ChunkBiomes1122.flush();
        list(null);
    }

    /** The border runs through the cell of x 4 to 7: plains as a cell, though its first column is desert. */
    @Test
    void theBiomeTheCellHasAlready() {
        assertEquals(desert, view.getBiomeArray()[4]);
        assertEquals(plains, view.getBiomeArray()[5]);
        view.getBiomeArray()[4] = plains;
        ChunkBiomes1122.flush();
        assertEquals(plains, view.getBiomeArray()[4]);
        assertEquals(desert, view.getBiomeArray()[4 << 4 | 4], "the next cell is as the provider made it");
    }

    @Test
    void anotherBiome() {
        view.getBiomeArray()[8] = desert;
        ChunkBiomes1122.flush();
        assertEquals(desert, view.getBiomeArray()[8]);
        view.getBiomeArray()[8] = plains;
        ChunkBiomes1122.flush();
        assertEquals(plains, view.getBiomeArray()[8]);
    }

    /** What another thread read is not what the chunk has from then on. */
    @Test
    void anotherThreadsArrayIsItsOwn() throws Exception {
        var read = new byte[1][];
        var other = new Thread(() -> read[0] = view.getBiomeArray());
        other.start();
        other.join();
        assertEquals(plains, read[0][8]);
        assertNotSame(read[0], view.getBiomeArray());
        view.getBiomeArray()[8] = desert;
        ChunkBiomes1122.flush();
        assertEquals(desert, view.getBiomeArray()[8]);
    }
}
