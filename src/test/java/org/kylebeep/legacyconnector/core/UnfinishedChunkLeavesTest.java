package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.UnfinishedChunk;

/** The game does not write an unchanged chunk it lets go of; the old ones wrote each with the data of the mods, which may have changed. */
class UnfinishedChunkLeavesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static boolean written(boolean listening, ChunkStatus status) throws Exception {
        var flag = UnchangedChunkSaves.class.getDeclaredField("listening");
        flag.setAccessible(true);
        boolean before = flag.getBoolean(null);
        flag.setBoolean(null, listening);
        try {
            var chunk = UnfinishedChunk.saved(UnfinishedChunk.level(null), status).getChunk();
            chunk.setUnsaved(false);
            UnfinishedChunks.left(chunk);
            return chunk.isUnsaved();
        } finally {
            flag.setBoolean(null, before);
        }
    }

    @Test
    void anUnchangedOneIsWrittenForTheModsThatListen() throws Exception {
        assertEquals(true, written(true, ChunkStatus.CARVERS));
        assertEquals(false, written(true, ChunkStatus.BIOMES), "without its land");
        assertEquals(false, written(false, ChunkStatus.CARVERS), "nobody listens");
    }
}
