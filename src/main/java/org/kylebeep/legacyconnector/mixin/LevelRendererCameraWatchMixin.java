package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.client.CameraWatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Names what makes the camera unusable when the level is drawn with a matrix nothing can be seen through ({@link CameraWatch}). */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererCameraWatchMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void legacyconnector$cameraUsable(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
            LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        CameraWatch.drawing(frustumMatrix, projectionMatrix);
    }
}
