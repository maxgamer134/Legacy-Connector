package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** PathFinder.createEntityPathTo of 1.7.10: isPathingInWater shuts water, unless canEntityDrown and the entity is in water. */
class SearchWaterCost1710Test {
    @Test
    void waterIsShutOnlyForAvoidingMobsThatAreNotSwimming() {
        assertEquals(-1.0F, LegacyMobRules.searchWaterCost(true, false, true));
        assertEquals(-1.0F, LegacyMobRules.searchWaterCost(true, true, false));
        assertEquals(0.0F, LegacyMobRules.searchWaterCost(true, true, true));
        assertEquals(0.0F, LegacyMobRules.searchWaterCost(false, false, false));
    }
}
