package org.kylepitcock.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.IdentityHashMap;
import org.junit.jupiter.api.Test;

class IntrusiveHoldersTest {
    /** A map whose count is off by one, as pack run 51 left it (size -1, no entry), until it is cleared. */
    private static final class SkewedMap extends IdentityHashMap<Object, String> {
        int skew = -1;

        @Override
        public int size() {
            return super.size() + skew;
        }

        @Override
        public void clear() {
            super.clear();
            skew = 0;
        }
    }

    @Test
    void droppedEntriesGoAndTheRestStay() {
        Object a = new Object(), b = new Object(), c = new Object();
        IdentityHashMap<Object, String> map = new IdentityHashMap<>();
        map.put(a, "a");
        map.put(b, "b");
        map.put(c, "c");

        IntrusiveHolders.Result r = IntrusiveHolders.rebuildWithout(map, k -> k == b);

        assertEquals(1, r.dropped());
        assertFalse(r.countWasWrong());
        assertEquals(2, map.size());
        assertTrue(map.containsKey(a) && map.containsKey(c) && !map.containsKey(b));
    }

    @Test
    void aWrongCountIsReportedAndRepaired() {
        SkewedMap map = new SkewedMap();
        Object a = new Object();
        map.put(a, "a");

        IntrusiveHolders.Result r = IntrusiveHolders.rebuildWithout(map, k -> true);

        assertTrue(r.countWasWrong());
        assertEquals(0, r.reportedSize());
        assertEquals(1, r.entries());
        assertEquals(0, map.size(), "vanilla's freeze checks the count: it must be zero when nothing is left");
        assertTrue(map.isEmpty());
    }
}
