package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.minecraft.world.level.dimension.DimensionType;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyDimensionEffects1122;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyDimensionEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * How dark the edges of the screen are in a 1.7.10 or 1.12.2 mod's dimension comes from the brightness table of its provider: {@code GuiIngame} went by the
 * player's {@code getBrightness}, and {@code World.getLightBrightness} read the light of the place in that table.
 */
@Mixin(Gui.class)
public abstract class GuiVignetteProviderTableMixin {
    @WrapOperation(method = "updateVignetteBrightness", at = @At(value = "INVOKE",
            target = "Llegacyconnector/v1_21_1/net/minecraft/client/renderer/LightTexture;getBrightness(Lnet/minecraft/world/level/dimension/DimensionType;I)F"), require = 0)
    private float legacyconnector$providerTable(DimensionType type, int light, Operation<Float> original) {
        return LegacyDimensionEffects1122.lightBrightness(light, LegacyDimensionEffects.lightBrightness(light, original.call(type, light)));
    }
}
