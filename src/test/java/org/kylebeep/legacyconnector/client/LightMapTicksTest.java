package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.junit.jupiter.api.AfterEach;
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

    /** Another mod's mixins may answer both questions for an effect of its own: the player then has no night vision effect, yet the mod's amount counts. */
    @Test
    void anotherModsNightVisionKeepsItsOwnAmount() {
        assertTrue(LightMapTicks.nightVisionActive(true));
        assertEquals(0.7F, LightMapTicks.nightVisionAmount(null, 0.5F, () -> 0.7F));
    }

    /** A coremod's hook turned it on without any effect: the game's amount would need the effect, so it is not asked. */
    @Test
    void withoutAnyEffectTheGameIsNotAsked() {
        assertTrue(LightMapTicks.answered(false, true));
        assertEquals(0.0F, LightMapTicks.nightVisionAmount(null, 0.5F, () -> { throw new AssertionError("asked"); }));
    }

    /** The other mod's hook sits outside this layer's: it changes the no given here, and only then is the amount asked. */
    @Test
    void aYesGivenAfterThisLayerAnsweredCounts() {
        assertFalse(LightMapTicks.nightVisionActive(false));
        assertEquals(0.7F, LightMapTicks.nightVisionAmount(null, 0.5F, () -> 0.7F));
        assertFalse(LightMapTicks.answered(true, false), "a coremod took it away");
        assertEquals(0.7F, LightMapTicks.nightVisionAmount(null, 0.5F, () -> 0.7F));
    }

    @AfterEach
    void forget() {
        LightMapTicks.nightVisionActive(false);
    }
}
