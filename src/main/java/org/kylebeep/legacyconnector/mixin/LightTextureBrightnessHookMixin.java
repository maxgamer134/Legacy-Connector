package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSites1122.WORLD_BRIGHTNESS}): 1.12.2 coremods replace the {@code World.getSunBrightness} call of
 * {@code EntityRenderer.updateLightmap} by a hook that answers for the world; 1.7.10 coremods did the same
 * ({@code CoremodLightmap1122.WORLD_BRIGHTNESS_1710}). A no-op without such a hook. Client only.
 */
@CoremodHook
@Mixin(LightTexture.class)
public abstract class LightTextureBrightnessHookMixin {
    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getSkyDarken(F)F"), require = 0)
    private float legacyconnector$coremodSunBrightness(ClientLevel level, float partialTick, Operation<Float> original) {
        float own = original.call(level, partialTick);
        if (org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.WORLD_BRIGHTNESS_1710.listed()) {
            own = org.kylebeep.legacyconnector.v1_12_2.client.CoremodLightmap1122.brightness1710(level, own);
        }
        return CoremodSites1122.WORLD_BRIGHTNESS.listed() ? CoremodSites1122.lightmapBrightness(level, own) : own;
    }
}
