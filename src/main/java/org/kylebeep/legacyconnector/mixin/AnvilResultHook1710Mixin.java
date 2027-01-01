package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.DataSlot;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.ANVIL}): the end of 1.7.10's {@code ContainerRepair.updateRepairOutput}, each of its returns.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(AnvilMenu.class)
public abstract class AnvilResultHook1710Mixin {
    @Shadow
    @Final
    private DataSlot cost;
    @Shadow
    public int repairItemCountCost;

    @Inject(method = "createResult", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodResult(CallbackInfo ci) {
        int[] costs = CoremodSitesEdits.anvil((AnvilMenu) (Object) this);
        if (costs == null) return;
        cost.set(costs[0]);
        repairItemCountCost = costs[1];
    }
}
