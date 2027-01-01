package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Set;
import org.junit.jupiter.api.Test;

/** Subtypes above metadata 15 (a pack with raised limits): every value a placed or dropped subtype has belongs to that subtype's block. */
class WideMetadata1710Test {
    @Test
    void theNaturalFormOfAnOreIsInTheBlockItDropsAs() {
        // GregTech: material 12 in the second stone is 1012, 8000 more is the ore a world generates, which drops as 1012
        int[] owner = BlockFlattening1710.owners(Set.of(12, 1012), 65536, m -> {
            if (m > 16000) throw new IndexOutOfBoundsException(m);
            return m >= 8000 ? m - 8000 : m;
        });
        assertEquals(12, owner[12]);
        assertEquals(12, owner[8012]);
        assertEquals(1012, owner[1012]);
        assertEquals(1012, owner[9012]);
        assertEquals(0, owner[13], "no such subtype");
        assertEquals(0, owner[20012], "the block has no answer for it");
    }

    @Test
    void aLogsAxisStaysWithItsWood() {
        int[] owner = BlockFlattening1710.owners(Set.of(1, 2, 3), 16, m -> m & 3);
        assertEquals(1, owner[5]);
        assertEquals(1, owner[13]);
        assertEquals(0, owner[4]);
        assertEquals(16, owner.length);
    }
}
