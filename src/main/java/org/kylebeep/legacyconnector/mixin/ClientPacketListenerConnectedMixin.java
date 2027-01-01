package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import org.kylebeep.legacyconnector.core.client.ServerConnected;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Legacy mods hear of the connection before the login packet builds the client's level ({@link ServerConnected}). */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerConnectedMixin {
    @Inject(method = "handleLogin", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread("
            + "Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/util/thread/BlockableEventLoop;)V",
            shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$connected(ClientboundLoginPacket packet, CallbackInfo ci) {
        ClientPacketListener self = (ClientPacketListener) (Object) this;
        ServerConnected.tell(self.getConnection(), self.getServerData());
    }
}
