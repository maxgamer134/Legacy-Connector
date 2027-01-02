package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Quaternionf;
import org.kylebeep.legacyconnector.core.client.OldCameraFrame;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The level's view matrix and frustum: by the angles while old code has written them or the rotation by hand ({@link OldCameraFrame#view}). */
@Mixin(GameRenderer.class)
public abstract class GameRendererOldFrameMixin {
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;rotation()Lorg/joml/Quaternionf;"), require = 0)
    private Quaternionf legacyconnector$viewByAngles(Camera camera, Operation<Quaternionf> original) {
        Quaternionf answered = original.call(camera);
        return OldCameraFrame.byHand(camera) ? OldCameraFrame.view(camera) : answered;
    }
}
