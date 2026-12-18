package org.kylepitcock.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraft.util.EntityDamageSource;
import org.junit.jupiter.api.Test;
import testmod1122.HookDamage;

/** A mod's damage source that names deaths itself is asked for the message; the shim's own sources keep the modern one. */
class DeathMessages1122Test {
    @Test void aModSourceThatOverridesGetDeathMessageNamesTheDeath() {
        assertTrue(DamageSource.mcc$ownsDeathMessage(HookDamage.OwnWords.class));
        assertTrue(DamageSource.mcc$ownsDeathMessage(HookDamage.InheritedWords.class));
    }

    @Test void sourcesWithoutTheirOwnWordsKeepTheModernMessage() {
        assertFalse(DamageSource.mcc$ownsDeathMessage(HookDamage.TypeOnly.class));
        assertFalse(DamageSource.mcc$ownsDeathMessage(EntityDamageSource.class));
        assertFalse(DamageSource.mcc$ownsDeathMessage(DamageSource.class));
    }
}
