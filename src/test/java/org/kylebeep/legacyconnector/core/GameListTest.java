package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The one list object of a legacy field over a game list that is made anew when something changes. */
class GameListTest {
    private ArrayList<String> data = new ArrayList<>(List.of("a", "b"));
    private long tick = 5;
    private final GameList<String> list = new GameList<>(() -> data, () -> tick);

    @Test
    void aKeptReferenceShowsTheListOfTheMoment() {
        data = new ArrayList<>(List.of("a", "b", "c"));
        assertEquals(3, list.size());
        assertEquals("c", list.get(2));
        assertTrue(list.contains("c"));
        assertEquals(List.of("a", "b", "c"), new ArrayList<>(list));
    }

    @Test
    void aWalkGoesOverTheListItBeganOn() {
        int seen = 0;
        for (var ignored : list) {
            data = new ArrayList<>(List.of("x"));
            seen++;
        }
        assertEquals(2, seen);
    }

    @Test
    void whatIsThereAlreadyIsNotListedTwice() {
        list.add(data.get(0));
        assertEquals(2, list.size());
        list.addAll(List.of("a", "b", "c"));
        assertEquals(3, list.size());
    }

    @Test
    void aRemovalByHandIsRememberedOnceAndForItsTickOnly() {
        String a = data.get(0), b = data.get(1);
        assertTrue(list.remove(a));
        assertTrue(list.takeRemoved(a));
        assertFalse(list.takeRemoved(a));
        list.remove(0);
        tick++;
        assertFalse(list.takeRemoved(b));
    }

    @Test
    void puttingItBackIsNoRemoval() {
        String a = data.get(0);
        list.remove(a);
        list.add(a);
        assertFalse(list.takeRemoved(a));
    }

    @Test
    void nothingIsHeldAfterTheWorldIsGone() {
        list.letGo();
        assertEquals(0, list.size());
    }

    @Test
    void theGamesMembersMakeANewListOnlyWhenTheyChange() {
        var game = new ArrayList<>(List.of("p"));
        var mirrored = new Mirrored<String, String>(() -> game, s -> s.toUpperCase(), () -> tick);
        var first = mirrored.get();
        assertTrue(first == mirrored.get());
        game.add("q");
        assertEquals(List.of("P", "Q"), mirrored.get());
        assertEquals(List.of("P"), first);
    }
}
