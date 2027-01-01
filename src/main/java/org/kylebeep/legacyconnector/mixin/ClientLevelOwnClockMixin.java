package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import org.kylebeep.legacyconnector.v1_12_2.dimension.DimensionTime1122;
import org.kylebeep.legacyconnector.v1_7_10.dimension.DimensionTime1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The time the server sent, and each tick the client counts on, also reaches a provider that keeps the time itself: both old games set it through
 * {@code World.setWorldTime}, which asked the provider. Its sun stood elsewhere than the server's otherwise.
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelOwnClockMixin {
    @Inject(method = "setDayTime", at = @At("HEAD"))
    private void legacyconnector$ownClock(long time, CallbackInfo ci) {
        ClientLevel self = (ClientLevel) (Object) this;
        long set = time < 0L ? -time : time; // below zero: the time stands still
        if (!DimensionTime1710.setTime(self, set)) DimensionTime1122.setTime(self, set);
    }
}
