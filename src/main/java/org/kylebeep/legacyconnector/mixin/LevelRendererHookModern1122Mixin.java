package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesModern1122.Client}): 1.12.2 coremods leave a tick's rain particles out
 * ({@code EntityRenderer.addRainParticles}, 1.21's {@code tickRain}), keep rain particles and drawn rain off single positions (there and in
 * {@code renderRainSnow}, 1.21's {@code renderSnowAndRain}), and draw after the entities and tile entities of {@code RenderGlobal.renderEntities}
 * (1.21's {@code renderLevel}, before the block breaking overlays); rain particles follow a hook's own rain test ({@code after:fcmpl}), and the lit
 * particles' place ({@code ParticleManager.renderLitParticles}) is before 1.21's particles. A no-op without such a hook.
 */
@CoremodHook
@Mixin(LevelRenderer.class)
public abstract class LevelRendererHookModern1122Mixin {
    @org.spongepowered.asm.mixin.Shadow
    private int ticks;

    @Inject(method = "tickRain", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodModernRainTick(Camera camera, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.RAIN_TICK_CANCEL.listed() && CoremodSitesModern1122.Client.rainTickCancelled()) ci.cancel();
        else if (CoremodSitesModern1122.Client.RAIN_STRENGTH_TEST.listed() && CoremodSitesModern1122.Client.rainTestCancelled(ticks)) ci.cancel();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleEngine;render"), require = 0)
    private void legacyconnector$coremodModernLitParticles(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
            LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.LIT_PARTICLES.listed())
            CoremodSitesModern1122.Client.particlesDrawn(camera, frustumMatrix, deltaTracker.getGameTimeDeltaPartialTick(false));
    }

    @WrapOperation(method = "tickRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"),
            require = 0)
    private Biome.Precipitation legacyconnector$coremodModernRainParticleAt(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        Biome.Precipitation value = original.call(biome, pos);
        return CoremodSitesModern1122.Client.RAIN_PARTICLE_AT.listed()
                ? CoremodSitesModern1122.Client.rainAt(CoremodSitesModern1122.Client.RAIN_PARTICLE_AT, pos, value) : value;
    }

    @WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"),
            require = 0)
    private Biome.Precipitation legacyconnector$coremodModernRainDrawnAt(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        Biome.Precipitation value = original.call(biome, pos);
        return CoremodSitesModern1122.Client.RAIN_DRAWN_AT.listed()
                ? CoremodSitesModern1122.Client.rainAt(CoremodSitesModern1122.Client.RAIN_DRAWN_AT, pos, value) : value;
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE_STRING",
            target = "Lnet/minecraft/util/profiling/ProfilerFiller;popPush(Ljava/lang/String;)V", args = "ldc=destroyProgress"), require = 0)
    private void legacyconnector$coremodModernEntitiesDrawn(DeltaTracker deltaTracker, boolean renderBlockOutline, Camera camera, GameRenderer gameRenderer,
            LightTexture lightTexture, Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        if (CoremodSitesModern1122.Client.ENTITIES_DRAWN.listed())
            CoremodSitesModern1122.Client.entitiesDrawn(camera, frustumMatrix, deltaTracker.getGameTimeDeltaPartialTick(false));
    }
}
