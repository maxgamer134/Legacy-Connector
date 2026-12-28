package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.LightTexture;
import org.kylebeep.legacyconnector.core.client.OldOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * The light map uses the {@code gammaSetting} an old mod wrote, whole. 1.7.10 and 1.12.2 ({@code EntityRenderer.updateLightmap}) put the field into the
 * formula 1.21.1 still has, without a limit, so mods wrote 100 to see in the dark; the modern option ends at 1. Nothing changes unless a mod wrote one.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureWrittenGammaMixin {
    @ModifyExpressionValue(method = "updateLightTexture", at = @At(value = "INVOKE", target = "Ljava/lang/Double;floatValue()F", ordinal = 0),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;gamma()Lnet/minecraft/client/OptionInstance;")), require = 0)
    private float legacyconnector$writtenGamma(float option) {
        return OldOptions.lightMap(option);
    }
}
