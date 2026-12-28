package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.ZombieAttackGoal;
import net.minecraft.world.entity.monster.zombie.Zombie;

/**
 * Stands in for 1.20.1's {@code ZombieAttackGoal}, which mods' zombies extend to widen {@code getAttackReachSqr(target)} or to add to
 * {@code checkAndPerformAttack(target, distanceSqr)}: the hooks 1.20.5 dropped, as in {@link LegacyMeleeAttackGoal}.
 */
public class LegacyZombieAttackGoal extends ZombieAttackGoal {
    public LegacyZombieAttackGoal(Zombie zombie, double speedModifier, boolean followingTargetEvenIfNotSeen) {
        super(zombie, speedModifier, followingTargetEvenIfNotSeen);
    }

    @Override
    protected void checkAndPerformAttack(LivingEntity target) {
        checkAndPerformAttack(target, Math.max(mob.distanceToSqr(target), mob.distanceToSqr(target.position())));
    }

    protected void checkAndPerformAttack(LivingEntity target, double distanceSqr) {
        if (distanceSqr <= getAttackReachSqr(target) && isTimeToAttack()) {
            resetAttackCooldown();
            mob.swing(InteractionHand.MAIN_HAND);
            mob.doHurtTarget(target);
        }
    }

    protected double getAttackReachSqr(LivingEntity target) {
        return mob.getBbWidth() * 2.0F * mob.getBbWidth() * 2.0F + target.getBbWidth();
    }
}
