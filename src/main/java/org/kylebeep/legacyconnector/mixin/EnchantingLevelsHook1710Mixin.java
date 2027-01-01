package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.EnchantmentMenu;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.ENCHANTING}): the end of 1.7.10's {@code ContainerEnchantment.onCraftMatrixChanged}.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(EnchantmentMenu.class)
public abstract class EnchantingLevelsHook1710Mixin {
    @Inject(method = "slotsChanged", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodLevels(Container changed, CallbackInfo ci) {
        CoremodSitesEdits.enchanting((EnchantmentMenu) (Object) this, changed);
    }
}
