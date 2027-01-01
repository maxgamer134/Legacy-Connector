package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import org.kylebeep.legacyconnector.v1_6_4.bridge.OldClock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts the ticks in which the day stands still, for the clock of mods from before {@code doDaylightCycle} ({@link OldClock}). */
@Mixin(ServerLevel.class)
abstract class ServerLevelOldClockMixin {
    @Inject(method = "tickTime", at = @At("RETURN"))
    private void legacyconnector$oldClock(CallbackInfo ci) {
        OldClock.serverTick((ServerLevel) (Object) this);
    }
}
