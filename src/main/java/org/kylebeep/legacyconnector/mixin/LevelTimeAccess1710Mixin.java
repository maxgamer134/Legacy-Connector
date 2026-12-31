package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.LevelTimeAccess;
import org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionTime1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A 1.7.10 or 1.12.2 dimension's sun angle and moon phase come from its provider and its world's time, as 1.7.10's did (DimensionTime1710). */
@Mixin(LevelTimeAccess.class)
public interface LevelTimeAccess1710Mixin {
    @Inject(method = "getTimeOfDay", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$providerTime(float partialTick, CallbackInfoReturnable<Float> callback) {
        float current = callback.getReturnValue();
        float time = DimensionTime1710.timeOfDay((LevelTimeAccess) this, partialTick, current);
        time = org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122.timeOfDay((LevelTimeAccess) this, partialTick, time);
        if (Float.floatToIntBits(time) != Float.floatToIntBits(current)) callback.setReturnValue(time);
    }

    @Inject(method = "getMoonPhase", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$providerMoon(CallbackInfoReturnable<Integer> callback) {
        int current = callback.getReturnValueI();
        int phase = DimensionTime1710.moonPhase((LevelTimeAccess) this, current);
        phase = org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122.moonPhase((LevelTimeAccess) this, phase);
        if (phase != current) callback.setReturnValue(phase);
    }

    @Inject(method = "getMoonBrightness", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$changedMoon(CallbackInfoReturnable<Float> callback) {
        float current = callback.getReturnValueF();
        float brightness = org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122.moonBrightness((LevelTimeAccess) this, current);
        if (brightness != current) callback.setReturnValue(brightness);
    }
}
