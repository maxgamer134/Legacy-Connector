package org.kylebeep.legacyconnector.mixin;

import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.kylebeep.legacyconnector.core.network.OldModPayload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A player whose game lacks the channel of an old mod's message does not get it ({@link OldModPayload}). Asked here because every way to a player ends
 * here: one player, all, a dimension, near a point, who tracks an entity or a chunk, and a packet a mod built itself.
 */
@Mixin(ServerCommonPacketListenerImpl.class)
public abstract class ServerSendOldModPayloadMixin {
    @Shadow
    @Final
    protected Connection connection;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V", at = @At("HEAD"), cancellable = true)
    private void lc$withoutTheChannel(Packet<?> packet, PacketSendListener listener, CallbackInfo ci) {
        if (!OldModPayload.leftOut(packet, connection, ((ServerCommonPacketListenerImpl) (Object) this).protocol())) return;
        if (listener != null) listener.onSuccess(); // as for a message the other game ignored
        ci.cancel();
    }
}
