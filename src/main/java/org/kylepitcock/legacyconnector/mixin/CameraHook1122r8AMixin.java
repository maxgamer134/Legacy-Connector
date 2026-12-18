package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.client.CoremodSitesR8A1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesR8A1122.CAMERA_TRANSLATE}): 1.12.2 coremods replaced the third person pull-back of
 * EntityRenderer.orientCamera (a GL translation of the view) with translations of their own; 1.21's Camera.setup pulls the camera back with
 * {@code move} (its first call, the detached branch), which then moves it as the hooks' translation did. A no-op without such a hook.
 */
@CoremodHook
@Mixin(Camera.class)
public abstract class CameraHook1122r8AMixin {
    @WrapOperation(method = "setup", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;move(FFF)V", ordinal = 0), require = 0)
    private void legacyconnector$coremodCameraOffset(Camera camera, float zoom, float dy, float dx, Operation<Void> original,
            @Local(argsOnly = true) Entity entity, @Local(argsOnly = true, ordinal = 1) boolean mirrored, @Local(argsOnly = true) float partialTick) {
        if (CoremodSitesR8A1122.CAMERA_TRANSLATE.listed()) {
            float[] move = CoremodSitesR8A1122.cameraMove(entity, partialTick, mirrored, zoom, dy, dx);
            if (move != null) {
                original.call(camera, move[0], move[1], move[2]);
                return;
            }
        }
        original.call(camera, zoom, dy, dx);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getEyeHeight()F"), require = 0)
    private float legacyconnector$coremodCameraEyeHeight(Entity entity, Operation<Float> original) {
        float height = original.call(entity);
        return CoremodSitesR8A1122.CAMERA_EYE_HEIGHT.listed() ? CoremodSitesR8A1122.cameraEyeHeight(entity, height) : height;
    }
}
