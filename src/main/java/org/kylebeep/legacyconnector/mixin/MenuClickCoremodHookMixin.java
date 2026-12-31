package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesClicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site (generic, {@code CoremodSitesClicks.SLOT_CLICK}): a hook at the start of {@code Container.slotClick} can refuse the click in any window. */
@CoremodHook
@Mixin(AbstractContainerMenu.class)
public abstract class MenuClickCoremodHookMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodClick(int slot, int button, ClickType kind, Player player, CallbackInfo ci) {
        if (CoremodSitesClicks.clickRefused((AbstractContainerMenu) (Object) this, slot, button, kind, player)) ci.cancel();
    }
}
