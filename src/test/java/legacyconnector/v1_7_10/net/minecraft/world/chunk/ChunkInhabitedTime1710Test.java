package legacyconnector.v1_7_10.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code Chunk.inhabitedTime} of a chunk of the world is the count the game keeps and saves. */
class ChunkInhabitedTime1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LevelChunk loaded(long inhabited) throws Exception {
        LevelChunk chunk = Allocated.of(LevelChunk.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(2, 3));
        chunk.setInhabitedTime(inhabited);
        return chunk;
    }

    @Test
    void aModReadsTheCountOfTheGame() throws Exception {
        assertEquals(500L, Chunk.mcc$get$inhabitedTime(new Chunk(null, loaded(500L))));
    }

    @Test
    void aWriteOfTheModReachesTheGameAndIsSaved() throws Exception {
        LevelChunk modern = loaded(500L);
        Chunk.mcc$set$inhabitedTime(new Chunk(null, modern), 0L);
        assertEquals(0L, modern.getInhabitedTime());
        assertTrue(modern.isUnsaved());
    }

    @Test
    void writingWhatIsThereDoesNotHaveTheChunkSaved() throws Exception {
        LevelChunk modern = loaded(500L);
        Chunk.mcc$set$inhabitedTime(new Chunk(null, modern), 500L);
        assertFalse(modern.isUnsaved());
    }

    @Test
    void theChunkAsTheChunkSourceHandsItOut() throws Exception {
        LevelChunk modern = loaded(500L);
        ImposterProtoChunk handed = Allocated.of(ImposterProtoChunk.class);
        Allocated.set(handed, ImposterProtoChunk.class, "wrapped", modern);
        Allocated.set(handed, ChunkAccess.class, "chunkPos", modern.getPos());
        Chunk chunk = new Chunk(null, handed);
        assertEquals(500L, Chunk.mcc$get$inhabitedTime(chunk));
        Chunk.mcc$set$inhabitedTime(chunk, 900L);
        assertEquals(900L, modern.getInhabitedTime());
        assertTrue(modern.isUnsaved());
    }

    @Test
    void aChunkOfNoWorldKeepsItsOwn() throws Exception {
        Chunk chunk = Allocated.of(Chunk.class);
        Chunk.mcc$set$inhabitedTime(chunk, 7L);
        assertEquals(7L, Chunk.mcc$get$inhabitedTime(chunk));
    }
}
