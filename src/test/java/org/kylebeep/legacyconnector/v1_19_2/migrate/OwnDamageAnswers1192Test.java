package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.tags.DamageTypeTags;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's damage source that answers an old question with a method of its own: the game's damage code asks by tag and gets that answer. */
class OwnDamageAnswers1192Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    static class Infection extends LegacyDamageSource1192 {
        boolean stopped;

        Infection() {
            super("own_answers_infection");
        }

        @Override public boolean isBypassArmor() { return !stopped; }

        @Override public boolean isBypassInvul() { return true; }

        @Override public boolean isFire() { return super.isFire(); }
    }

    /** Another source inside: what that one is, this one is. */
    static class Wrapper extends LegacyDamageSource1192 {
        final LegacyDamageSource1192 inner;

        Wrapper(LegacyDamageSource1192 inner) {
            super("own_answers_wrapper");
            this.inner = inner;
        }

        @Override public boolean isMagic() { return inner.isMagic(); }

        @Override public boolean isBypassMagic() { return inner.isBypassMagic(); }
    }

    @Test
    void theSourcesOwnAnswerReachesTheTags() {
        Infection s = new Infection();
        assertTrue(s.is(DamageTypeTags.BYPASSES_ARMOR), "armour");
        assertTrue(s.is(DamageTypeTags.BYPASSES_SHIELD), "shield");
        assertTrue(s.is(DamageTypeTags.BYPASSES_INVULNERABILITY), "invulnerability");
        assertTrue(Damage1192.isBypassArmor(s), "asked as the old game's method");
        s.bypassArmor();
        s.stopped = true;
        assertFalse(s.is(DamageTypeTags.BYPASSES_ARMOR), "its own no counts more than the flag");
        assertFalse(s.is(DamageTypeTags.BYPASSES_SHIELD));
    }

    @Test
    void superIsTheFlagAndNotTheAnswerAgain() {
        Infection s = new Infection();
        assertFalse(s.is(DamageTypeTags.IS_FIRE));
        s.setIsFire();
        assertTrue(s.is(DamageTypeTags.IS_FIRE));
    }

    @Test
    void aWrapperIsWhatItsInnerSourceIs() {
        LegacyDamageSource1192 inner = new LegacyDamageSource1192("own_answers_inner");
        Wrapper s = new Wrapper(inner);
        assertFalse(s.is(DamageTypeTags.WITCH_RESISTANT_TO));
        inner.setMagic();
        inner.bypassMagic();
        assertTrue(s.is(DamageTypeTags.WITCH_RESISTANT_TO));
        assertTrue(s.is(DamageTypeTags.AVOIDS_GUARDIAN_THORNS));
        assertTrue(s.is(DamageTypeTags.BYPASSES_EFFECTS));
        assertTrue(s.is(DamageTypeTags.BYPASSES_RESISTANCE));
    }

    @Test
    void aSourceWithoutMethodsOfItsOwnKeepsItsFlags() {
        LegacyDamageSource1192 s = new LegacyDamageSource1192("own_answers_plain");
        for (var tag : java.util.List.of(DamageTypeTags.BYPASSES_ARMOR, DamageTypeTags.BYPASSES_SHIELD, DamageTypeTags.IS_PROJECTILE, DamageTypeTags.IS_EXPLOSION,
                DamageTypeTags.IS_FALL, DamageTypeTags.DAMAGES_HELMET, DamageTypeTags.NO_ANGER, DamageTypeTags.BYPASSES_ENCHANTMENTS)) assertFalse(s.is(tag), tag.toString());
        s.bypassArmor();
        s.setProjectile();
        assertTrue(s.is(DamageTypeTags.BYPASSES_ARMOR));
        assertTrue(s.is(DamageTypeTags.BYPASSES_SHIELD));
        assertTrue(s.is(DamageTypeTags.IS_PROJECTILE));
        assertFalse(s.is(DamageTypeTags.IS_EXPLOSION));
    }
}
