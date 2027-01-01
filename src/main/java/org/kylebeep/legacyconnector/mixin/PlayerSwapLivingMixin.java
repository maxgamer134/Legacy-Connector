package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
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
 * Class swap of a legacy coremod (see {@code PlayerSwapRuntime}): {@code LivingEntity}: leaving the vehicle ({@code stopRiding}), knock back, inside a wall.
 * Each handler asks first whether the player's legacy class overrides the method ({@code ClassSwaps.ACTIVE} is false in a pack without such a coremod: one boolean
 * read) and then runs the override in place of the game's method; the override's own {@code super} call reaches the game's code again.
 */
@CoremodHook
@Mixin(net.minecraft.world.entity.LivingEntity.class)
public abstract class PlayerSwapLivingMixin {
    @Inject(method = "stopRiding", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapStopRiding(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.DISMOUNT)
                && PlayerSwapRuntime.call(this, SwapSlot.DISMOUNT, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "knockback", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapKnockback(double strength, double x, double z, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.KNOCKBACK)
                && PlayerSwapRuntime.call(this, SwapSlot.KNOCKBACK, strength, x, z) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapIsInWall(CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.IN_WALL)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.IN_WALL, null, null, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @Inject(method = "getBedOrientation", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapGetBedOrientation(CallbackInfoReturnable<net.minecraft.core.Direction> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.BED_ORIENTATION)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.BED_ORIENTATION, null, null, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((net.minecraft.core.Direction) result);
    }

    @Inject(method = "travel", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapTravel(net.minecraft.world.phys.Vec3 input, CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.TRAVEL)
                && PlayerSwapRuntime.call(this, SwapSlot.TRAVEL, input, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapServerAiStep(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.ACTION_STATE)
                && PlayerSwapRuntime.call(this, SwapSlot.ACTION_STATE, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "jumpFromGround", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapJump(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.JUMP)
                && PlayerSwapRuntime.call(this, SwapSlot.JUMP, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "tickEffects", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapTickEffects(CallbackInfo ci) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.EFFECTS)
                && PlayerSwapRuntime.call(this, SwapSlot.EFFECTS, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) ci.cancel();
    }

    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$swapOnClimbable(CallbackInfoReturnable<Boolean> cir) {
        if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.LADDER)) return;
        Object result = PlayerSwapRuntime.call(this, SwapSlot.LADDER, null, null, null);
        if (result != PlayerSwapRuntime.NOT_HANDLED) cir.setReturnValue((Boolean) result);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;aiStep()V"), require = 0)
    private void legacyconnector$swapLivingUpdate(net.minecraft.world.entity.LivingEntity entity, Operation<Void> original) {
        // the one call of aiStep from tick: entities other than players (a player's own handler sits at Player.aiStep)
        if (ClassSwaps.NON_PLAYER && PlayerSwapRuntime.wants(entity, SwapSlot.LIVING_UPDATE)
                && PlayerSwapRuntime.call(entity, SwapSlot.LIVING_UPDATE, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) return;
        original.call(entity);
    }
}
