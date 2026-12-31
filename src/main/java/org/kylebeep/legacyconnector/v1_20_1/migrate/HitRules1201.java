package org.kylebeep.legacyconnector.v1_20_1.migrate;

import javax.annotation.Nullable;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.DragonFireball;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/** What a legacy mod's fireballs and mobs inherited for a hit up to 1.20.1, and 1.21.1 decides otherwise: hitting a fireball back, and how far a mob reaches. */
public final class HitRules1201 {
    private HitRules1201() {}

    private static boolean old(Entity entity) {
        return DamageRules1201.inPlace(LegacyCallers.writtenFor(entity.getClass()));
    }

    /** Whether a click finds the projectile: {@code AbstractHurtingProjectile.isPickable()} was true but for three classes; 1.21.1 asks a type tag. */
    public static boolean pickable(Entity projectile) {
        return hittable(projectile) && old(projectile);
    }

    static boolean hittable(Entity projectile) {
        return projectile instanceof AbstractHurtingProjectile && !(projectile instanceof SmallFireball || projectile instanceof DragonFireball
                || projectile instanceof WitherSkull);
    }

    /** {@code AbstractHurtingProjectile.hurt} of a legacy mod's projectile: whoever hits it sends it where they look and owns it. Null: not a legacy mod's. */
    @Nullable
    public static Boolean hitBack(AbstractHurtingProjectile projectile, DamageSource source) {
        return old(projectile) ? turned(projectile, source) : null;
    }

    static boolean turned(AbstractHurtingProjectile projectile, DamageSource source) {
        if (projectile.isInvulnerableTo(source)) return false;
        projectile.hurtMarked = true;
        Entity attacker = source.getEntity();
        if (attacker == null) return false;
        if (!projectile.level().isClientSide) { // the client follows the server, also for a mod up to 1.16.5, whose game moved it on both sides
            Vec3 look = attacker.getLookAngle();
            Round10Compat.setXPower(projectile, look.x * 0.1);
            Round10Compat.setYPower(projectile, look.y * 0.1);
            Round10Compat.setZPower(projectile, look.z * 0.1);
            projectile.setDeltaMovement(look);
            projectile.setOwner(attacker);
        }
        return true;
    }

    /**
     * {@code Mob.isWithinMeleeAttackRange} of a legacy mod's mob: the distance of the two places against twice the mob's width; 1.21.1 lets the mob's box, 0.83
     * wider, touch the target's, which is less for a wide mob and more for a slim one. Slimes had a distance of their own by size. Null: not a legacy mod's.
     */
    @Nullable
    public static Boolean withinReach(Mob mob, LivingEntity target) {
        String version = LegacyCallers.writtenFor(mob.getClass());
        return DamageRules1201.inPlace(version) ? reaches(mob, target, version.startsWith("1.20")) : null;
    }

    private static double camelDistance(Mob mob, LivingEntity target, double distance) {
        return target.getVehicle() instanceof Camel ? Math.max(distance, mob.distanceToSqr(target.position().add(0.0, 0.5, 0.0))) : distance;
    }

    static boolean reaches(Mob mob, LivingEntity target, boolean camels) {
        double distance = mob.distanceToSqr(target.position());
        // up to 1.20.1 both numbers came from the mob, and a mod's own could set them
        Double ownReach = OldAnswers1201.reach(mob, target);
        Double ownDistance = OldAnswers1201.distance(mob, target);
        if (ownDistance != null) distance = ownDistance;
        if (ownReach != null) return (ownDistance != null ? distance : camels ? camelDistance(mob, target, distance) : distance) <= ownReach;
        if (mob instanceof Slime slime) {
            double reach = 0.6 * slime.getSize();
            return distance < reach * reach;
        }
        // 1.20.1: a camel holds its rider out of reach (RiderShieldingMount)
        if (camels && ownDistance == null) distance = camelDistance(mob, target, distance);
        if (mob instanceof Axolotl) return distance <= 1.5 + target.getBbWidth() * 2.0;
        return distance <= org.kylebeep.legacyconnector.v1_18_2.migrate.WorldMembers1182.meleeAttackRangeSqr(mob, target);
    }
}
