package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.ModsWater;
import org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A living thing moves through the water of a 1.7.10 mod and the lava of a 1.7.10 or 1.12.2 one by the old motion, in place of the game's
 * ({@link MaterialWater1710#travel}).
 */
@Mixin(LivingEntity.class)
public abstract class LivingModsWater1710Mixin {
    @Shadow
    protected abstract boolean isAffectedByFluids();

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$oldWater(Vec3 input, CallbackInfo ci) {
        if (!ModsWater.only(this) && !ModsWater.onlyLava(this)) return;
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.isControlledByLocalInstance() || !isAffectedByFluids()) return;
        // water was asked for first: what is in both moves as in water
        boolean water = self.isInWater();
        if (water ? !ModsWater.only(this) : !ModsWater.onlyLava(this) || !self.isInLava()) return;
        if (!water && self.canStandOnFluid(self.level().getFluidState(self.blockPosition()))) return; // a strider walks on it
        MaterialWater1710.travel(self, input, !water);
        self.calculateEntityAnimation(self instanceof FlyingAnimal);
        ci.cancel();
    }
}
