package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A mod reads the map of playing sounds once and keeps it: it has to follow the engine, and changing it must not throw. */
class LiveMapTest {
    @Test
    void aKeptMapFollowsWhatPlays() {
        Map<String, String> playing = new HashMap<>();
        Map<String, String> kept = new LiveMap<>(() -> new HashMap<>(playing), playing::get, playing::remove);
        assertFalse(kept.containsKey("hum"));
        playing.put("hum", "1");
        assertTrue(kept.containsKey("hum"));
        assertEquals(Map.of("hum", "1"), kept);
        playing.clear();
        assertTrue(kept.isEmpty());
    }

    @Test
    void takingOutReachesTheStoreAndAddingDoesNot() {
        Map<String, String> playing = new HashMap<>(Map.of("hum", "1", "bell", "2"));
        Map<String, String> kept = new LiveMap<>(() -> new HashMap<>(playing), playing::get, playing::remove);
        kept.put("other", "3");
        assertEquals(Map.of("hum", "1", "bell", "2"), playing);
        assertEquals("1", kept.remove("hum"));
        assertEquals(Map.of("bell", "2"), playing);
        kept.values().removeIf("2"::equals);
        assertTrue(playing.isEmpty());
    }
}
