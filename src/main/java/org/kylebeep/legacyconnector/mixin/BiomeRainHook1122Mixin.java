package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.biome.Biome;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodEnds1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site (generic, {@code CoremodEnds1122.RAINS}): 1.12.2 coremods change whether it rains in a biome. Applied only when one hooks that method. */
@CoremodHook
@Mixin(Biome.class)
public abstract class BiomeRainHook1122Mixin {
    @ModifyReturnValue(method = "getPrecipitationAt", at = @At("RETURN"), require = 0)
    private Biome.Precipitation legacyconnector$coremodRains(Biome.Precipitation own) {
        return CoremodEnds1122.rains((Biome) (Object) this, own);
    }
}
