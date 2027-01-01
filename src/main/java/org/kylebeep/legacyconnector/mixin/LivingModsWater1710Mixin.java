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

/** A living thing moves through the water of a 1.7.10 mod by the old motion, in place of the game's for water ({@link MaterialWater1710#travel}). */
@Mixin(LivingEntity.class)
public abstract class LivingModsWater1710Mixin {
    @Shadow
    protected abstract boolean isAffectedByFluids();

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$oldWater(Vec3 input, CallbackInfo ci) {
        if (!ModsWater.only(this)) return;
        LivingEntity self = (LivingEntity) (Object) this;
        if (!self.isControlledByLocalInstance() || !self.isInWater() || !isAffectedByFluids()) return;
        MaterialWater1710.travel(self, input);
        self.calculateEntityAnimation(self instanceof FlyingAnimal);
        ci.cancel();
    }
}
