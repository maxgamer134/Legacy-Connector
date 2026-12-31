package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.llamalad7.mixinextras.sugar.ref.LocalFloatRef;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.junit.jupiter.api.Test;

/** An amount a mod left in {@code actuallyHurt}'s variable counts once, from there on; the layer's own steps and entities no old mod touches change nothing. */
class HurtAmount1201Test {
    /** What the mixin makes of every container. */
    private static final class Hit extends DamageContainer implements HurtAmount1201.Passed {
        private float passed;

        Hit(float amount) {
            super(null, amount);
            passed = amount;
        }

        @Override
        public float lc$passed() {
            return passed;
        }

        @Override
        public void lc$passed(float amount) {
            passed = amount;
        }
    }

    private static final class Variable implements LocalFloatRef {
        private float value;

        Variable(float value) {
            this.value = value;
        }

        @Override
        public float get() {
            return value;
        }

        @Override
        public void set(float value) {
            this.value = value;
        }
    }

    @Test
    void anUnchangedAmountLeavesTheContainerAlone() {
        var hit = new Hit(9);
        var amount = new Variable(9);
        hit.setNewDamage(3); // a modern mod's own change, which the variable does not show
        assertEquals(3, HurtAmount1201.before(true, hit, amount.get()));
        assertEquals(3, HurtAmount1201.next(true, hit, amount, 3));
        assertEquals(3, amount.get()); // what an old mod reads there now
        assertEquals(3, HurtAmount1201.next(true, hit, amount, 3));
        assertEquals(3, hit.getNewDamage());
    }

    @Test
    void aChangedAmountCountsOnce() {
        var hit = new Hit(8);
        var amount = new Variable(4);
        assertEquals(4, HurtAmount1201.before(true, hit, amount.get()));
        HurtAmount1201.put(true, hit, amount, 6); // the hurt event made 6 of it
        hit.setNewDamage(6);
        assertEquals(6, HurtAmount1201.next(true, hit, amount, 6));
        amount.set(5);
        assertEquals(5, HurtAmount1201.next(true, hit, amount, 6));
        assertEquals(5, hit.getNewDamage());
        hit.setReduction(DamageContainer.Reduction.ARMOR, 2);
        HurtAmount1201.put(true, hit, amount, 3);
        assertEquals(3, HurtAmount1201.next(true, hit, amount, 3));
        assertEquals(3, hit.getNewDamage());
    }

    @Test
    void aHitInsideTheHurtTimePassesOnWhatIsAboveTheLast() {
        var hit = new Hit(9);
        HurtAmount1201.given(hit, 7.3F);
        hit.setNewDamage(7.3F);
        HurtAmount1201.aboveLastHit(hit, 3.1F);
        hit.setReduction(DamageContainer.Reduction.INVULNERABILITY, 3.1F);
        assertEquals(hit.getNewDamage(), hit.lc$passed()); // to the bit
        assertEquals(hit.getNewDamage(), HurtAmount1201.before(true, hit, 7.3F - 3.1F));
        assertEquals(1, HurtAmount1201.before(true, hit, 1));
    }

    @Test
    void anotherCallAfterTheHitIsAHitOfItsOwn() {
        var hit = new Hit(4);
        hit.setReduction(DamageContainer.Reduction.ABSORPTION, 4);
        HurtAmount1201.done(hit);
        assertEquals(4, HurtAmount1201.before(true, hit, 4));
        assertEquals(0, HurtAmount1201.before(false, hit, 4));
    }

    @Test
    void entitiesNoOldModTouchesKeepNeoForgesRule() {
        var hit = new Hit(8);
        var amount = new Variable(2);
        assertEquals(8, HurtAmount1201.before(false, hit, amount.get()));
        assertEquals(8, HurtAmount1201.next(false, hit, amount, 8));
        HurtAmount1201.put(false, hit, amount, 5);
        assertEquals(2, amount.get());
        assertEquals(8, hit.getNewDamage());
        assertFalse(HurtAmount1201.touched(net.minecraft.world.entity.monster.Zombie.class));
        assertEquals(8, HurtAmount1201.before(true, new DamageContainer(null, 8), 2)); // a container the mixin is not in
    }
}
