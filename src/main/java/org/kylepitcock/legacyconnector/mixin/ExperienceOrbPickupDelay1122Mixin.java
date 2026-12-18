package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import org.kylepitcock.legacyconnector.v1_12_2.entity.XpOrbDelay1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.12's {@code delayBeforeCanPickup} on the modern orb: counted down each tick; while above 0 a touching player does not take the orb. 0 unless a legacy mod sets it. */
@Mixin(ExperienceOrb.class)
public abstract class ExperienceOrbPickupDelay1122Mixin implements XpOrbDelay1122 {
    @Unique
    private int legacyconnector$delay;

    @Override
    public int legacyconnector$pickupDelay() {
        return legacyconnector$delay;
    }

    @Override
    public void legacyconnector$setPickupDelay(int ticks) {
        legacyconnector$delay = ticks;
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void legacyconnector$countDown(CallbackInfo ci) {
        if (legacyconnector$delay > 0) legacyconnector$delay--;
    }

    @Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$notYet(Player player, CallbackInfo ci) {
        if (legacyconnector$delay > 0) ci.cancel();
    }
}
