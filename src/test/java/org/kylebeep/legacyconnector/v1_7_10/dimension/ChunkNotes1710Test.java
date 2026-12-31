package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.ChunkCoordIntPair;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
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
import org.kylebeep.legacyconnector.mixin.ChunkMapDroppedChunksAccess;
import testmod1710.ChunkNotes1710;

/** A mod keeps something for every chunk, saves it with the chunk and tidies by {@code chunkExists}: it keeps it as long as the game holds the chunk in any state. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ChunkNotes1710Test {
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

    /** What the generator noted for a chunk is lost for good when the mod drops it while the game still finishes the chunk. */
    @Test
    void aModThatTidiesItsNotesKeepsThoseOfAChunkInTheMaking() throws Exception {
        place(0, 0, ChunkStatus.FULL);
        place(1, 0, ChunkStatus.NOISE);
        place(2, 0, ChunkStatus.STRUCTURE_STARTS); // a saved chunk beside new land: the game has read it, so the mod has its notes, and goes on with it when a player comes
        Map<ChunkCoordIntPair, String> notes = new HashMap<>();
        for (int x = 0; x < 4; x++) notes.put(new ChunkCoordIntPair(x, 0), "note " + x);
        assertEquals(1, ChunkNotes1710.tidy(notes, provider), "nothing of the last one is in memory");
        assertEquals("note 0", notes.get(new ChunkCoordIntPair(0, 0)));
        assertEquals("note 1", notes.get(new ChunkCoordIntPair(1, 0)));
        assertEquals("note 2", notes.get(new ChunkCoordIntPair(2, 0)));
        assertFalse(world.chunkExists(2, 0), "it cannot be read");
        assertFalse(ChunkNotes1710.there(provider, 2, 0), "a mod that would use the chunk hears so");
        chunks.places.remove(ChunkPos.asLong(1, 0));
        assertEquals(1, ChunkNotes1710.tidy(notes, provider), "the chunk is gone");
    }

    /** The notes come from the chunk's save, whoever made its land. */
    @Test
    void soItIsInAWorldTheGameMakes() throws Exception {
        chunks.generator = null;
        place(2, 0, ChunkStatus.STRUCTURE_STARTS);
        Map<ChunkCoordIntPair, String> notes = new HashMap<>(Map.of(new ChunkCoordIntPair(2, 0), "note"));
        assertEquals(0, ChunkNotes1710.tidy(notes, provider));
        chunks.places.clear();
        assertEquals(1, ChunkNotes1710.tidy(notes, provider));
    }

    /** The game's chunk map with the chunks it dropped. */
    static class Dropped extends ChunkMap implements ChunkMapDroppedChunksAccess {
        Long2ObjectLinkedOpenHashMap<ChunkHolder> dropped;

        Dropped() {
            super(null, null, null, null, null, null, null, null, null, null, null, 0, false);
        }

        @Override
        public Long2ObjectLinkedOpenHashMap<ChunkHolder> legacyconnector$droppedChunks() {
            return dropped;
        }
    }

    /** The game saves a dropped chunk when it has time, and what the mod noted for it is written then. */
    @Test
    void aModThatTidiesItsNotesKeepsThoseOfADroppedChunkUntilItIsSaved() throws Exception {
        var map = Allocated.of(Dropped.class);
        map.dropped = new Long2ObjectLinkedOpenHashMap<>();
        Allocated.set(chunks, ServerChunkCache.class, "chunkMap", map);
        place(1, 0, ChunkStatus.FULL);
        map.dropped.put(ChunkPos.asLong(1, 0), chunks.places.remove(ChunkPos.asLong(1, 0)));
        Map<ChunkCoordIntPair, String> notes = new HashMap<>(Map.of(new ChunkCoordIntPair(1, 0), "note"));
        assertEquals(0, ChunkNotes1710.tidy(notes, provider));
        assertFalse(world.chunkExists(1, 0));
        assertFalse(ChunkNotes1710.there(provider, 1, 0));
        map.dropped.clear();
        assertEquals(1, ChunkNotes1710.tidy(notes, provider), "it is saved and gone");
    }

    /** These take entries off a list too, and other code of the mod uses the chunk then. */
    @Test
    void aModThatBuildsThroughItsOwnCodeWaitsForTheChunk() throws Exception {
        place(1, 0, ChunkStatus.STRUCTURE_STARTS);
        List<ChunkCoordIntPair> list = new ArrayList<>(List.of(new ChunkCoordIntPair(1, 0)));
        List<Runnable> jobs = new ArrayList<>();
        assertEquals(0, ChunkNotes1710.build(list, world, provider));
        ChunkNotes1710.later(list, jobs, world, provider);
        assertEquals(List.of(), jobs);
        assertEquals(1, list.size());
        place(1, 0, ChunkStatus.FULL);
        ChunkNotes1710.later(new ArrayList<>(list), jobs, world, provider);
        assertEquals(1, jobs.size());
        assertEquals(1, ChunkNotes1710.build(list, world, provider));
    }

    /** It takes entries off a list too, but it wants the blocks. */
    @Test
    void aModThatLooksAtTheChunkWaitsForIt() throws Exception {
        place(1, 0, ChunkStatus.STRUCTURE_STARTS);
        List<ChunkCoordIntPair> list = new ArrayList<>(List.of(new ChunkCoordIntPair(1, 0)));
        assertEquals(List.of(), ChunkNotes1710.visit(list, world, provider));
        assertEquals(1, list.size());
        place(1, 0, ChunkStatus.FULL);
        assertEquals(List.of(Blocks.stone), ChunkNotes1710.visit(list, world, provider));
        assertEquals(0, list.size());
    }
}
