package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DiscsBySound1201Test {
    @Test
    void aModRemovesAndPutsAsInTheOldMap() {
        Map<String, Integer> registered = new HashMap<>();
        Map<String, Integer> discs = new DiscsBySound<>(() -> registered);
        assertNull(discs.remove(null), "Architectury takes the entry of the not yet registered sound out");
        assertNull(discs.put("music", 1));
        assertEquals(1, discs.get("music"));
        registered.put("game", 2);
        assertEquals(2, discs.size(), "discs registered later are seen too");
        assertEquals(1, discs.remove("music"));
        assertEquals(Map.of("game", 2), discs);
    }
}
