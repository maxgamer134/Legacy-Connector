package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesLimits1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesLimits1122.pistonLimit}: the 12 blocks of {@code BlockPistonStructureHelper.addBlockLine}. A no-op without such a hook. */
@CoremodHook
@Mixin(PistonStructureResolver.class)
public abstract class PistonLimitHook1122Mixin {
    @ModifyExpressionValue(method = "addBlockLine", at = @At(value = "CONSTANT", args = "intValue=12", ordinal = 0), require = 0)
    private int legacyconnector$coremodPistonLimit0(int limit) {
        return CoremodSitesLimits1122.pistonLimit(0, limit);
    }

    @ModifyExpressionValue(method = "addBlockLine", at = @At(value = "CONSTANT", args = "intValue=12", ordinal = 1), require = 0)
    private int legacyconnector$coremodPistonLimit1(int limit) {
        return CoremodSitesLimits1122.pistonLimit(1, limit);
    }

    @ModifyExpressionValue(method = "addBlockLine", at = @At(value = "CONSTANT", args = "intValue=12", ordinal = 2), require = 0)
    private int legacyconnector$coremodPistonLimit2(int limit) {
        return CoremodSitesLimits1122.pistonLimit(2, limit);
    }
}
