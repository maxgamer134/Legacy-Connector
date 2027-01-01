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
 * Class swap of a legacy coremod (see {@code PlayerSwapRuntime}): {@code ServerPlayer}, the outermost entry of the server player for the methods it declares itself.
 * Each handler asks first whether the player's legacy class overrides the method ({@code ClassSwaps.ACTIVE} is false in a pack without such a coremod: one boolean
 * read) and then runs the override in place of the game's method; the override's own {@code super} call reaches the game's code again.
 */
@CoremodHook
@Mixin(net.minecraft.server.level.ServerPlayer.class)
public abstract class PlayerSwapServerMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapTick(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.TICK)
                && PlayerSwapRuntime.call(this, SwapSlot.TICK, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    /** The server player's movement statistics and their exhaustion ({@code EntityPlayerMP.addMovementStat}; only the server player has the method). */
    @Inject(method = "checkMovementStatistics", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapMovementStat(double dx, double dy, double dz, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.MOVEMENT_STAT)
                && PlayerSwapRuntime.call(this, SwapSlot.MOVEMENT_STAT, dx, dy, dz) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    /** Above the movement statistics {@code ServerPlayer.travel} counts after it. */
    @Inject(method = "travel", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapTravel(net.minecraft.world.phys.Vec3 input, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.TRAVEL)
                && PlayerSwapRuntime.call(this, SwapSlot.TRAVEL, input, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "rideTick", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapRideTick(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.RIDE)
                && PlayerSwapRuntime.call(this, SwapSlot.RIDE, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "stopRiding", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapStopRiding(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.DISMOUNT)
                && PlayerSwapRuntime.call(this, SwapSlot.DISMOUNT, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapHurt(net.minecraft.world.damagesource.DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.HURT)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.HURT, source, amount, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @Inject(method = "stopSleepInBed", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapStopSleepInBed(boolean wakeImmediately, boolean updateLevelForSleepingPlayers, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.WAKE)
                && PlayerSwapRuntime.call(this, SwapSlot.WAKE, wakeImmediately, updateLevelForSleepingPlayers, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "isSpectator", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapIsSpectator(CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.SPECTATOR)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.SPECTATOR, null, null, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @Inject(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapStartRiding(net.minecraft.world.entity.Entity vehicle, boolean force, CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.MOUNT)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.MOUNT, vehicle, force, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @Inject(method = "restoreFrom", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapRestoreFrom(net.minecraft.server.level.ServerPlayer old, boolean keepEverything, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.CLONE)
                && PlayerSwapRuntime.call(this, SwapSlot.CLONE, old, keepEverything, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }
}
