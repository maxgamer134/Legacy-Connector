package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** An old mod's "for ever" is the game's endless effect, and the mod reads its own number for it; every other time stays. */
class EndlessEffectsTest {
    private static final int MAX = Integer.MAX_VALUE, ENDLESS = MobEffectInstance.INFINITE_DURATION;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static MobEffectInstance haste(int ticks) {
        return new MobEffectInstance(MobEffects.DIG_SPEED, ticks, 1, true, true);
    }

    private static legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect old1710(int ticks) {
        return new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(3, ticks, 1, true);
    }

    private static legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect old1122(int ticks) {
        return new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(
                legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionFromResourceLocation("minecraft:haste"), ticks, 1, true, true);
    }

    @Test
    void forEverOf1710IsTheGamesOwn() {
        assertEquals(ENDLESS, old1710(MAX).mcc$modern().getDuration());
        assertEquals(999999, old1710(999999).mcc$modern().getDuration());
        assertEquals(600, old1710(600).mcc$modern().getDuration());
        assertFalse(old1710(-1).mcc$modern().isInfiniteDuration(), "over at once, not endless");
    }

    @Test
    void forEverOf1122IsTheGamesOwn() {
        assertEquals(ENDLESS, old1122(MAX).mcc$toModern().getDuration());
        assertEquals(999999, old1122(999999).mcc$toModern().getDuration());
        assertEquals(600, old1122(600).mcc$toModern().getDuration());
        assertFalse(old1122(-1).mcc$toModern().isInfiniteDuration(), "over at once, not endless");
    }

    @Test
    void mods1710ReadTheirNumber() {
        var view = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(haste(ENDLESS));
        assertEquals(MAX, view.getDuration());
        assertTrue(view.getIsPotionDurationMax());
        assertEquals(MAX, view.writeCustomPotionEffectToNBT(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound()).getInteger("Duration"));
        assertEquals(ENDLESS, view.mcc$modern().getDuration());
        assertEquals(ENDLESS, new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(view).mcc$modern().getDuration());
        assertEquals(600, legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(haste(600)).getDuration());
    }

    @Test
    void mods1122ReadTheirNumber() {
        var view = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(haste(ENDLESS));
        assertEquals(MAX, view.getDuration());
        assertTrue(view.getIsPotionDurationMax());
        assertEquals(MAX, view.writeCustomPotionEffectToNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound()).getInteger("Duration"));
        assertEquals(ENDLESS, view.mcc$toModern().getDuration());
        assertEquals(ENDLESS, new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(view).mcc$toModern().getDuration());
        assertEquals(600, legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(haste(600)).getDuration());
    }

    @Test
    void aLongOneReadsAsMaxLikeInTheOldPacketAndStillEnds() {
        var of1710 = legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(haste(32767));
        var of1122 = legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(haste(32767));
        assertTrue(of1710.getIsPotionDurationMax());
        assertTrue(of1122.getIsPotionDurationMax());
        assertEquals(32767, of1710.mcc$modern().getDuration());
        assertEquals(32767, of1122.mcc$toModern().getDuration());
        assertFalse(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(haste(32766)).getIsPotionDurationMax());
        assertFalse(legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(haste(32766)).getIsPotionDurationMax());
    }

    @Test
    void givenAgainOverAShorterOneItIsEndless() {
        var of1710 = old1710(600);
        of1710.combine(legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect.mcc$wrap(haste(ENDLESS)));
        assertEquals(ENDLESS, of1710.mcc$modern().getDuration());
        var of1122 = old1122(600);
        of1122.combine(legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect.mcc$fromModern(haste(ENDLESS)));
        assertEquals(ENDLESS, of1122.mcc$toModern().getDuration());
    }

    /** An object of the mod's own class lives on the entity and counts itself. */
    @Test
    void aModsOwnClassStaysEndlessWhileItCounts() {
        var of1710 = new legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect(3, MAX, 1, true) {};
        var of1122 = new legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect(
                legacyconnector.v1_12_2.net.minecraft.potion.Potion.getPotionFromResourceLocation("minecraft:haste"), MAX, 1, true, true) {};
        for (MobEffectInstance on : new MobEffectInstance[] {of1710.mcc$modern(), of1122.mcc$toModern()}) {
            assertEquals(ENDLESS, on.getDuration());
            for (int i = 0; i < 3; i++) assertTrue(on.tick(null, () -> {}));
            assertEquals(ENDLESS, on.getDuration());
        }
        assertEquals(MAX - 3, of1710.getDuration());
        assertEquals(MAX - 3, of1122.getDuration());
    }

    @Test
    void onlyModsOlderThanTheGamesOwnEndlessEffectsCountDown() {
        for (String old : new String[] {"1.13.2", "1.14.4", "1.16.5", "1.18.2", "1.19.2"}) assertTrue(EndlessEffects.before1194(old), old);
        for (String other : new String[] {"", "1.19.4", "1.20.1", "1.12.2"}) assertFalse(EndlessEffects.before1194(other), other);
    }
}
