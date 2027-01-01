package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodAsked1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodAsked1122.TEMPERATURE}): 1.12.2 coremods change how warm a biome is at a position. Outside the game's own cache of
 * the number, so an answer that changes with time counts at once. Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(Biome.class)
public abstract class BiomeTemperatureHook1122Mixin {
    @ModifyReturnValue(method = "getTemperature", at = @At("RETURN"), require = 0)
    private float legacyconnector$coremodTemperature(float temperature, BlockPos pos) {
        return CoremodAsked1122.TEMPERATURE.listed() ? CoremodAsked1122.temperature((Biome) (Object) this, pos, temperature) : temperature;
    }
}
