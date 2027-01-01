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
    private boolean legacyconnector$ofOldMod;

    @Override
    public boolean legacyconnector$ofOldMod() {
        return legacyconnector$ofOldMod;
    }

    @Override
    public void legacyconnector$ofOldMod(boolean mark) {
        legacyconnector$ofOldMod = mark;
    }

    @Inject(method = "setBaseValue", at = @At("HEAD"))
    private void legacyconnector$setBySomebody(double value, CallbackInfo ci) {
        legacyconnector$ofOldMod = false;
    }

    @Inject(method = "replaceFrom", at = @At("TAIL"))
    private void legacyconnector$replaced(AttributeInstance other, CallbackInfo ci) {
        legacyconnector$ofOldMod = ((ModBaseValues.Mark) other).legacyconnector$ofOldMod();
    }
}
