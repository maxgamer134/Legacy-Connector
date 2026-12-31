package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.client.EarlyWeather;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge's {@code WorldProvider.setSkyRenderer}, {@code setCloudRenderer} and {@code setWeatherRenderer} on the Overworld, the Nether and the End: old Forge
 * asked every provider, and mods add stars or replace the sky of the Overworld that way. Mods' own dimensions ask their provider in their effects.
 * One flag test per call while no mod set a renderer.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererProviderHandlersMixin {
    @Shadow
    private ClientLevel level;

    @Shadow
    public abstract void renderClouds(PoseStack poseStack, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double camX, double camY, double camZ);

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$providerSky(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, Camera camera, boolean foggy,
                                             Runnable fogSetup, CallbackInfo ci) {
        if (legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects1122.hostedSky(level, partialTick, frustumMatrix, fogSetup)
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects.hostedSky(level, partialTick, frustumMatrix, fogSetup)) ci.cancel();
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$providerClouds(PoseStack pose, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double camX, double camY,
                                                double camZ, CallbackInfo ci) {
        if (EarlyWeather.cloudsAlreadyDrawn()
                || legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects1122.hostedClouds(level, partialTick, frustumMatrix)
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects.hostedClouds(level, partialTick, frustumMatrix)) ci.cancel();
    }

    /**
     * Both branches of {@code renderLevel} name this step right before the translucent blocks. Not required: without it (another mod rebuilt the
     * method) the weather is drawn at the game's own place below. The clouds go through {@code renderClouds}, so another mod's clouds do too.
     */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING", target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V",
            args = "ldc=translucent"), require = 0)
    private void legacyconnector$providerWeatherFirst(DeltaTracker delta, boolean outline, Camera camera, GameRenderer gameRenderer, LightTexture lightTexture,
                                                      Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        var eye = camera.getPosition();
        EarlyWeather.beforeTranslucent(level, partialTick, eye.y, net.minecraft.client.Minecraft.getInstance().options.getCloudsType() == net.minecraft.client.CloudStatus.OFF
                ? null : () -> renderClouds(new PoseStack(), frustumMatrix, projectionMatrix, partialTick, eye.x, eye.y, eye.z));
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$providerWeather(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (EarlyWeather.alreadyDrawn()
                || legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects1122.hostedWeather(level, partialTick)
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects.hostedWeather(level, partialTick)) ci.cancel();
    }
}
