package legacyconnector.v1_7_10.net.minecraft.world.chunk;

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

/** {@code Chunk.isModified} of a chunk of the world is the game's own mark to save it. */
class ChunkMarkedModified1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static LevelChunk loaded() throws Exception {
        LevelChunk chunk = Allocated.of(LevelChunk.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new ChunkPos(2, 3));
        return chunk;
    }

    @Test
    void aMarkOfTheModHasTheGameSaveTheChunk() throws Exception {
        LevelChunk modern = loaded();
        Chunk chunk = new Chunk(null, modern);
        assertFalse(Chunk.mcc$get$isModified(chunk));
        Chunk.mcc$set$isModified(chunk, true);
        assertTrue(modern.isUnsaved());
    }

    @Test
    void theFlagIsTrueAfterAChangeOfTheGameAndGoneOnceSaved() throws Exception {
        LevelChunk modern = loaded();
        Chunk chunk = new Chunk(null, modern);
        modern.setUnsaved(true);
        assertTrue(Chunk.mcc$get$isModified(chunk));
        modern.setUnsaved(false);
        assertFalse(Chunk.mcc$get$isModified(chunk));
    }

    @Test
    void aModDoesNotTakeTheMarkOfTheGameAway() throws Exception {
        LevelChunk modern = loaded();
        modern.setUnsaved(true);
        Chunk.mcc$set$isModified(new Chunk(null, modern), false);
        assertTrue(modern.isUnsaved());
    }

    @Test
    void theChunkAsTheChunkSourceHandsItOut() throws Exception {
        LevelChunk modern = loaded();
        ImposterProtoChunk handed = Allocated.of(ImposterProtoChunk.class);
        Allocated.set(handed, ImposterProtoChunk.class, "wrapped", modern);
        Allocated.set(handed, ChunkAccess.class, "chunkPos", modern.getPos());
        Chunk chunk = new Chunk(null, handed);
        assertFalse(chunk.needsSaving(true));
        Chunk.mcc$set$isModified(chunk, true);
        assertTrue(modern.isUnsaved());
        assertTrue(chunk.needsSaving(true));
        assertTrue(Chunk.mcc$get$isModified(chunk));
    }

    /** A mod's own chunk may set the field where the original's {@code setChunkModified} did. */
    private static final class Own extends Chunk {
        Own() {
            super(null, 0, 0);
        }

        @Override
        public void setChunkModified() {
            Chunk.mcc$set$isModified(this, true);
        }
    }

    @Test
    void aChunkThatAModBuiltKeepsItsOwnFlag() {
        Chunk chunk = new Own();
        assertFalse(Chunk.mcc$get$isModified(chunk));
        chunk.setChunkModified();
        assertTrue(Chunk.mcc$get$isModified(chunk));
        Chunk.mcc$set$isModified(chunk, false);
        assertFalse(Chunk.mcc$get$isModified(chunk));
    }
}
