package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import org.joml.Quaternionf;
import org.kylebeep.legacyconnector.core.client.OldCameraFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Where the camera's rotation and old code's picture of it are brought together ({@link OldCameraFrame}). */
@Mixin(Camera.class)
public abstract class CameraOldFrameMixin {
    @Inject(method = "rotation", at = @At("HEAD"), require = 0)
    private void legacyconnector$settleBeforeRead(CallbackInfoReturnable<Quaternionf> cir) {
        OldCameraFrame.settle((Camera) (Object) this);
    }

    @Inject(method = "move", at = @At("HEAD"), require = 0)
    private void legacyconnector$settleBeforeMove(float zoom, float up, float sideways, CallbackInfo ci) {
        OldCameraFrame.settle((Camera) (Object) this);
    }

    /** Right behind the game's own write: a hook at the method's end still changes what the turn made. */
    @Inject(method = "setRotation(FFF)V", require = 0,
            at = @At(value = "INVOKE", target = "Lorg/joml/Quaternionf;rotationYXZ(FFF)Lorg/joml/Quaternionf;", shift = At.Shift.AFTER, remap = false))
    private void legacyconnector$turned(float yaw, float pitch, float roll, CallbackInfo ci) {
        OldCameraFrame.turned((Camera) (Object) this);
    }

    /** After every hook in the camera's setup, for native code that reads the field itself. */
    @WrapMethod(method = "setup", require = 0)
    private void legacyconnector$settleAfterSetup(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partialTick, Operation<Void> original) {
        original.call(level, entity, detached, mirrored, partialTick);
        OldCameraFrame.settle((Camera) (Object) this);
    }
}
