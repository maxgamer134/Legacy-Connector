package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.EmptyChunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import testmod1710.ChunkNotes1710;

/** Whether a chunk exists and is populated is what a read of it finds at that moment: the game makes the chunks of a mod's dimension in steps, on other threads. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ChunkExists1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        BlockState stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        if (Block.BLOCK_STATE_REGISTRY.getId(stone) < 0) Block.BLOCK_STATE_REGISTRY.add(stone);
    }

    /** The place of a chunk that has come as far as {@code status}. */
    static class Place extends ChunkHolder {
        ChunkAccess chunk;
        ChunkStatus status;

        Place() {
            super(null, 0, null, null, null, null);
        }

        @Override
        public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus wanted) {
            return status.isOrAfter(wanted) ? chunk : null;
        }

        @Override
        public ChunkAccess getChunkIfPresent(ChunkStatus wanted) {
            return getChunkIfPresentUnchecked(wanted);
        }

        @Override
        public ChunkAccess getLatestChunk() {
            return chunk;
        }

        @Override
        public int getTicketLevel() {
            return 33;
        }
    }

    /** The chunks of a mod's dimension. Nobody may ask it to load one. */
    static class Places extends ServerChunkCache {
        Map<Long, Place> places;
        ChunkGenerator generator;

        Places() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public ChunkHolder getVisibleChunkIfPresent(long at) {
            return places.get(at);
        }

        @Override
        public LevelChunk getChunkNow(int x, int z) {
            var place = places.get(ChunkPos.asLong(x, z));
            return place != null && place.chunk instanceof LevelChunk full ? full : null;
        }

        @Override
        public boolean hasChunk(int x, int z) {
            return true; // the game says so as soon as somebody wants it
        }

        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
            throw new AssertionError("the server thread would wait for chunk " + x + "," + z);
        }

        @Override
        public ChunkGenerator getGenerator() {
            return generator;
        }
    }

    /** A finished chunk of stone. */
    static class Finished extends LevelChunk {
        Finished() {
            super(null, (ChunkPos) null);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        }
    }

    private Places chunks;
    private World world;
    private IChunkProvider provider;

    @BeforeEach
    void dimension() throws Exception {
        var level = BlocksLevel.of(Map.of()).withServer();
        chunks = Allocated.of(Places.class);
        chunks.places = new HashMap<>();
        chunks.generator = Allocated.of(LegacyChunkGenerator.class);
        Allocated.set(level, BlocksLevel.class, "chunks", chunks);
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        world = World.mcc$wrap(level);
        provider = world.getChunkProvider();
    }

    private void place(int x, int z, ChunkStatus status) throws Exception {
        Place place = Allocated.of(Place.class);
        place.status = status;
        if (status == ChunkStatus.FULL) {
            place.chunk = Allocated.of(Finished.class);
            Allocated.set(place.chunk, ChunkAccess.class, "chunkPos", new ChunkPos(x, z));
        } else {
            place.chunk = stone(x, z);
        }
        chunks.places.put(ChunkPos.asLong(x, z), place);
    }

    /** Its terrain is made: stone everywhere. */
    private static ProtoChunk stone(int x, int z) {
        var sections = new LevelChunkSection[16];
        for (int i = 0; i < 16; i++) {
            sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),
                    PalettedContainer.Strategy.SECTION_STATES), null);
        }
        return new ProtoChunk(new ChunkPos(x, z), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), LevelHeightAccessor.create(0, 256), null, null);
    }

    private boolean read(int x, int z) {
        return world.getBlock((x << 4) + 3, 40, (z << 4) + 3) != Blocks.air;
    }

    /** All the ways to ask, against what a read finds. */
    private void everybodySays(boolean there, int x, int z, String when) {
        assertEquals(there, read(x, z), "a block of the chunk, " + when);
        assertEquals(there, provider.chunkExists(x, z), "the provider, " + when);
        assertEquals(there, ChunkNotes1710.there(provider, x, z), "a mod's own question, " + when);
        assertEquals(there, world.chunkExists(x, z), "World.chunkExists, " + when);
        assertEquals(there, world.blockExists((x << 4) + 3, 40, (z << 4) + 3), "blockExists, " + when);
        assertEquals(there, world.checkChunksExist(x << 4, 0, z << 4, (x << 4) + 15, 255, (z << 4) + 15), "checkChunksExist, " + when);
        assertEquals(there, world.doChunksNearChunkExist((x << 4) + 8, 40, (z << 4) + 8, 7), "doChunksNearChunkExist, " + when);
        assertEquals(there, Chunk.mcc$get$isTerrainPopulated(world.getChunkFromChunkCoords(x, z)), "isTerrainPopulated, " + when);
        assertEquals(there, Chunk.mcc$get$isTerrainPopulated(provider.provideChunk(x, z)), "isTerrainPopulated of provideChunk, " + when);
        assertEquals(there, world.getChunkFromChunkCoords(x, z).func_150802_k(), "populated and lit, " + when);
    }

    @Test
    void aChunkInTheMakingIsNotThereYet() throws Exception {
        for (ChunkStatus status : List.of(ChunkStatus.BIOMES, ChunkStatus.NOISE, ChunkStatus.SURFACE, ChunkStatus.FEATURES, ChunkStatus.LIGHT, ChunkStatus.SPAWN)) {
            place(2, -3, status);
            everybodySays(false, 2, -3, status.toString());
        }
    }

    @Test
    void aFinishedChunkIs() throws Exception {
        place(2, -3, ChunkStatus.FULL);
        everybodySays(true, 2, -3, "finished");
        everybodySays(false, 3, -3, "beside it");
    }

    /** A mod keeps the chunk object while the game finishes the chunk. */
    @Test
    void aChunkObjectFromBeforeSaysItWhenItIsFinished() throws Exception {
        place(0, 0, ChunkStatus.NOISE);
        Chunk early = world.getChunkFromChunkCoords(0, 0);
        assertFalse(Chunk.mcc$get$isTerrainPopulated(early));
        place(0, 0, ChunkStatus.FULL);
        assertTrue(Chunk.mcc$get$isTerrainPopulated(early));
    }

    /**
     * A mod that holds the chunk object asks the chunk: 1.7.10's had its heights, its blocks and its tile entities in itself, and answered from them. The
     * world, which asks whether the chunk exists, says 0. The chunk is still being made, so asking the level for it fails here.
     */
    @Test
    void aChunkObjectAnswersFromItsOwnBlocks() throws Exception {
        Allocated.set(world.mcc$level().getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        place(2, -3, ChunkStatus.FEATURES);
        var land = chunks.places.get(ChunkPos.asLong(2, -3)).chunk;
        for (int y = 70; y < 256; y++) land.getSection(y >> 4).setBlockState(3, y & 15, 4, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        land.getSection(4).setBlockState(3, 6, 4, net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState());
        Chunk held = world.getChunkFromChunkCoords(2, -3);
        assertEquals(70, held.getHeightValue(3, 4), "glass takes no light away");
        assertEquals(71, held.getPrecipitationHeight(3, 4), "but rain falls on it");
        assertEquals(256, held.getHeightValue(4, 4));
        assertEquals(70, Chunk.mcc$get$heightMap(held)[4 << 4 | 3]);
        assertEquals(0, world.getHeightValue(35, -44));
        assertEquals(null, held.func_150806_e(3, 40, 4));
        assertEquals(null, held.getTileEntityUnsafe(3, 200, 4));
        land.getSection(2).setBlockState(3, 8, 4, net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState());
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> held.func_150806_e(3, 40, 4), "a tile entity there is the level's to find");
    }

    /** Nothing is in it yet. */
    @Test
    void aChunkObjectWithoutLandIsEmpty() throws Exception {
        place(2, -3, ChunkStatus.BIOMES);
        chunks.places.get(ChunkPos.asLong(2, -3)).chunk = new ProtoChunk(new ChunkPos(2, -3), UpgradeData.EMPTY, LevelHeightAccessor.create(0, 256),
                new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable()) {
                    {
                        net.minecraft.core.Registry.register(this, net.minecraft.world.level.biome.Biomes.PLAINS, Allocated.of(net.minecraft.world.level.biome.Biome.class));
                    }
                }, null);
        Chunk held = world.getChunkFromChunkCoords(2, -3);
        assertEquals(0, held.getHeightValue(3, 4));
        assertEquals(-1, held.getPrecipitationHeight(3, 4));
    }

    /** The flag is the mod's to set, but it cannot make a chunk readable. */
    @Test
    void theFlagAModSetCountsOnceTheChunkIsThere() throws Exception {
        place(0, 0, ChunkStatus.NOISE);
        Chunk early = world.getChunkFromChunkCoords(0, 0);
        Chunk.mcc$set$isTerrainPopulated(early, true);
        assertFalse(Chunk.mcc$get$isTerrainPopulated(early));
        place(0, 0, ChunkStatus.FULL);
        Chunk.mcc$set$isTerrainPopulated(world.getChunkFromChunkCoords(0, 0), false); // to have it decorated again
        assertFalse(Chunk.mcc$get$isTerrainPopulated(world.getChunkFromChunkCoords(0, 0)));
    }

    @Test
    void theEmptyChunkIsNotPopulated() {
        Chunk none = world.getChunkFromChunkCoords(9, 9);
        assertSame(EmptyChunk.class, none.getClass());
        assertFalse(Chunk.mcc$get$isTerrainPopulated(none));
        assertFalse(none.func_150802_k());
        Chunk.mcc$set$isTerrainPopulated(none, true);
        assertTrue(Chunk.mcc$get$isTerrainPopulated(none));
    }

    /** The step that makes a chunk has its neighbours around it: a generator sees no less than before. */
    @Test
    void insideAGenerationStepTheChunksAroundAreThere() throws Exception {
        var region = GenRegionForTests.readable(); // a view holds it weakly
        var step = World.mcc$wrap(region);
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                assertTrue(step.getChunkProvider().chunkExists(x, z), x + "," + z);
                assertTrue(Chunk.mcc$get$isTerrainPopulated(step.getChunkFromChunkCoords(x, z)), x + "," + z);
                assertTrue(Chunk.mcc$get$isTerrainPopulated(step.getChunkProvider().provideChunk(x, z)), x + "," + z);
            }
        }
        assertFalse(Chunk.mcc$get$isTerrainPopulated(new EmptyChunk(step, 40, 40)), "nothing is there past its reach: the old constructor left the flag unset");
        java.lang.ref.Reference.reachabilityFence(region);
    }

    /** It takes entries off a list too, but it wants the blocks. */
    @Test
    void aModThatLooksAtTheChunkWaitsForIt() throws Exception {
        place(1, 0, ChunkStatus.NOISE);
        List<ChunkCoordIntPair> list = new ArrayList<>(List.of(new ChunkCoordIntPair(1, 0)));
        assertEquals(List.of(), ChunkNotes1710.visit(list, world, provider));
        assertEquals(1, list.size());
        place(1, 0, ChunkStatus.FULL);
        assertEquals(List.of(Blocks.stone), ChunkNotes1710.visit(list, world, provider));
        assertEquals(0, list.size());
    }

    /** {@code func_150809_p} notes that the chunk is populated, before the generator's populate runs. */
    @Test
    void aChunkAModMakesIsPopulatedOnceItsProviderSaysSo() {
        Chunk.mcc$beginDetached();
        Chunk made;
        try {
            made = new Chunk(world, 5, 5);
        } finally {
            Chunk.mcc$endDetached();
        }
        assertFalse(Chunk.mcc$get$isTerrainPopulated(made));
        assertFalse(made.func_150802_k());
        made.func_150809_p();
        assertTrue(Chunk.mcc$get$isTerrainPopulated(made));
        assertTrue(made.func_150802_k());
    }
}
