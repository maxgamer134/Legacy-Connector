package org.kylepitcock.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import testmod1122.HookPotions;

/** A 1.12 potion that applies its attribute changes itself is asked to; one that only registers them gets them as modern modifiers. */
class PotionAttributes1122Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void overridingEitherMethodMakesThePotionApplyItsChanges() {
        assertTrue(Effects1122.LegacyEffect.ownsAttributes(HookPotions.OwnChanges.class));
        assertTrue(Effects1122.LegacyEffect.ownsAttributes(HookPotions.OwnRemoval.class));
    }

    @Test void aPotionThatOnlyRegistersChangesKeepsTheModernModifiers() {
        assertFalse(Effects1122.LegacyEffect.ownsAttributes(HookPotions.Registered.class));
    }
}
