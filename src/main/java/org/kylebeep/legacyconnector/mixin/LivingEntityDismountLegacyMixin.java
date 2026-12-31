package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.core.Dismounts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A 1.7.10 or 1.12.2 mod's living class that says itself where it stands after leaving a vehicle ({@code dismountEntity}); see {@link Dismounts}. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDismountLegacyMixin {
    @Inject(method = "dismountVehicle", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$dismountEntity(Entity vehicle, CallbackInfo ci) {
        if (Dismounts.answered((LivingEntity) (Object) this, vehicle)) ci.cancel();
    }
}
