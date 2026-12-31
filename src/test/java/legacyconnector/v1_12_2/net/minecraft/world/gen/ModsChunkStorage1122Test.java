package legacyconnector.v1_12_2.net.minecraft.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.Machine1122;

/** A chunk provider over a mod's own storage asks that storage, in 1.12.2's order. */
class ModsChunkStorage1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Changed extends Chunk {
        boolean changed = true;

        Changed(int x, int z) {
            super((World) null, x, z);
        }

        @Override
        public boolean needsSaving(boolean all) {
            return changed;
        }
    }

    @Test
    void theStorageIsAsked() {
        var storage = new Machine1122.Storage();
        var provider = new ChunkProviderServer(null, storage, null);
        assertTrue(provider.isChunkGeneratedAt(100000, 1));
        assertFalse(provider.isChunkGeneratedAt(2, 100001));
        assertNull(provider.loadChunk(100000, 100002));
        provider.tick();
        provider.flushToDisk();
        assertEquals(List.of("asked 100000 1", "asked 2 100001", "load 100000 100002", "tick", "flush"), storage.asked);
    }

    @Test
    void aStoredChunkIsLoadedOnceAndSavedThere() {
        var storage = new Machine1122.Storage();
        var chunk = new Changed(7, 1);
        storage.chunk = chunk;
        var provider = new ChunkProviderServer(null, storage, null);
        assertSame(chunk, provider.loadChunk(7, 1));
        assertSame(chunk, provider.provideChunk(7, 1));
        assertSame(chunk, provider.getLoadedChunk(7, 1));
        assertTrue(provider.saveChunks(true));
        assertTrue(provider.saveChunks(false));
        chunk.changed = false;
        assertTrue(provider.saveChunks(false));
        assertEquals(List.of("load 7 1", "extra", "save", "save"), storage.asked);
    }
}
