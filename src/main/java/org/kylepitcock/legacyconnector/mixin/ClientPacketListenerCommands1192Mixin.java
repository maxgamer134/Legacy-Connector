package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import org.kylepitcock.legacyconnector.v1_19_2.migrate.ChatCommands1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The player's commands go through 1.19.2's put-back {@code LocalPlayer.commandSigned} / {@code commandUnsigned} first ({@link ChatCommands1192}). */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerCommands1192Mixin {
    @Inject(method = "sendCommand", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$routeSigned1192(String command, CallbackInfo ci) {
        if (ChatCommands1192.routeSigned((ClientPacketListener) (Object) this, command)) ci.cancel();
    }

    @Inject(method = "sendUnsignedCommand", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$routeUnsigned1192(String command, CallbackInfoReturnable<Boolean> cir) {
        Boolean sent = ChatCommands1192.routeUnsigned((ClientPacketListener) (Object) this, command);
        if (sent != null) cir.setReturnValue(sent);
    }
}
