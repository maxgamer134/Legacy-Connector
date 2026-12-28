package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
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

    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$providerSky(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, Camera camera, boolean foggy,
                                             Runnable fogSetup, CallbackInfo ci) {
        if (legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects1122.hostedSky(level, partialTick, frustumMatrix, fogSetup)
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects.hostedSky(level, partialTick, frustumMatrix, fogSetup)) ci.cancel();
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$providerClouds(PoseStack pose, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double camX, double camY,
                                                double camZ, CallbackInfo ci) {
        if (legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects1122.hostedClouds(level, partialTick, frustumMatrix)
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects.hostedClouds(level, partialTick, frustumMatrix)) ci.cancel();
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$providerWeather(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (legacyconnector.v1_12_2.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects1122.hostedWeather(level, partialTick)
                || legacyconnector.v1_7_10.net.minecraft.world.WorldProvider.mcc$anyRenderer && LegacyDimensionEffects.hostedWeather(level, partialTick)) ci.cancel();
    }
}
