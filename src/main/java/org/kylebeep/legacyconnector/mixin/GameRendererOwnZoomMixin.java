package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.client.RendererZoom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Each old renderer has a zoom of its own ({@link RendererZoom}). What is in view is still looked up with the angle of the settings, as the game does itself. */
@Mixin(GameRenderer.class)
public abstract class GameRendererOwnZoomMixin {
    @Shadow private float fov;
    @Shadow private float oldFov;

    @Inject(method = "tickFov", at = @At("HEAD"), require = 0)
    private void legacyconnector$zoomOfTheTick(CallbackInfo ci) {
        legacyconnector$changeZoom();
    }

    @Inject(method = "renderLevel", at = @At("HEAD"), require = 0)
    private void legacyconnector$zoomOfTheFrame(DeltaTracker deltaTracker, CallbackInfo ci) {
        legacyconnector$changeZoom();
    }

    private void legacyconnector$changeZoom() {
        float[] own = RendererZoom.changed(fov, oldFov);
        if (own == null) return;
        fov = own[0];
        oldFov = own[1];
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;getProjectionMatrix(D)Lorg/joml/Matrix4f;",
            ordinal = 0), require = 0)
    private Matrix4f legacyconnector$noPerspective(Matrix4f projection) {
        return RendererZoom.empty(fov, oldFov) ? new Matrix4f() : projection;
    }
}
