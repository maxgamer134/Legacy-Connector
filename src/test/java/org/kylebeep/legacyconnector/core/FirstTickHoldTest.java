package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class FirstTickHoldTest {
    @Test
    void oneThatGenerationPlacedWaitsForTheChunksOnTheirWay() {
        assertEquals(1, FirstTickHold.next(0, () -> true, () -> true));
        assertEquals(2, FirstTickHold.next(1, () -> false, () -> true), "the mark is used up by now");
        assertEquals(FirstTickHold.STARTED, FirstTickHold.next(2, () -> false, () -> false));
        assertEquals(FirstTickHold.STARTED, FirstTickHold.next(FirstTickHold.MAX_TICKS, () -> true, () -> true));
        assertEquals(FirstTickHold.STARTED, FirstTickHold.next(FirstTickHold.STARTED, () -> true, () -> true));
    }

    @Test
    void oneThatWasPlacedByHandStartsAtOnce() {
        var level = new Object();
        var machine = new BlockPos(1, 70, 1);
        assertEquals(FirstTickHold.STARTED, FirstTickHold.next(0, () -> FirstTickHold.take(level, machine), () -> true));
    }

    @Test
    void aMarkIsUsedOnceAndGoesWithItsChunk() {
        var level = new Object();
        var wall = new BlockPos(3, 70, 5);
        var far = new BlockPos(40, 70, 5);
        FirstTickHold.mark(level, wall);
        FirstTickHold.mark(level, far);
        assertTrue(FirstTickHold.take(level, wall));
        assertFalse(FirstTickHold.take(level, wall));
        FirstTickHold.unloaded(level, new ChunkPos(far));
        assertFalse(FirstTickHold.take(level, far), "loaded again it ticks at once");
    }
}
