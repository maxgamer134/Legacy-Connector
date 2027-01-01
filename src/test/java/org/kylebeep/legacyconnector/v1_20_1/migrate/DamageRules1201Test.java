package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.Holder;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyDamageSource1192;

/** The rules of a hit that 1.21.1 reads from tags a mod up to 1.20.1 cannot have filled. */
class DamageRules1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A mob without a world that says what the rules ask. */
    static class Mob extends Zombie {
        LivingEntity hurtBy;
        boolean cold, burning;

        Mob() {
            super((net.minecraft.world.level.Level) null);
        }

        @Override public LivingEntity getLastHurtByMob() { return hurtBy; }
        @Override public boolean isFreezing() { return cold; }
        @Override public boolean isOnFire() { return burning; }
    }

    private static DamageSource modern(String id, net.minecraft.world.entity.Entity direct, net.minecraft.world.entity.Entity attacker) {
        return new DamageSource(Holder.direct(new DamageType(id, 0.1F)), direct, attacker);
    }

    @Test
    void damageWithoutAnAttackerDoesNotPush() throws Exception {
        LegacyDamageSource1192 bleeding = new LegacyDamageSource1192("bleeding");
        assertTrue(bleeding.is(DamageTypeTags.NO_KNOCKBACK));
        assertTrue(DamageRules1201.rule(modern("radiation", null, null), DamageTypeTags.NO_KNOCKBACK, false));
        Mob mob = Allocated.of(Mob.class);
        assertFalse(DamageRules1201.rule(modern("claw", mob, mob), DamageTypeTags.NO_KNOCKBACK, false));
        assertTrue(DamageRules1201.rule(modern("claw", mob, mob), DamageTypeTags.NO_KNOCKBACK, true));
    }

    @Test
    void theGamesDamageKeepsItsTags() {
        DamageSource fall = modern("fall", null, null);
        assertFalse(DamageRules1201.is(fall, DamageTypeTags.NO_KNOCKBACK, false));
        assertTrue(DamageRules1201.is(fall, DamageTypeTags.NO_KNOCKBACK, true));
        assertFalse(DamageRules1201.is(new LegacyDamageSource1192("bleeding"), DamageTypeTags.BYPASSES_COOLDOWN, false));
    }

    @Test
    void thePushComesFromTheAttacker() throws Exception {
        Mob attacker = Allocated.of(Mob.class), victim = Allocated.of(Mob.class);
        Allocated.set(attacker, net.minecraft.world.entity.Entity.class, "position", new Vec3(3, 0, 5));
        Allocated.set(victim, net.minecraft.world.entity.Entity.class, "position", new Vec3(1, 0, 1));
        DamageSource hit = new LegacyDamageSource1192("claw") {
            @Override public net.minecraft.world.entity.Entity getEntity() { return attacker; }
        };
        assertArrayEquals(new double[] {2, 4}, DamageRules1201.pushedFrom(victim, hit));
        assertNull(DamageRules1201.pushedFrom(victim, modern("claw", attacker, attacker))); // not a legacy mod's
        assertNull(DamageRules1201.pushedFrom(victim, new LegacyDamageSource1192("bleeding")));
    }

    @Test
    void aParryingItemBlocksByItsAnimationUpTo1192() {
        var shield = net.minecraft.world.item.Items.SHIELD.getDefaultInstance();
        assertTrue(DamageRules1201.blocksByAnimation(shield, "1.16.5"));
        assertTrue(DamageRules1201.blocksByAnimation(shield, "1.19.2"));
        assertFalse(DamageRules1201.blocksByAnimation(shield, "1.20.1"));
        assertFalse(DamageRules1201.blocksByAnimation(shield, ""));
        assertFalse(DamageRules1201.blocksByAnimation(net.minecraft.world.item.Items.BOW.getDefaultInstance(), "1.16.5"));
    }

    @Test
    void armourStandsKnowThePlayerByNameAndAnArrow() throws Exception {
        assertTrue(DamageRules1201.rule(modern("player", null, null), DamageTypeTags.CAN_BREAK_ARMOR_STAND, false));
        assertFalse(DamageRules1201.rule(modern("claw", null, null), DamageTypeTags.CAN_BREAK_ARMOR_STAND, false));
        assertTrue(DamageRules1201.rule(modern("bolt", Allocated.of(Arrow.class), null), DamageTypeTags.ALWAYS_KILLS_ARMOR_STANDS, false));
        assertFalse(DamageRules1201.rule(modern("bolt", null, null), DamageTypeTags.ALWAYS_KILLS_ARMOR_STANDS, false));
    }

    @Test
    void aModsMobFleesAsOnItsVersion() throws Exception {
        Mob mob = Allocated.of(Mob.class);
        assertEquals(false, DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, "1.20.1"));
        mob.burning = true;
        assertEquals(true, DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, "1.16.5"));
        mob.burning = false;
        mob.cold = true;
        assertEquals(false, DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, "1.16.5"));
        assertEquals(true, DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, "1.18.2"));
        mob.cold = false;
        mob.hurtBy = mob;
        assertEquals(true, DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, "1.20.1"));
        assertEquals(false, DamageRules1201.panics(mob, DamageTypeTags.PANIC_ENVIRONMENTAL_CAUSES, "1.20.1"));
        assertNull(DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, ""));
        assertNull(DamageRules1201.panics(mob, DamageTypeTags.PANIC_CAUSES, "1.12.2"));
        assertNull(DamageRules1201.panics(mob, DamageTypeTags.IS_FIRE, "1.20.1"));
    }

    /** Fire, blast and projectile protection test the tag of the damage's type; a mod's damage had flags. */
    @Test
    void aDamagePredicateAsksTheModsFlags() {
        var fire = net.minecraft.advancements.critereon.TagPredicate.is(DamageTypeTags.IS_FIRE);
        var noFire = net.minecraft.advancements.critereon.TagPredicate.isNot(DamageTypeTags.IS_FIRE);
        var burning = new LegacyDamageSource1192("plasma").setIsFire();
        var claw = new LegacyDamageSource1192("claw");
        assertTrue(DamageRules1201.matches(fire, (DamageSource) burning, false));
        assertFalse(DamageRules1201.matches(noFire, (DamageSource) burning, true));
        assertFalse(DamageRules1201.matches(fire, claw, false));
        assertTrue(DamageRules1201.matches(net.minecraft.advancements.critereon.TagPredicate.is(DamageTypeTags.IS_EXPLOSION), (DamageSource) new LegacyDamageSource1192("boom").setExplosion(), false));
        assertTrue(DamageRules1201.matches(net.minecraft.advancements.critereon.TagPredicate.is(DamageTypeTags.IS_PROJECTILE), (DamageSource) new LegacyDamageSource1192("dart").setProjectile(), false));
        assertTrue(DamageRules1201.matches(fire, modern("lava", null, null), true), "the game's damage goes by its type");
        assertFalse(DamageRules1201.matches(fire, modern("lava", null, null), false));
    }
}
