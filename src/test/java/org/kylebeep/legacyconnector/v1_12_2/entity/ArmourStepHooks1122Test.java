package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The armour's share of a hit runs through the legacy class when a mod changed the step or the calculation inside it. */
class ArmourStepHooks1122Test {
    private static final String SOURCE = "(Llegacyconnector/v1_12_2/net/minecraft/util/DamageSource;F)";

    private static boolean changed(String method) {
        return LivingSteps1122.armourChanged((name, desc) -> (name + desc).equals(method));
    }

    @Test
    void theStepOrTheCalculation() {
        assertEquals(true, changed("damageEntity" + SOURCE + "V"));
        assertEquals(true, changed("applyArmorCalculations" + SOURCE + "F"), "only the calculation is changed");
        assertEquals(false, changed("applyPotionDamageCalculations" + SOURCE + "F"));
        assertEquals(false, changed(""));
    }
}
