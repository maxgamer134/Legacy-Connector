package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The numbers in a map that a 1.12.2 mod brings along: read from ForgeRegistry.add. */
class ShippedNumbers1122Test {
    @Test
    void blocksGetTheLowestFreeNumbers() {
        var ids = OriginalBlocks1122.asOriginal(List.of("somemod:a", "somemod:b", "somemod:c", "somemod:d"));
        assertEquals(Map.of(253, "somemod:a", 254, "somemod:b", 256, "somemod:c", 257, "somemod:d"), ids.blocks());
        assertTrue(ids.on1122());
        assertNull(OriginalBlocks1122.asOriginal(List.of()));
    }
}
