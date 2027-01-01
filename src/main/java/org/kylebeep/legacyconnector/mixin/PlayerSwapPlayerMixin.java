package org.kylebeep.legacyconnector.mixin;

import org.kylebeep.legacyconnector.core.swap.ClassSwaps;
import org.kylebeep.legacyconnector.core.swap.PlayerSwapRuntime;
import org.kylebeep.legacyconnector.core.swap.SwapSlot;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Class swap of a legacy coremod (see {@code PlayerSwapRuntime}): {@code Player}: tick, living update, action step, travel, jump, ride tick, hurt, waking up.
 * Each handler asks first whether the player's legacy class overrides the method ({@code ClassSwaps.ACTIVE} is false in a pack without such a coremod: one boolean
 * read) and then runs the override in place of the game's method; the override's own {@code super} call reaches the game's code again.
 */
@CoremodHook
@Mixin(net.minecraft.world.entity.player.Player.class)
public abstract class PlayerSwapPlayerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapTick(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.TICK)
                && PlayerSwapRuntime.call(this, SwapSlot.TICK, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapAiStep(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.LIVING_UPDATE)
                && PlayerSwapRuntime.call(this, SwapSlot.LIVING_UPDATE, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    // travel, the jump and the action step: LivingEntity's handlers sit below what Player adds to each (jump exhaustion and statistic, the swim lift, the arm swing),
    // which would run in the override's super call and once more after it
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapServerAiStep(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.ACTION_STATE)
                && PlayerSwapRuntime.call(this, SwapSlot.ACTION_STATE, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapTravel(net.minecraft.world.phys.Vec3 input, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.TRAVEL)
                && PlayerSwapRuntime.call(this, SwapSlot.TRAVEL, input, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapJump(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.JUMP)
                && PlayerSwapRuntime.call(this, SwapSlot.JUMP, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "rideTick", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapRideTick(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.RIDE)
                && PlayerSwapRuntime.call(this, SwapSlot.RIDE, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "getMovementEmission", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapMovementEmission(CallbackInfoReturnable<net.minecraft.world.entity.Entity.MovementEmission> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.WALKING)) return;
        // "yes" leaves the game its own conditions (flying, sneaking)
        if (Boolean.FALSE.equals(PlayerSwapRuntime.call(this, SwapSlot.WALKING, null, null, null))) cir.setReturnValue(net.minecraft.world.entity.Entity.MovementEmission.NONE);
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapHurt(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.HURT)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.HURT, source, amount, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @Inject(method = "causeFoodExhaustion", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapExhaustion(float amount, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.EXHAUSTION)
                && PlayerSwapRuntime.call(this, SwapSlot.EXHAUSTION, amount, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "getSleepTimer", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapSleepTimer(CallbackInfoReturnable<Integer> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.SLEEP_TIMER)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.SLEEP_TIMER, null, null, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Integer) result);
    }

    @Inject(method = "stopSleepInBed", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapStopSleepInBed(boolean wakeImmediately, boolean updateLevelForSleepingPlayers, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.WAKE)
                && PlayerSwapRuntime.call(this, SwapSlot.WAKE, wakeImmediately, updateLevelForSleepingPlayers, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }
}
