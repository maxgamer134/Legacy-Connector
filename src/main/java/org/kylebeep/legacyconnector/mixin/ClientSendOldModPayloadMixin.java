package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.kylebeep.legacyconnector.core.network.OldModPayload;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The same for a player who has the mod, on a server that lacks its channel ({@link OldModPayload}). */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ClientSendOldModPayloadMixin {
    @Shadow
    @Final
    protected Connection connection;

    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void lc$withoutTheChannel(Packet<?> packet, CallbackInfo ci) {
        if (OldModPayload.leftOut(packet, connection, ((ClientCommonPacketListenerImpl) (Object) this).protocol())) ci.cancel();
    }
}
