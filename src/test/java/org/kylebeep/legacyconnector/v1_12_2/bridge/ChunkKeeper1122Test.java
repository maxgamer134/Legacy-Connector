package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChunkKeeper1122Test {
    private final Set<Long> tickets = new HashSet<>();
    private final ChunkKeeper1122.Tickets held = new ChunkKeeper1122.Tickets() {
        @Override
        public void hold(long chunk) {
            assertTrue(tickets.add(chunk), "held twice");
        }

        @Override
        public void release(long chunk) {
            assertTrue(tickets.remove(chunk), "released without a ticket");
        }
    };

    @Test
    void aRefusedChunkIsHeldUntilTheProviderLetsItGo() {
        ChunkKeeper1122 keeper = new ChunkKeeper1122();
        keeper.loaded(1);
        keeper.loaded(2);
        keeper.pass(c -> c != 1, held);
        keeper.pass(c -> c != 1, held);
        assertEquals(Set.of(1L), tickets);
        keeper.pass(c -> true, held);
        assertEquals(Set.of(), tickets);
    }

    @Test
    void anUnloadedDimensionHoldsNothing() {
        ChunkKeeper1122 keeper = new ChunkKeeper1122();
        keeper.loaded(1);
        keeper.loaded(2);
        keeper.pass(c -> false, held);
        keeper.close(held);
        assertEquals(Set.of(), tickets);
        keeper.pass(c -> false, held);
        assertEquals(Set.of(), tickets);
    }

    @Test
    void aProviderThatAlwaysRefusesHoldsNoMoreThanTheLimit() {
        ChunkKeeper1122 keeper = new ChunkKeeper1122();
        for (int i = 0; i < ChunkKeeper1122.MOST + 10; i++) keeper.loaded(i);
        assertTrue(keeper.pass(c -> false, held), "said once");
        assertFalse(keeper.pass(c -> false, held));
        assertEquals(ChunkKeeper1122.MOST, tickets.size());
        assertEquals(ChunkKeeper1122.MOST, keeper.held());
    }
}
