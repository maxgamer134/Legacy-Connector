package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import org.kylebeep.legacyconnector.core.network.OldModPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The same for a mod that sends on the connection itself (1.12.2's {@code NetworkManager.sendPacket}, a packet of {@code toVanillaPacket}), past the
 * connection's listener, where it is asked before NeoForge's own check ({@link OldModPayload}). Messages inside a bundle NeoForge looks through itself.
 */
@Mixin(Connection.class)
public abstract class ConnectionSendOldModPayloadMixin {
    @Shadow
    private volatile PacketListener packetListener;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;Z)V", at = @At("HEAD"), cancellable = true)
    private void lc$withoutTheChannel(Packet<?> packet, PacketSendListener listener, boolean flush, CallbackInfo ci) {
        PacketListener here = packetListener; // none yet on a connection a mod opens by itself: nobody to ask
        if (here == null || !OldModPayload.leftOut(packet, (Connection) (Object) this, here.protocol())) return;
        if (listener != null) listener.onSuccess(); // as for a message the other game ignored
        ci.cancel();
    }
}
