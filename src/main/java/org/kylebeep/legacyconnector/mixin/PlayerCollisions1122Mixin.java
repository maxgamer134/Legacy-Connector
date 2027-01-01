package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.kylebeep.legacyconnector.core.OwnBoxShape;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CollisionBoxes1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A sneaking player at an edge stands on boxes a 1.12.2 handler of {@code GetCollisionBoxesEvent} adds, as in its {@code Entity.move}. */
@Mixin(Player.class)
public abstract class PlayerCollisions1122Mixin {
    @WrapOperation(method = "canFallAtLeast", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"), require = 0)
    private boolean legacyconnector$edge1122(Level level, Entity entity, AABB box, Operation<Boolean> original) {
        return CollisionBoxes1122.noCollision(entity, box, () -> original.call(level, entity, box));
    }

    /** 1.12.2 kept a player's size where another one did not fit; the modern game makes the player crawl, so a wall that is open has to be open here,
     * and a mod's slope is no wall for the player on it. */
    @WrapOperation(method = "canPlayerFitWithinBlocksAndEntitiesWhen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"), require = 0)
    private boolean legacyconnector$pose1122(Level level, Entity entity, AABB box, Operation<Boolean> original) {
        return OwnBoxShape.room(entity, box, original.call(level, entity, box) || CollisionBoxes1122.noCollision(entity, box, () -> false),
                () -> CollisionBoxes1122.collisions(entity, box, () -> level.getCollisions(entity, box)));
    }
}
