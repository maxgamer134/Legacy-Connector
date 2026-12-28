package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.DimensionSpecialEffects;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.joml.Vector3f;
import org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The light map colours of a 1.14.4 or 1.15.2 mod's dimension ({@code getLightmapColors}), after the effects' own adjustment. */
@Mixin(LightTexture.class)
public abstract class LightmapDimension1144Mixin {
    @WrapOperation(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/minecraft/client/renderer/DimensionSpecialEffects;adjustLightmapColors(Lnet/minecraft/client/multiplayer/ClientLevel;FFFFIILorg/joml/Vector3f;)V"),
            require = 0)
    private void legacyconnector$oldLightmap(DimensionSpecialEffects effects, ClientLevel level, float partialTicks, float skyDarken, float blockLight,
            float skyLight, int pixelX, int pixelY, Vector3f colours, Operation<Void> original) {
        original.call(effects, level, partialTicks, skyDarken, blockLight, skyLight, pixelX, pixelY, colours);
        DimensionSky1144.lightmap(level, partialTicks, skyDarken, skyLight, blockLight, colours);
    }
}
