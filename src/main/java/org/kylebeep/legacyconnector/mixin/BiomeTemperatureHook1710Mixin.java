package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.TEMPERATURE}): 1.7.10's {@code BiomeGenBase.getFloatTemperature(x, y, z)}, which rain, snow and ice ask.
 * Outside the game's own cache of the number, so an answer that changes with time counts at once.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(Biome.class)
public abstract class BiomeTemperatureHook1710Mixin {
    @ModifyReturnValue(method = "getTemperature", at = @At("RETURN"), require = 0)
    private float legacyconnector$coremodTemperature1710(float temperature, BlockPos pos) {
        return CoremodSitesEdits.temperature((Biome) (Object) this, pos, temperature);
    }
}
