package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import org.kylebeep.legacyconnector.core.LevelClocks;
import org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The time of a 1.7.10 or 1.12.2 dimension whose provider keeps it itself (Mystcraft's ages). 1.21.1 counts the overworld's time only, and what is set on
 * another level goes nowhere. 1.12.2 counted every world's time through its provider; in 1.7.10 such a provider counts by itself. Commands and a night
 * slept through reach the provider as they did ({@link LevelClocks}).
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelOwnClockMixin {
    /** The overworld's: it counts its time itself. */
    @Shadow
    @Final
    private boolean tickTime;

    @Inject(method = "tickTime", at = @At("HEAD"))
    private void legacyconnector$countOwnClock(CallbackInfo ci) {
        ServerLevel self = (ServerLevel) (Object) this;
        if (!this.tickTime && self.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) DimensionTime1122.count(self, 1L);
    }

    @WrapOperation(method = "tickTime", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;setDayTime(J)V"), require = 0)
    private void legacyconnector$countItself(ServerLevel self, long time, Operation<Void> original) {
        LevelClocks.tick(self, time, t -> original.call(self, t));
    }

    @Inject(method = "setDayTime", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$setOwnClock(long time, CallbackInfo ci) {
        if (LevelClocks.set((ServerLevel) (Object) this, time)) ci.cancel();
    }

    @WrapOperation(method = "tick(Ljava/util/function/BooleanSupplier;)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setDayTime(J)V"), require = 0)
    private void legacyconnector$sleptOwnClock(ServerLevel self, long morning, Operation<Void> original) {
        LevelClocks.slept(self, morning, this.tickTime, t -> original.call(self, t));
    }
}
