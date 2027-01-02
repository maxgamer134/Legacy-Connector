package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** A legacy biome array is filled again only after a change (#941). */
class BiomesSeenTest {
    @Test
    void biomesAreReadAgainAfterAChange() {
        Object[] containers = {"a", "b"};
        var seen = BiomesSeen.of(2, i -> containers[i], 100);
        assertTrue(seen.stillHolds(2, i -> containers[i], 100));
        assertTrue(seen.stillHolds(2, i -> containers[i], 100 + BiomesSeen.KEPT - 1));
        assertFalse(seen.stillHolds(2, i -> containers[i], 100 + BiomesSeen.KEPT)); // an answer from elsewhere is not kept for ever
        containers[1] = new String("b"); // the game put a new container there
        assertFalse(seen.stillHolds(2, i -> containers[i], 100));
    }
}
