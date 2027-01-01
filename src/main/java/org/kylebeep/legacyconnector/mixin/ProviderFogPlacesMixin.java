package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.LevelRenderer;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Where the fog is close ({@code doesXZShowFog}) in the game's own dimensions, from a 1.7.10 or 1.12.2 mod's provider that took the place of the game's. */
@Mixin(LevelRenderer.class)
public abstract class ProviderFogPlacesMixin {
    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/DimensionSpecialEffects;isFoggyAt(II)Z"), require = 0)
    private boolean legacyconnector$providersFoggyPlaces(DimensionSpecialEffects effects, int x, int z, Operation<Boolean> original) {
        return LegacyDimensionEffects1122.replacedFoggy(LegacyDimensionEffects.replacedFoggy(original.call(effects, x, z), x, z), x, z);
    }
}
