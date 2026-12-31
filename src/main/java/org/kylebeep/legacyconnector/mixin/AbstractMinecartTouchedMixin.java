package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import org.kylebeep.legacyconnector.core.CartCollisions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge up to 1.12.2 posted {@code MinecartCollisionEvent} first thing in every cart's collision, before the collision handler. */
@Mixin(AbstractMinecart.class)
public abstract class AbstractMinecartTouchedMixin {
    @Inject(method = "push(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void legacyconnector$touched(Entity other, CallbackInfo ci) {
        CartCollisions.touched((AbstractMinecart) (Object) this, other);
    }
}
