package org.kylebeep.legacyconnector.v1_13_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.neoforged.neoforge.event.level.ChunkDataEvent;
import org.junit.jupiter.api.Test;

/** Forge 25 never posted ChunkDataEvent.Load; it did post Save. A listener of any other version keeps both. */
class UnpostedEvents1132Test {
    @Test
    void onlyTheLoadEventWasNeverPosted() {
        assertTrue(UnpostedEvents1132.neverPosted(ChunkDataEvent.Load.class));
        assertFalse(UnpostedEvents1132.neverPosted(ChunkDataEvent.Save.class));
        assertFalse(UnpostedEvents1132.never(UnpostedEvents1132Test.class, ChunkDataEvent.Load.class), "this class is no 1.13.2 mod's");
    }
}
