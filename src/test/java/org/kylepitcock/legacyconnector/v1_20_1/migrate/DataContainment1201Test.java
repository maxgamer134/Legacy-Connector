package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The ids of a failed registry freeze, which the containment's retry leaves out together with every legacy entry that names them. */
class DataContainment1201Test {
    @Test
    void unboundValuesAsListedByTheRegistry() {
        String message = "Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/placed_feature]: "
                + "[productivebees:crimson_fungus_bees, productivebees:warped_fungus_bees]";
        assertEquals(List.of("productivebees:crimson_fungus_bees", "productivebees:warped_fungus_bees"),
                List.copyOf(DataContainment1201.unboundIds(message)));
        assertEquals(List.of("tetra:forged_ruins/up_cap"), List.copyOf(DataContainment1201.unboundIds(
                "Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/template_pool]: [tetra:forged_ruins/up_cap]")));
    }

    @Test
    void unboundValuesWrittenAsKeys() {
        assertEquals(List.of("a:b", "c:d"), List.copyOf(DataContainment1201.unboundIds(
                "Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/biome]: [ResourceKey[minecraft:worldgen/biome / a:b], "
                        + "ResourceKey[minecraft:worldgen/biome / c:d]]")));
    }

    @Test
    void otherMessagesNameNothing() {
        assertTrue(DataContainment1201.unboundIds("Failed to parse either").isEmpty());
        assertTrue(DataContainment1201.unboundIds("Unbound values in registry ResourceKey[minecraft:root / minecraft:worldgen/biome]").isEmpty());
    }

    @Test
    void theGeneratedDataPackIsLegacyContent() {
        assertTrue(DataContainment1201.legacyPack("legacyconnector_legacy_data"));
        assertTrue(!DataContainment1201.legacyPack("vanilla"));
        assertTrue(!DataContainment1201.legacyPack(null));
    }
}
