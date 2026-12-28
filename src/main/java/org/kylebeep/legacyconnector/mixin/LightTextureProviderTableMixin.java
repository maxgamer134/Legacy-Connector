package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.dimension.DimensionType;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The light map of a 1.7.10 or 1.12.2 mod's dimension is made from the brightness table of its provider, as {@code EntityRenderer.updateLightmap} did. */
@Mixin(LightTexture.class)
public abstract class LightTextureProviderTableMixin {
    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/minecraft/client/renderer/LightTexture;getBrightness(Lnet/minecraft/world/level/dimension/DimensionType;I)F"), require = 0)
    private float legacyconnector$providerTable(DimensionType type, int light, Operation<Float> original) {
        return LegacyDimensionEffects1122.lightBrightness(light, LegacyDimensionEffects.lightBrightness(light, original.call(type, light)));
    }
}
