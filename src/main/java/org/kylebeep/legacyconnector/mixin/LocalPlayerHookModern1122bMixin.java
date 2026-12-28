package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesModern1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesModern1122b.Client}): 1.12.2 coremods take the drop key over ({@code EntityPlayerSP.dropItem}, 1.21's
 * {@code drop}), decide whether using an item slows the player ({@code onLivingUpdate}, 1.21's {@code aiStep}), answer the dismount flag of the riding
 * input ({@code onUpdate}, 1.21's {@code tick}) and watch the respawn ({@code respawnPlayer}, 1.21's {@code respawn}). A no-op without such a hook.
 */
@CoremodHook
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerHookModern1122bMixin {
    @Inject(method = "drop", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodModernDrop(boolean fullStack, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesModern1122b.Client.DROP.listed()) return;
        LocalPlayer self = (LocalPlayer) (Object) this;
        boolean had = !self.getInventory().getSelectedItem().isEmpty();
        // as in 1.12 the client leaves its slot to the server (the hook sent the drop, or keeps it for a throw of its own)
        if (CoremodSitesModern1122b.Client.dropTaken(fullStack)) cir.setReturnValue(had);
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0), require = 0)
    private boolean legacyconnector$coremodModernUseSlowed(LocalPlayer instance, Operation<Boolean> original) {
        boolean value = original.call(instance);
        return CoremodSitesModern1122b.Client.USE_SLOWED.listed() ? CoremodSitesModern1122b.Client.useSlowed(instance, value) : value;
    }

    @ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/game/ServerboundPlayerInputPacket;<init>(FFZZ)V"), index = 3,
            require = 0)
    private boolean legacyconnector$coremodModernDismount(boolean shiftKeyDown) {
        return CoremodSitesModern1122b.Client.DISMOUNT.listed() ? CoremodSitesModern1122b.Client.dismount(shiftKeyDown) : shiftKeyDown;
    }

    @Inject(method = "respawn", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodModernRespawn(CallbackInfo ci) {
        if (CoremodSitesModern1122b.Client.RESPAWN.listed()) CoremodSitesModern1122b.Client.respawning((LocalPlayer) (Object) this);
    }
}
