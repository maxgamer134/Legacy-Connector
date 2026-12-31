package org.kylebeep.legacyconnector.v1_12_2;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.ReflectionHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge threw for a field the class does not have: a mod that asks whether another one patched it in reads the answer from that. */
class UnknownFields1122Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void aFieldTheGameNeverHadIsAnException() {
        assertThrows(ReflectionHelper.UnableToFindFieldException.class, () -> ReflectionHelper.findField(EntityLivingBase.class, "aPatchedInField"));
        assertThrows(RuntimeException.class, () -> ObfuscationReflectionHelper.getPrivateValue(Entity.class, null, "aPatchedInField", "anotherOne"));
    }

    @Test
    void aFieldTheGameHadIsFound() {
        assertNotNull(ReflectionHelper.findField(Entity.class, "nextStepDistance", "field_70150_b"));
        assertNotNull(ReflectionHelper.findField(EntityLivingBase.class, "nextStepDistance"), "a field of the class above");
    }
}
