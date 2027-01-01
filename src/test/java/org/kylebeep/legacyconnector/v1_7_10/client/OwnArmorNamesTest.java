package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The name behind an armor's render index in the list of its mod's own player renderer (#786). */
class OwnArmorNamesTest {
    @Test
    void onlyTheNamesAfterTheGamesFiveAreTheMods() {
        List<String> list = List.of("cloth", "chain", "iron", "diamond", "gold", "suit");
        assertEquals("suit", OwnArmorNames.own(list, 5));
        for (int index : new int[] {-1, 0, 4, 6}) assertNull(OwnArmorNames.own(list, index), "index " + index);
        assertNull(OwnArmorNames.own(List.of(), 5));
    }
}
