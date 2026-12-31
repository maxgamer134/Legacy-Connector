package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.core.BrokenOnClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The server's word that a held item broke is passed over when legacy code has shown that break on the client ({@link BrokenOnClient}). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerBrokenItemMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$shownAlready(byte id, CallbackInfo ci) {
        if (BrokenOnClient.passesOver((LocalPlayer) (Object) this, id)) ci.cancel();
    }
}
