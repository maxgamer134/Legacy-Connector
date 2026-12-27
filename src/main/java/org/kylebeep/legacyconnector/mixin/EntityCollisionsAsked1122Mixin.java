package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CollisionBoxes1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A mod may replace how an entity's movement is stopped and gather the block shapes itself, without {@code Entity.collectColliders}, where a 1.12.2 mod's
 * {@code GetCollisionBoxesEvent} is posted ({@link EntityCollisionBoxes1122Mixin}). When a handler listens and was not asked on the way, the movement is done
 * the game's way. Around the two places every way goes through: the call in {@code collide} and {@code collideBoundingBox}. Ranks above a mod's overwrite.
 */
@Mixin(value = Entity.class, priority = 1200)
public abstract class EntityCollisionsAsked1122Mixin {
    @Shadow
    private static List<VoxelShape> collectColliders(Entity entity, Level level, List<VoxelShape> collisions, AABB area) {
        throw new AssertionError();
    }

    @Shadow
    private static Vec3 collideWithShapes(Vec3 movement, AABB box, List<VoxelShape> shapes) {
        throw new AssertionError();
    }

    /** The list given here may be one that a mod fills later, so the solid entities are asked for again. */
    @WrapOperation(method = "collide", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;collideBoundingBox(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/level/Level;Ljava/util/List;)Lnet/minecraft/world/phys/Vec3;"),
            require = 0)
    private Vec3 legacyconnector$askedMovement(Entity entity, Vec3 movement, AABB box, Level level, List<VoxelShape> entities, Operation<Vec3> original) {
        if (!CollisionBoxes1122.asked(entity)) return original.call(entity, movement, box, level, entities);
        return CollisionBoxes1122.withHandlers(() -> original.call(entity, movement, box, level, entities), () -> {
            AABB area = box.expandTowards(movement);
            return collideWithShapes(movement, box, collectColliders(entity, level, level.getEntityCollisions(entity, area), area));
        });
    }

    @WrapMethod(method = "collideBoundingBox", require = 0)
    private static Vec3 legacyconnector$askedBox(Entity entity, Vec3 movement, AABB box, Level level, List<VoxelShape> entities, Operation<Vec3> original) {
        if (!CollisionBoxes1122.asked(entity)) return original.call(entity, movement, box, level, entities);
        return CollisionBoxes1122.withHandlers(() -> original.call(entity, movement, box, level, entities),
                () -> collideWithShapes(movement, box, collectColliders(entity, level, entities, box.expandTowards(movement))));
    }
}
