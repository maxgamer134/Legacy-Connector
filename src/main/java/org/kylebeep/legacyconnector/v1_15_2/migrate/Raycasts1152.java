package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.function.Predicate;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** {@code ProjectileUtil}'s ray casts of 1.14 and 1.15 along an entity's motion (1.16 has one, with a predicate; {@code forward/1.15.2/mc-calls.tsv}). */
public final class Raycasts1152 {
    private Raycasts1152() {}

    /** {@code getHitResult(entity, box, filter, blockMode, entities)}: the first block on the entity's way of this tick, or an entity in front of it. */
    public static HitResult hitResult(Entity entity, AABB box, Predicate<Entity> filter, ClipContext.Block mode, boolean entities) {
        return cast(entity, entities, mode, filter, box);
    }

    /** {@code forwardsRaycast(entity, entities, shooterToo, shooter, blockMode)}: the same, and a hit where the entity stands when it is inside something. */
    public static HitResult forwards(Entity entity, boolean entities, boolean shooterToo, Entity shooter, ClipContext.Block mode) {
        AABB box = entity.getBoundingBox();
        Vec3 motion = entity.getDeltaMovement();
        if (collides(entity, box, shooterToo ? null : shooter)) {
            return new BlockHitResult(entity.position(), Direction.getApproximateNearest(motion.x, motion.y, motion.z), entity.blockPosition(), false);
        }
        return cast(entity, entities, mode, target -> !target.isSpectator() && target.isPickable() && (shooterToo || !target.is(shooter)) && !target.noPhysics,
                box.expandTowards(motion).inflate(1.0));
    }

    /** Whether a block or a solid entity touches the box; the shooter and what it rides are left out. */
    private static boolean collides(Entity entity, AABB box, Entity shooter) {
        Level level = entity.level();
        if (!level.noBlockCollision(entity, box)) return true;
        Entity vehicle = shooter == null ? null : shooter.getVehicle();
        return !level.getEntities(entity, box, other -> other != shooter && other != vehicle && !other.isSpectator() && entity.canCollideWith(other)).isEmpty();
    }

    private static HitResult cast(Entity entity, boolean entities, ClipContext.Block mode, Predicate<Entity> filter, AABB box) {
        Vec3 from = entity.position();
        Vec3 to = from.add(entity.getDeltaMovement());
        HitResult hit = entity.level().clip(new ClipContext(from, to, mode, ClipContext.Fluid.NONE, entity));
        if (!entities) return hit;
        if (hit.getType() != HitResult.Type.MISS) to = hit.getLocation();
        HitResult target = ProjectileUtil.getEntityHitResult(entity.level(), entity, from, to, box, filter);
        return target != null ? target : hit;
    }
}
