package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LevelRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesWeather1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The places of {@link CoremodSitesWeather1122} in the weather and sky drawing; no-ops without a hook. */
@CoremodHook
@Mixin(LevelRenderer.class)
public abstract class LevelRendererWeatherPlaces1122Mixin {
    @Inject(method = "renderSnowAndRain", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodRainDrawn(LightTexture light, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (CoremodSitesWeather1122.RAIN_DRAWN.listed()) CoremodSitesWeather1122.rainDrawn(partialTick);
    }

    @WrapOperation(method = "renderSnowAndRain", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"),
            require = 0)
    private Biome.Precipitation legacyconnector$coremodBiomeRains(Biome biome, BlockPos pos, Operation<Biome.Precipitation> original) {
        Biome.Precipitation value = original.call(biome, pos);
        return CoremodSitesWeather1122.BIOME_RAINS.listed() || CoremodSitesWeather1122.BIOME_SNOWS.listed()
                ? CoremodSitesWeather1122.precipitation(biome, value) : value;
    }

    @WrapOperation(method = "renderSky", at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/minecraft/client/renderer/DimensionSpecialEffects;getSunriseColor(FF)[F"), require = 0)
    private float[] legacyconnector$coremodSunrise(DimensionSpecialEffects effects, float angle, float partialTick, Operation<float[]> original) {
        float[] value = original.call(effects, angle, partialTick);
        return CoremodSitesWeather1122.SUNRISE.listed() ? CoremodSitesWeather1122.sunrise(value, angle, partialTick) : value;
    }
}
