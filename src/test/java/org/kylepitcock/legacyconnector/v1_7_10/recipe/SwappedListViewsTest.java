package org.kylepitcock.legacyconnector.v1_7_10.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.SwappedListViews;

/** Views kept at the front of a list a mod swapped in: no "added" events, replaced as a whole, found by identity. */
class SwappedListViewsTest {
    /** A list like a mod's own recipe list: every add(Object) is an event. */
    static final class EventList extends ArrayList<Object> {
        int events;

        @Override
        public boolean add(Object o) {
            events++;
            return super.add(o);
        }
    }

    @Test
    void viewsGoFirstWithoutEventsAndAreReplacedAsAWhole() {
        EventList list = new EventList();
        Object modA = new Object(), modB = new Object();
        list.add(modA);
        list.add(modB);
        int before = list.events;

        SwappedListViews views = new SwappedListViews();
        Object v1 = new Object(), v2 = new Object();
        List<Object> first = List.of(v1, v2);
        views.sync(list, first);
        assertEquals(List.of(v1, v2, modA, modB), list);
        assertEquals(before, list.events, "inserting the views is not an addition the list reports");
        assertTrue(views.contains(v1));
        assertFalse(views.contains(modA));

        views.sync(list, first); // same views: nothing moves
        assertEquals(4, list.size());

        Object w = new Object();
        Object modC = new Object();
        list.add(modC);
        views.sync(list, List.of(w));
        assertEquals(List.of(w, modA, modB, modC), list);
        assertFalse(views.contains(v1));
        assertTrue(views.contains(w));
        assertSame(modC, list.get(3));
    }

    @Test
    void aListThatRefusesEditsKeepsWhatItHolds() {
        List<Object> fixed = List.of(new Object());
        SwappedListViews views = new SwappedListViews();
        views.sync(fixed, List.of(new Object()));
        assertTrue(views.isEmpty());
        assertEquals(1, fixed.size());
    }
}
