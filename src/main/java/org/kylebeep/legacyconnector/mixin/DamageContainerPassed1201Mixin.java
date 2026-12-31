package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HurtAmount1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A hit knows the amount {@code actuallyHurt} is called with while no mod has changed it ({@link HurtAmount1201}). */
@Mixin(DamageContainer.class)
public abstract class DamageContainerPassed1201Mixin implements HurtAmount1201.Passed {
    @Unique private float legacyconnector$passed;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void legacyconnector$made(DamageSource source, float amount, CallbackInfo ci) {
        legacyconnector$passed = amount;
    }

    @Override
    public float lc$passed() {
        return legacyconnector$passed;
    }

    @Override
    public void lc$passed(float amount) {
        legacyconnector$passed = amount;
    }
}
