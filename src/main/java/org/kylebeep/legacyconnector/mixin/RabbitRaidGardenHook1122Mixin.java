package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122.BLOCK_CHANGE_ALLOWED}): 1.12.2 coremods keep a rabbit from raiding a carrot at a position a hook protects. A no-op without such a hook.
 */
@CoremodHook
@Mixin(targets = "net.minecraft.world.entity.animal.rabbit.Rabbit$RaidGardenGoal")
public abstract class RabbitRaidGardenHook1122Mixin {
    @Inject(method = "isValidTarget", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodRaidAllowed(LevelReader level, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (CoremodSitesMore1122.BLOCK_CHANGE_ALLOWED.listed() && cir.getReturnValueZ() && !CoremodSitesMore1122.blockChangeAllowed(level, pos)) cir.setReturnValue(false);
    }
}
