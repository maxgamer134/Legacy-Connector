package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import org.kylebeep.legacyconnector.v1_18_2.migrate.OldChatPackets1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A chat packet a mod built from the text alone goes out as the line it stands for ({@link OldChatPackets1182}). */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientConnectionOldChat1182Mixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$oldChat(Packet<?> packet, CallbackInfo ci) {
        if (!((Object) this instanceof OldChatPackets1182.Sender sender)) return;
        String line = OldChatPackets1182.line(packet);
        if (line == null) return;
        sender.legacyconnector$sendOldChat(line);
        ci.cancel();
    }
}
