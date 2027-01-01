package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Entities1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.16.5 the client's level called {@code entity.remove()} for an entity the server took away, where mods end their sounds and lists. 1.21.1 only marks it as
 * removed; an entity whose class has the old method is removed through it.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelOldRemove1165Mixin {
    @WrapOperation(method = "removeEntity", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;setRemoved(Lnet/minecraft/world/entity/Entity$RemovalReason;)V"))
    private void legacyconnector$oldRemove(Entity entity, Entity.RemovalReason reason, Operation<Void> original) {
        if (!Entities1165.removedByClient(entity, reason)) original.call(entity, reason);
    }
}
