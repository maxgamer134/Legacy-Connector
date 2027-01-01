package legacyconnector.v1_7_10.net.minecraft.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.Machine1710;

/** A chunk provider over a mod's own storage asks that storage, as 1.7.10's did. */
class ModsChunkStorage1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Stored extends Chunk {
        private Stored() {
            super(null, 0, 0);
        }

        @Override
        public void onChunkLoad() {}
    }

    @Test
    void theStorageIsAsked() throws Exception {
        var storage = new Machine1710.Storage();
        storage.chunk = Allocated.of(Stored.class);
        var provider = new ChunkProviderServer(null, storage, null);
        assertSame(storage.chunk, provider.loadChunk(7, 1));
        assertSame(storage.chunk, provider.provideChunk(7, 1));
        assertTrue(provider.chunkExists(7, 1));
        provider.unloadQueuedChunks();
        provider.saveExtraData();
        assertEquals(List.of("load 7 1", "tick", "flush"), storage.asked);
    }
}
