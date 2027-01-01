package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_16_5.client.ICloudRenderHandler1165;
import org.kylebeep.legacyconnector.v1_16_5.client.ISkyRenderHandler1165;
import org.kylebeep.legacyconnector.v1_16_5.client.IWeatherParticleRenderHandler1165;
import org.kylebeep.legacyconnector.v1_16_5.client.IWeatherRenderHandler1165;
import org.kylebeep.legacyconnector.v1_16_5.client.Sky1165;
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
        if (handler == null || !Sky1165.drawsIn(handler, level)) return;
        PoseStack pose = new PoseStack();
        pose.mulPose(frustumMatrix);
        handler.render(ticks, partialTick, pose, level, Minecraft.getInstance());
        Sky1165.drawn(handler);
        ci.cancel();
    }

    /**
     * A sky of a mod drawn in place of the game's may leave its colour set: up to 1.19.2 the game's own sky did, and {@code LightTexture.turnOnLightLayer}
     * set it back before the terrain. Since 1.20.1 the end of the game's sky does that, which a mod that cancels it leaves out: ground, mobs and the hand
     * were drawn in the colour of its sky.
     */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lorg/joml/Matrix4f;"
            + "Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V", shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$colourAfterSky(CallbackInfo ci) {
        if (org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.active()) com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$cloudHandler(PoseStack pose, Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick, double camX, double camY,
                                              double camZ, CallbackInfo ci) {
        if (!Sky1165.any() || level == null) return;
        ICloudRenderHandler1165 handler = Sky1165.getCloudRenderHandler(level.effects());
        if (handler == null || !Sky1165.drawsIn(handler, level)) return;
        if (org.kylebeep.legacyconnector.client.EarlyWeather.cloudsAlreadyDrawn()) { // before an older mod's weather
            ci.cancel();
            return;
        }
        // the matrices a handler of 1.16.5 to 1.18.2 got held the camera's rotation; 1.21.1 adds it inside its own renderClouds
        pose.pushPose();
        pose.mulPose(frustumMatrix);
        handler.render(ticks, partialTick, pose, level, Minecraft.getInstance(), camX, camY, camZ);
        pose.popPose();
        Sky1165.drawn(handler);
        ci.cancel();
    }

    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$weatherHandler(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (!Sky1165.any() || level == null) return;
        IWeatherRenderHandler1165 handler = Sky1165.getWeatherRenderHandler(level.effects());
        if (handler == null) return;
        handler.render(ticks, partialTick, level, Minecraft.getInstance(), lightTexture, camX, camY, camZ);
        Sky1165.drawn(handler);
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
