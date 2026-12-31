package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** A save an old mod asks for writes every changed chunk at once; the game's own passes over one it wrote in the last ten seconds. */
class FullSaveTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Whether a mod listens to chunk data is one switch for the whole game, and a test before this one may have turned it on. */
    @BeforeEach
    @AfterEach
    void forget() {
        UnchangedChunkSaves.forget();
    }

    private static final class Saving extends ServerLevel {
        /** The chunk still waits when the save comes to it. */
        Boolean waits;
        List<Entity> entities;

        private Saving() {
            super(null, null, null, null, null, null, null, false, 0, null, false, null);
        }

        @Override
        public long getSeed() { // the real one asks the server
            return 0;
        }

        @Override
        public Iterable<Entity> getAllEntities() {
            if (entities == null) throw new AssertionError("no mod listens to chunk data: nothing to look through the entities for");
            return entities;
        }

        @Override
        public void save(net.minecraft.util.ProgressListener progress, boolean flush, boolean skip) {
            waits = getChunkSource().chunkMap.chunkSaveCooldowns.containsKey(5L);
        }
    }

    /** One loaded chunk, at 2, 3. */
    private static final class Chunks extends ServerChunkCache {
        LevelChunk chunk;

        private Chunks() {
            super(null, null, null, null, null, null, 0, 0, false, null, null, null);
        }

        @Override
        public LevelChunk getChunkNow(int x, int z) {
            return x == 2 && z == 3 ? chunk : null;
        }
    }

    private static Entity at(int x, int z) throws ReflectiveOperationException {
        var entity = Allocated.of(net.minecraft.world.entity.Marker.class);
        Allocated.set(entity, Entity.class, "chunkPosition", new ChunkPos(x, z));
        return entity;
    }

    private static Saving level() throws ReflectiveOperationException {
        var level = Allocated.of(Saving.class);
        var chunks = Allocated.of(Chunks.class);
        var map = Allocated.of(ChunkMap.class);
        Long2LongMap waiting = new Long2LongOpenHashMap();
        waiting.put(5L, Long.MAX_VALUE);
        Allocated.set(map, ChunkMap.class, "chunkSaveCooldowns", waiting);
        Allocated.set(chunks, ServerChunkCache.class, "chunkMap", map);
        Allocated.set(level, ServerLevel.class, "chunkSource", chunks);
        return level;
    }

    @Test
    void noChunkWaits() throws Exception {
        var level = level();
        UnchangedChunkSaves.beforeFullSave(level);
        assertTrue(level.getChunkSource().chunkMap.chunkSaveCooldowns.isEmpty());
    }

    /** Up to 1.12.2 this save wrote a chunk with an entity in it, changed or not. That is done once a mod listens to chunk data. */
    @Test
    void aChunkWithAnEntityIsWrittenToo() throws Exception {
        UnchangedChunkSaves.listen();
        var level = level();
        var chunk = ((Chunks) level.getChunkSource()).chunk = Allocated.of(LevelChunk.class);
        level.entities = List.of(at(7, 7)); // in a chunk that is not loaded
        UnchangedChunkSaves.beforeFullSave(level);
        assertFalse(chunk.isUnsaved(), "no entity in it");
        level.entities = List.of(at(7, 7), at(2, 3));
        UnchangedChunkSaves.beforeFullSave(level);
        assertTrue(chunk.isUnsaved());
        assertTrue(level.getChunkSource().chunkMap.chunkSaveCooldowns.isEmpty());
    }

    @Test
    void savingSwitchedOffLeavesThemAlone() throws Exception {
        var level = level();
        level.noSave = true;
        UnchangedChunkSaves.beforeFullSave(level);
        assertEquals(1, level.getChunkSource().chunkMap.chunkSaveCooldowns.size());
    }

    @Test
    void aWorldsSaveComesAfterIt() throws Exception {
        var level = level();
        new legacyconnector.v1_12_2.net.minecraft.world.WorldServer(level) {}.saveAllChunks(true, null);
        assertEquals(false, level.waits);
        level = level();
        new legacyconnector.v1_12_2.net.minecraft.world.WorldServer(level) {}.saveAllChunks(false, null);
        assertEquals(true, level.waits, "not all were asked for");
        for (boolean all : new boolean[] {true, false}) {
            level = level();
            new legacyconnector.v1_7_10.net.minecraft.world.WorldServer(level) {}.saveAllChunks(all, null);
            assertEquals(!all, level.waits, "1.7.10");
        }
        level = level();
        level.noSave = true;
        new legacyconnector.v1_12_2.net.minecraft.world.WorldServer(level) {}.saveAllChunks(true, null);
        assertNull(level.waits, "saving is switched off");
    }
}
