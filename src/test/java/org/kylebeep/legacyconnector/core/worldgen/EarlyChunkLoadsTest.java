package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EarlyChunkLoadsTest {
    private final Object level = new Object();
    private final EarlyChunkLoads loads = new EarlyChunkLoads();

    @Test
    void theModernEventIsNotPassedOnTwice() {
        assertTrue(loads.post(level, 5));
        assertFalse(loads.post(level, 5));
        assertTrue(loads.consume(level, 5));
        assertFalse(loads.consume(level, 5), "the chunk's next load is a new one");
        assertFalse(loads.consume(new Object(), 5));
    }

    /** What a mod put aside for the chunk's load event is taken up at the next one: with a neighbour's population or when the chunk is done. */
    @Test
    void aChunkCalledNotLoadedGetsItsEventAgain() {
        loads.post(level, 5);
        loads.refused(level, 5);
        assertTrue(loads.post(level, 5));
        loads.refused(level, 5);
        assertFalse(loads.consume(level, 5));
    }

    /** The mods know it until it goes or is in the world, also while its load event is due again. */
    @Test
    void anUnfinishedChunkGoesOnce() {
        assertFalse(loads.gone(level, 5));
        loads.post(level, 5);
        loads.refused(level, 5);
        assertTrue(loads.gone(level, 5));
        assertFalse(loads.gone(level, 5));
        assertTrue(loads.post(level, 5), "its next life");
        loads.consume(level, 5);
        assertFalse(loads.gone(level, 5), "in the world: it has the modern events");
        loads.know(level, 5);
        assertTrue(loads.gone(level, 5), "its saved data came back");
    }

    @Test
    void aHalfMadeChunkReadFromDiskIsLoadedAgain() {
        loads.post(level, 5);
        loads.forget(level, 5);
        assertFalse(loads.consume(level, 5));
    }
}
