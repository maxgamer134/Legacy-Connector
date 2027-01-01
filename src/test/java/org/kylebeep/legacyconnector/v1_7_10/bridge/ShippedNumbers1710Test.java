package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The numbers in a map that a 1.7.10 mod with many blocks brings along: read from FMLControlledNamespacedRegistry.add, one list for blocks and items. */
class ShippedNumbers1710Test {
    @Test
    void blocksSkipTheGamesOwnItems() {
        Map<String, Integer> blocks = new LinkedHashMap<>();
        for (int i = 0; i < 100; i++) blocks.put("somemod:b" + i, -1);
        var ids = OriginalBlocks1710.asOriginal(blocks, List.of("somemod:b85", "somemod:sword"));
        assertEquals("somemod:b0", ids.blocks().get(165));
        assertEquals("somemod:b5", ids.blocks().get(176));
        assertEquals("somemod:b84", ids.blocks().get(255));
        assertNull(ids.blocks().get(256), "the iron shovel's");
        assertEquals("somemod:b85", ids.blocks().get(423));
        assertEquals("somemod:b85", ids.items().get(423));
        assertEquals("somemod:sword", ids.items().get(4096));
    }
}
