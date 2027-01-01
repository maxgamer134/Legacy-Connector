package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

/** A tile entity written with its chunk finds its other half in that chunk (#151: Fisk's display stands loaded it again, the server stood still meanwhile). */
class UnloadingChunkTest {
    /** A chunk as the write sees it: blocks are written before the tile entities, as the game does. */
    private static final class Chunk implements UnloadingChunk.Marks {
        final Map<String, String> blocks = new HashMap<>(Map.of("a", "stone"));
        final Map<String, Object> tiles = new HashMap<>(Map.of("lower", "tile"));
        boolean unsaved;
        int writes;

        @Override
        public boolean unsaved() {
            return unsaved;
        }

        @Override
        public void unsaved(boolean unsaved) {
            this.unsaved = unsaved;
        }

        @Override
        public Object tiles() {
            return Map.copyOf(tiles);
        }

        String write(Supplier<Object> tile) {
            return UnloadingChunk.write("overworld", 5, this, this, () -> {
                writes++;
                String data = blocks.toString();
                List<String> written = new ArrayList<>(tiles.keySet());
                UnloadingChunk.asking(true, tile);
                written.sort(null);
                return data + written;
            });
        }
    }

    @Test
    void theOtherHalfIsReadFromTheChunkThatIsWritten() {
        Chunk chunk = new Chunk();
        assertEquals("{a=stone}[lower]", chunk.write(() -> {
            assertEquals(chunk, UnloadingChunk.at("overworld", 5));
            return null;
        }));
        assertEquals(1, chunk.writes);
        assertNull(UnloadingChunk.asking(true, () -> UnloadingChunk.at("overworld", 5)), "the data is written, the game loads the chunk as always");
    }

    @Test
    void aTileEntityThatIsToldItsChunkGoesStillFindsIt() {
        List<Object> found = new ArrayList<>();
        UnloadingChunk.tiles("overworld", 5, "chunk", () -> {
            found.add(UnloadingChunk.at("overworld", 5)); // the game's own tile entities ask as always
            UnloadingChunk.leaving(() -> {
                assertTrue(UnloadingChunk.leavingTile(), "nothing is loaded for the question");
                assertFalse(UnloadingChunk.inEvent(), "a block it sets is told to the blocks around");
                found.add(UnloadingChunk.at("overworld", 5));
                found.add(UnloadingChunk.at("overworld", 6));
            });
            assertFalse(UnloadingChunk.leavingTile());
        });
        assertEquals(java.util.Arrays.asList(null, "chunk", null), found);
        UnloadingChunk.leaving(() -> assertNull(UnloadingChunk.at("overworld", 5)));
        assertFalse(UnloadingChunk.writing());
    }

    @Test
    void aCrashedServerIsNotLive() {
        assertTrue(Servers.live(true, false));
        assertFalse(Servers.live(false, false), "halted");
        assertFalse(Servers.live(true, true), "a crash leaves the running flag as it was");
    }

    @Test
    void aBlockChangedMeanwhileIsInTheData() {
        Chunk chunk = new Chunk();
        assertEquals("{a=dirt}[lower]", chunk.write(() -> {
            Chunk there = (Chunk) UnloadingChunk.at("overworld", 5);
            if (!"dirt".equals(there.blocks.put("a", "dirt"))) there.unsaved = true;
            return null;
        }));
        assertEquals(2, chunk.writes);
        assertFalse(chunk.unsaved);
    }

    @Test
    void aTileEntityMadeMeanwhileIsInTheData() {
        Chunk chunk = new Chunk();
        assertEquals("{a=stone}[lower, upper]", chunk.write(() -> ((Chunk) UnloadingChunk.at("overworld", 5)).tiles.putIfAbsent("upper", "tile")));
        assertEquals(2, chunk.writes);
    }

    @Test
    void aTileEntityThatChangesTheChunkEachTimeComesToAnEnd() {
        Chunk chunk = new Chunk();
        chunk.write(() -> ((Chunk) UnloadingChunk.at("overworld", 5)).unsaved = true);
        assertEquals(3, chunk.writes);
        assertTrue(chunk.unsaved);
    }

    @Test
    void nobodyElseGetsIt() throws Exception {
        Chunk chunk = new Chunk();
        chunk.write(() -> {
            assertNull(UnloadingChunk.at("overworld", 6));
            assertNull(UnloadingChunk.at("nether", 5));
            assertNull(UnloadingChunk.asking(false, () -> UnloadingChunk.at("overworld", 5)), "a modern tile entity, or a task run while the server waits");
            Object[] other = {"not run"};
            Thread thread = new Thread(() -> other[0] = UnloadingChunk.at("overworld", 5));
            thread.start();
            try {
                thread.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            assertNull(other[0]);
            return null;
        });
    }

    @Test
    void twoChunksThatGoTogetherEachAnswerForThemselves() {
        Chunk first = new Chunk(), second = new Chunk();
        first.write(() -> UnloadingChunk.asking(false, () -> UnloadingChunk.write("overworld", 6, second, second, () -> UnloadingChunk.asking(true, () -> {
            assertEquals(second, UnloadingChunk.at("overworld", 6));
            assertNull(UnloadingChunk.at("overworld", 5));
            return null;
        }))));
        first.write(() -> {
            assertEquals(first, UnloadingChunk.at("overworld", 5));
            return null;
        });
        assertFalse(UnloadingChunk.writing());
    }

    @Test
    void aFailedWriteLeavesNothingBehind() {
        Chunk chunk = new Chunk();
        assertThrows(IllegalStateException.class, () -> chunk.write(() -> {
            throw new IllegalStateException();
        }));
        assertFalse(UnloadingChunk.writing());
    }

    @Test
    void aModsHandlerOfTheUnloadEventGetsTheChunkThatGoes() {
        Chunk chunk = new Chunk();
        UnloadingChunk.during("overworld", 5, chunk, false, () -> {
            assertEquals(chunk, UnloadingChunk.at("overworld", 5));
            assertNull(UnloadingChunk.at("overworld", 6));
            assertNull(UnloadingChunk.at("nether", 5));
            assertTrue(UnloadingChunk.inEvent());
            UnloadingChunk.asking(false, () -> {
                assertFalse(UnloadingChunk.inEvent(), "others have their turn while the server waits");
                return null;
            });
            chunk.blocks.put("a", "dirt");
            chunk.unsaved = true;
        });
        assertNull(UnloadingChunk.at("overworld", 5));
        assertFalse(UnloadingChunk.inEvent());
        assertTrue(chunk.unsaved, "the game saves it after the event");
        assertEquals("{a=dirt}[lower]", chunk.write(() -> {
            assertFalse(UnloadingChunk.inEvent());
            return null;
        }));
    }

    @Test
    void readingInTheEventsMarksNothing() {
        Chunk chunk = new Chunk();
        for (boolean saved : new boolean[] {false, true}) UnloadingChunk.during("overworld", 5, chunk, saved, () -> assertEquals(chunk, UnloadingChunk.at("overworld", 5)));
        assertFalse(chunk.unsaved);
        assertEquals(0, chunk.writes);
    }

    @Test
    void theEventIsPostedOnceAndAFailureEndsTheTurn() {
        Chunk chunk = new Chunk();
        int[] posted = {0};
        assertThrows(IllegalStateException.class, () -> UnloadingChunk.during("overworld", 5, chunk, true, () -> {
            posted[0]++;
            throw new IllegalStateException();
        }));
        assertEquals(1, posted[0]);
        assertFalse(UnloadingChunk.writing());
        assertFalse(UnloadingChunk.inEvent());
    }

    @Test
    void theGameWritesTheTicksBehindTheTileEntities() throws Exception {
        ClassNode game = new ClassNode();
        try (var in = UnloadingChunkTest.class.getClassLoader().getResourceAsStream("net/minecraft/world/level/chunk/storage/ChunkSerializer.class")) {
            new ClassReader(in).accept(game, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        List<String> calls = new ArrayList<>();
        for (var m : game.methods) {
            if (m.name.equals("write")) for (var i : m.instructions) if (i instanceof MethodInsnNode c) calls.add(c.name);
        }
        assertTrue(calls.indexOf("getBlockEntityNbtForSaving") >= 0 && calls.indexOf("saveTicks") > calls.indexOf("getBlockEntityNbtForSaving"), calls.toString());
    }
}
