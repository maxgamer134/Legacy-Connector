package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** One test in a class of its own: run alone, nothing has asked for vanilla's effects before it, as on a server without a mod that uses them. */
class PotionEffectNbt1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1122Test.bootstrap();
    }

    @Test
    void aVanillaEffectIsReadByItsIdBeforeAnythingElseAskedForOne() throws Exception {
        PotionEffect effect = PotionEffect.readCustomPotionEffectFromNBT(new NBTTagCompound(TagParser.parseCompoundFully("{Id:19b,Amplifier:1b,Duration:40}")));
        assertNotNull(effect);
        assertEquals(MobEffects.POISON, effect.mcc$toModern().getEffect());
    }
}
