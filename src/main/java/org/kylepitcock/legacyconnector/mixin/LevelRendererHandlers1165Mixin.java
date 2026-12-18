package org.kylepitcock.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.kylepitcock.legacyconnector.v1_16_5.client.ICloudRenderHandler1165;
import org.kylepitcock.legacyconnector.v1_16_5.client.ISkyRenderHandler1165;
import org.kylepitcock.legacyconnector.v1_16_5.client.IWeatherParticleRenderHandler1165;
import org.kylepitcock.legacyconnector.v1_16_5.client.IWeatherRenderHandler1165;
import org.kylepitcock.legacyconnector.v1_16_5.client.Sky1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 36 to 40's dimension render handlers ({@link Sky1165}): a handler a legacy mod set on the level's effects draws instead of the vanilla sky, clouds,
 * rain and snow, or rain particles, as Forge's patched level renderer did. One flag test per call while no legacy mod set one.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererHandlers1165Mixin {
    @Shadow
    private ClientLevel level;

    @Shadow
    private int ticks;

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$skyHandler(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, Camera camera, boolean foggy,
                                            Runnable fogSetup, CallbackInfo ci) {
        if (!Sky1165.any() || level == null) return;
        ISkyRenderHandler1165 handler = Sky1165.getSkyRenderHandler(level.effects());
        if (handler == null) return;
        PoseStack pose = new PoseStack();
        pose.mulPose(frustumMatrix);
        handler.render(ticks, partialTick, pose, level, Minecraft.getInstance());
        ci.cancel();
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$cloudHandler(PoseStack pose, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double camX, double camY,
                                              double camZ, CallbackInfo ci) {
        if (!Sky1165.any() || level == null) return;
        ICloudRenderHandler1165 handler = Sky1165.getCloudRenderHandler(level.effects());
        if (handler == null) return;
        handler.render(ticks, partialTick, pose, level, Minecraft.getInstance(), camX, camY, camZ);
        ci.cancel();
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$weatherHandler(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (!Sky1165.any() || level == null) return;
        IWeatherRenderHandler1165 handler = Sky1165.getWeatherRenderHandler(level.effects());
        if (handler == null) return;
        handler.render(ticks, partialTick, level, Minecraft.getInstance(), lightTexture, camX, camY, camZ);
        ci.cancel();
    }

    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$rainParticleHandler(Camera camera, CallbackInfo ci) {
        if (!Sky1165.any() || level == null) return;
        IWeatherParticleRenderHandler1165 handler = Sky1165.getWeatherParticleRenderHandler(level.effects());
        if (handler == null) return;
        handler.render(ticks, level, Minecraft.getInstance(), camera);
        ci.cancel();
    }
}
