package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122;
import org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionTime1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A server level whose legacy world info a mod replaced (LOTR's own clock) answers that clock as its day time, which the server also
 * sends to the players in it, as 1.7.10 sent each world's {@code getWorldTime()} (DimensionTime1710). So does one whose provider keeps the time itself, in
 * 1.7.10 and 1.12.2 (Mystcraft's ages).
 */
@Mixin(Level.class)
public abstract class LevelDayTime1710Mixin {
    @Inject(method = "getDayTime", at = @At("RETURN"), cancellable = true)
    private void legacyconnector$modClock(CallbackInfoReturnable<Long> callback) {
        long current = callback.getReturnValueJ();
        Level self = (Level) (Object) this;
        long time = DimensionTime1122.dayTime(self, DimensionTime1710.dayTime(self, current));
        if (time != current) callback.setReturnValue(time);
    }
}
