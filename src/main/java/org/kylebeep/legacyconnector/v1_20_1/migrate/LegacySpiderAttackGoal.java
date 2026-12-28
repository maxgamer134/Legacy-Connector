package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.spider.Spider;

/**
 * Stands in for 1.20.1's {@code Spider.SpiderAttackGoal}, the melee goal mods' spiders extend: on {@link LegacyMeleeAttackGoal}, so that a mod's
 * {@code getAttackReachSqr} and {@code checkAndPerformAttack(target, distanceSqr)} are still asked. The rest is the vanilla goal: not while ridden, and
 * a target may be forgotten in the light.
 */
public class LegacySpiderAttackGoal extends LegacyMeleeAttackGoal {
    public LegacySpiderAttackGoal(Spider spider) {
        super(spider, 1.0, true);
    }

    @Override
    public boolean canUse() {
        return super.canUse() && !this.mob.isVehicle();
    }

    @Override
    public boolean canContinueToUse() {
        if (this.mob.getLightLevelDependentMagicValue() >= 0.5F && this.mob.getRandom().nextInt(100) == 0) {
            this.mob.setTarget(null);
            return false;
        }
        return super.canContinueToUse();
    }

    /** 1.20.1's spider reach: wider than the usual one by a fixed amount. */
    @Override
    protected double getAttackReachSqr(LivingEntity target) {
        return 4.0F + target.getBbWidth();
    }
}
