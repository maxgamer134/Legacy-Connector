package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;

/** The light map is made every tick in hosted mods' dimensions; elsewhere a performance mod may go on saving the work. */
class LightMapTicksTest {
    @Test
    void hostedDimensionsNeedEveryTick() throws Exception {
        assertTrue(LightMapTicks.ofHostedMod(Allocated.of(LegacyDimensionEffects.class)));
        assertTrue(LightMapTicks.ofHostedMod(Allocated.of(LegacyDimensionEffects1122.class)));
        assertFalse(LightMapTicks.ofHostedMod(Allocated.of(DimensionSpecialEffects.OverworldEffects.class)));
        assertFalse(LightMapTicks.ofHostedMod(null));
    }
}
