package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.OwnBoxShape;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CollisionBoxes1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The server's check of a player's (or a ridden entity's) move asked {@code World.getCollisionBoxes} in 1.12.2, so mods' handlers of
 * {@code GetCollisionBoxesEvent} had their say there too; without it a player stepping through a wall a mod opened is put back.
 * A player on a mod's slope is within the bounds of its box and not in the slope ({@link OwnBoxShape}), so that is no reason to put it back either. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerMoveCollisions1122Mixin {
    @WrapOperation(method = "isPlayerCollidingWithAnythingNew", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelReader;getCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/lang/Iterable;"),
            require = 0)
    private Iterable<VoxelShape> legacyconnector$newCollisions1122(LevelReader level, Entity entity, AABB box, Operation<Iterable<VoxelShape>> original) {
        return OwnBoxShape.touching(CollisionBoxes1122.collisions(entity, box, () -> original.call(level, entity, box)), box);
    }

    @WrapOperation(method = {"handleMovePlayer", "handleMoveVehicle"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;noCollision(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Z"),
            require = 0)
    private boolean legacyconnector$noCollision1122(ServerLevel level, Entity entity, AABB box, Operation<Boolean> original) {
        return OwnBoxShape.room(entity, box, CollisionBoxes1122.noCollision(entity, box, () -> original.call(level, entity, box)),
                () -> CollisionBoxes1122.collisions(entity, box, () -> level.getCollisions(entity, box)));
    }
}
