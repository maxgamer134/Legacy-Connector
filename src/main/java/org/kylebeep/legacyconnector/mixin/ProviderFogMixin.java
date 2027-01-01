package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The fog colour of the Overworld, the Nether or the End comes from a 1.7.10 or 1.12.2 mod's provider that took the place of the game's and has its own. */
@Mixin(FogRenderer.class)
public abstract class ProviderFogMixin {
    @ModifyExpressionValue(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/CubicSampler;gaussianSampleVec3(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/util/CubicSampler$Vec3Fetcher;)Lnet/minecraft/world/phys/Vec3;"),
            require = 0)
    private static Vec3 legacyconnector$providersFog(Vec3 current, @Local(argsOnly = true) ClientLevel level, @Local(argsOnly = true, ordinal = 0) float partialTick) {
        return LegacyDimensionEffects1122.replacedFogColor(level, partialTick, LegacyDimensionEffects.replacedFogColor(level, partialTick, current));
    }
}
