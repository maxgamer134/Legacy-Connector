package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodClicks1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coremod hook site {@code CoremodClicks1122.SLOT}: 1.12.2's {@code PlayerControllerMP.windowClick}, which every click in a container goes through. */
@CoremodHook
@Mixin(MultiPlayerGameMode.class)
public abstract class SlotClickHook1122Mixin {
    @Inject(method = "handleInventoryMouseClick", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodSlotClick1122(int window, int slot, int button, ClickType type, Player player, CallbackInfo ci) {
        if (CoremodClicks1122.SLOT.listed() && CoremodClicks1122.leftOut(window, slot, button, type, player)) ci.cancel();
    }
}
