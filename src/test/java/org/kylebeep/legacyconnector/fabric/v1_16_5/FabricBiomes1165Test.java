package org.kylebeep.legacyconnector.fabric.v1_16_5;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** The configured feature key of a 1.16 Fabric mod's biome modification is the placed feature's of the same id. */
class FabricBiomes1165Test {
    @Test
    void aConfiguredFeatureKeyBecomesThePlacedOne() {
        Identifier id = Identifier.parse("my:oregen");
        var placed = ResourceKey.create(Registries.PLACED_FEATURE, id);
        assertEquals(placed, FabricBiomes1165.placedKey(ResourceKey.create(Registries.CONFIGURED_FEATURE, id)));
        assertSame(placed, FabricBiomes1165.placedKey(placed));
    }
}
