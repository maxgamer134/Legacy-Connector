package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import org.kylebeep.legacyconnector.core.ModBaseValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Whether an old mod set the base value last ({@link ModBaseValues}). */
@Mixin(AttributeInstance.class)
public abstract class AttributeInstanceModBaseMixin implements ModBaseValues.Mark {
    @Unique
    private Double legacyconnector$beforeOldMod;

    @Override
    public Double legacyconnector$beforeOldMod() {
        return legacyconnector$beforeOldMod;
    }

    @Override
    public void legacyconnector$beforeOldMod(Double base) {
        legacyconnector$beforeOldMod = base;
    }

    @Inject(method = "setBaseValue", at = @At("HEAD"))
    private void legacyconnector$setBySomebody(double value, CallbackInfo ci) {
        legacyconnector$beforeOldMod = null;
    }

    @Inject(method = "replaceFrom", at = @At("TAIL"))
    private void legacyconnector$replaced(AttributeInstance other, CallbackInfo ci) {
        legacyconnector$beforeOldMod = ((ModBaseValues.Mark) other).legacyconnector$beforeOldMod();
    }
}
