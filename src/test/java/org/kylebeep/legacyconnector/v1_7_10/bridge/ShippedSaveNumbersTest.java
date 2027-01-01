package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A save a mod brings along without a list of its own is read by the numbers of the original game. */
class ShippedSaveNumbersTest {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void numbersOfAModAlone() {
        Map<String, Integer> blocks = new LinkedHashMap<>();
        for (int i = 0; i < 8; i++) blocks.put("mod:b" + i, -1);
        blocks.put("mod:own", 500);
        var ids = OriginalBlocks1710.asOriginal(blocks, List.of("mod:a", "mod:b0", "mod:c"));
        assertEquals("mod:b0", ids.blocks().get(165));
        assertEquals("mod:b4", ids.blocks().get(169));
        assertEquals("mod:b7", ids.blocks().get(178));
        assertEquals("mod:own", ids.blocks().get(500));
        assertEquals(Map.of(4096, "mod:a", 165, "mod:b0", 4097, "mod:c"), ids.items());
        assertNull(OriginalBlocks1710.asOriginal(Map.of(), List.of()));
    }
}
