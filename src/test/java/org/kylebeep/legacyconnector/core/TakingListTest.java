package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** Each way a mod empties a list it was given tells what went. */
class TakingListTest {
    private static List<String> taken(Consumer<TakingList<String>> how) {
        var out = new ArrayList<String>();
        how.accept(new TakingList<>(List.of("a", "b", "c"), out::add, out::remove));
        return out;
    }

    @Test
    void everyWayOut() {
        var all = List.of("a", "b", "c");
        assertEquals(all, taken(l -> {
            while (!l.isEmpty()) l.remove(0);
        }));
        assertEquals(all, taken(l -> {
            while (!l.isEmpty()) l.remove(l.get(0));
        }));
        assertEquals(all, taken(l -> {
            for (var i = l.iterator(); i.hasNext();) {
                i.next();
                i.remove();
            }
        }));
        assertEquals(all, taken(ArrayList::clear));
        assertEquals(all, taken(l -> l.removeIf(s -> true)));
        assertEquals(all, taken(l -> l.removeAll(all)));
        assertEquals(List.of("a", "c"), taken(l -> l.retainAll(List.of("b"))));
        assertEquals(List.of("b", "c"), taken(l -> l.subList(1, 3).clear()));
        assertEquals(List.of("a", "c"), taken(l -> {
            l.removeFirst();
            l.removeLast();
        }));
    }

    @Test
    void whatComesBackIsNotOut() {
        assertTrue(taken(l -> {
            l.remove("b");
            l.add("b");
        }).isEmpty());
        assertTrue(taken(l -> l.remove("z")).isEmpty());
    }
}
