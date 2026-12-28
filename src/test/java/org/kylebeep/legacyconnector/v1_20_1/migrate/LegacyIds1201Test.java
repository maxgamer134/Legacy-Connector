package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

/** Ids 1.20.1 made from a mod's strings that 1.21.1 reads more strictly: worldgen keys with a namespace, armour material names. */
class LegacyIds1201Test {
    @Test
    void worldgenKeysParseTheNamespaceAsIn1201() {
        assertEquals(Identifier.fromNamespaceAndPath("mymod", "ore/gem_upper"), WorldgenKeys1201.placedFeature("mymod:ore/gem_upper").identifier());
        assertEquals(Registries.PLACED_FEATURE, WorldgenKeys1201.placedFeature("x").registryKey());
        assertEquals(Identifier.withDefaultNamespace("ore_iron"), WorldgenKeys1201.configuredFeature("ore_iron").identifier());
        assertEquals(Registries.CONFIGURED_FEATURE, WorldgenKeys1201.configuredFeature("x").registryKey());
        assertEquals(Identifier.fromNamespaceAndPath("mymod", "village/start"), WorldgenKeys1201.templatePool("mymod:village/start").identifier());
        assertEquals(Registries.TEMPLATE_POOL, WorldgenKeys1201.templatePool("x").registryKey());
    }

    @Test
    void armourLayerIdsKeepValidNamesAndCleanTheRest() {
        assertEquals(Identifier.fromNamespaceAndPath("mymod", "steel"), ArmorCompat.layerId("mymod:steel"));
        assertEquals(Identifier.withDefaultNamespace("iron"), ArmorCompat.layerId("iron"));
        assertEquals(Identifier.withDefaultNamespace("yellow_seathworm"), ArmorCompat.layerId("yellow seathworm"));
        assertEquals(Identifier.fromNamespaceAndPath("mymod", "dragon_scale_red"), ArmorCompat.layerId("MyMod:Dragon Scale Red"));
        assertEquals(Identifier.fromNamespaceAndPath("mymod", "a_b"), ArmorCompat.layerId("mymod:a:b"));
    }
}
