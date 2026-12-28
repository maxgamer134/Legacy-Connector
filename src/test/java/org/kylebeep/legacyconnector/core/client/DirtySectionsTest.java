package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import java.util.Arrays;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

class DirtySectionsTest {
    private final Long2LongOpenHashMap waiting = new Long2LongOpenHashMap();

    @Test
    void aFewBlocksGoTheGamesOwnWay() {
        assertFalse(DirtySections.wide(0, 0, 0, 15, 15, 15));
        assertTrue(DirtySections.wide(0, 0, 0, 16, 15, 15));
        assertTrue(DirtySections.wide(-30_000_000, -64, -30_000_000, 30_000_000, 319, 30_000_000));
    }

    @Test
    void aSpanKeepsNegativeSections() {
        long span = DirtySections.span(-4, 19);
        assertEquals(-4, DirtySections.low(span));
        assertEquals(19, DirtySections.high(span));
        span = DirtySections.span(-8, -2);
        assertEquals(-8, DirtySections.low(span));
        assertEquals(-2, DirtySections.high(span));
    }

    @Test
    void aColumnMarkedTwiceWaitsOnceWithTheSectionsOfBoth() {
        DirtySections.add(waiting, -1, -1, 1, 1, 0, 3);
        DirtySections.add(waiting, 1, 1, 2, 2, -4, 1);
        assertEquals(12, waiting.size());
        assertEquals(DirtySections.span(-4, 3), waiting.get(ChunkPos.pack(1, 1)));
        assertEquals(DirtySections.span(0, 3), waiting.get(ChunkPos.pack(-1, -1)));
        assertEquals(DirtySections.span(-4, 1), waiting.get(ChunkPos.pack(2, 2)));
    }

    @Test
    void everyColumnInViewGetsItsTurnNearestFirstAndTheOthersWait() {
        DirtySections.add(waiting, -5, -5, 5, 5, 0, 1);
        long[] next = new long[7];
        double before = 0;
        int marked = 0;
        while (true) {
            int found = DirtySections.nearest(waiting, 0, 0, 5, c -> ChunkPos.getX(c) >= 0, next);
            if (found == 0) break;
            for (int i = 0; i < found; i++) {
                double distance = Math.hypot(ChunkPos.getX(next[i]), ChunkPos.getZ(next[i]));
                assertTrue(distance >= before, Arrays.toString(next));
                before = distance;
                assertTrue(waiting.containsKey(next[i]));
                waiting.remove(next[i]);
                marked++;
            }
        }
        assertEquals(6 * 11, marked);
        assertEquals(5 * 11, waiting.size());
    }

    @Test
    void columnsThePlayerHasLeftBehindAreDropped() {
        DirtySections.add(waiting, 0, 0, 3, 0, 0, 1);
        long[] next = new long[1];
        assertEquals(1, DirtySections.nearest(waiting, 5, 0, 3, c -> true, next));
        assertArrayEquals(new long[] {ChunkPos.pack(3, 0)}, next);
        assertEquals(2, waiting.size());
    }
}
