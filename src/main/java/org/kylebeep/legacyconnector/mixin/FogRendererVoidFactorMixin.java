package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.renderer.FogRenderer;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_14_4.client.DimensionSky1144;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.kylebeep.legacyconnector.vb1_7_3.client.DimensionEffectsB173;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The fog turns dark near the bottom of the world; up to 1.15.2 a dimension's provider said over which height ({@code getVoidFogYFactor}), or the world's type, now the level data does. */
@Mixin(FogRenderer.class)
public abstract class FogRendererVoidFactorMixin {
    @ModifyExpressionValue(method = "setupColor", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel$ClientLevelData;getClearColorScale()F"), require = 0)
    private static float legacyconnector$providersVoidFactor(float current) {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        if (level == null) return current;
        float type = org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyLevelType1152.look(level, "voidFadeMagnitude", current);
        float factor = DimensionSky1144.ask(level, "getClearColorScale", type, d -> (float) d.getClearColorScale());
        return DimensionEffectsB173.voidFogFactor(LegacyDimensionEffects1122.voidFogFactor(LegacyDimensionEffects.voidFogFactor(factor)));
    }
}
