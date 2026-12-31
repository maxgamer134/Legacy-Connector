package org.kylebeep.legacyconnector.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesClicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Coremod hook site (generic, {@code CoremodSitesClicks.DROP_HELD}): a hook at the start of {@code EntityPlayer.dropItem(boolean)} can keep the held stack. */
@CoremodHook
@Mixin(ServerPlayer.class)
public abstract class DropHeldCoremodHookMixin {
    @Inject(method = "drop(Z)Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodDrop(boolean all, CallbackInfoReturnable<Boolean> cir) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (!CoremodSitesClicks.dropRefused(player, all)) return;
        // the modern client has taken it out of its slot already, the old one waited for the server
        player.containerMenu.sendAllDataToRemote();
        cir.setReturnValue(false);
    }
}
