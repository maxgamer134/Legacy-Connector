package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The tracker entry's players over the modern set of connections (here numbers, seen as "p" + number). */
class WatchersTest {
    private final Set<Integer> game = new HashSet<>(List.of(1, 2));
    private final Set<String> players = Watchers.of(() -> game, c -> "p" + c,
            o -> o instanceof String s && s.startsWith("p") ? Integer.valueOf(s.substring(1)) : null);

    @Test
    void takingAPlayerOutTakesTheConnectionOut() {
        assertTrue(players.remove("p1"));
        assertEquals(Set.of(2), game);
        assertFalse(players.contains("p1"));
        assertFalse(players.remove("something else"));
    }

    @Test
    void itShowsLaterViewersAndAWalkMayRemove() {
        game.add(3);
        assertEquals(3, players.size());
        players.removeIf(p -> p.equals("p2"));
        for (var it = players.iterator(); it.hasNext(); ) if (it.next().equals("p3")) it.remove();
        assertEquals(Set.of(1), game);
    }
}
