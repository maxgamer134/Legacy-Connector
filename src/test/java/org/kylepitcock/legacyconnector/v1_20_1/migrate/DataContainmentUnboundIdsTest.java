package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DataContainmentUnboundIdsTest {
    @Test void bareIdsOf121AreRead() {
        Set<String> ids = DataContainment1201.unboundIds("Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/placed_feature]: [minecraft:ore_coal, ars_nouveau:lake_lava]");
        assertEquals(List.of("minecraft:ore_coal", "ars_nouveau:lake_lava"), List.copyOf(ids));
    }

    @Test void resourceKeyIdsAreRead() {
        Set<String> ids = DataContainment1201.unboundIds("Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/biome]: [ResourceKey[minecraft:worldgen/biome / a:b], ResourceKey[minecraft:worldgen/biome / c:d]]");
        assertEquals(List.of("a:b", "c:d"), List.copyOf(ids));
    }

    @Test void otherMessagesHaveNone() {
        assertTrue(DataContainment1201.unboundIds("Missing key x").isEmpty());
        assertTrue(DataContainment1201.unboundIds(null).isEmpty());
    }
}
