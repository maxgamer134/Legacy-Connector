package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerTickOrder1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An old mod's message that waits for the player's tick still finds the entity it is about, see {@link PlayerTickOrder1710}. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerWaitingMessages1710Mixin {
    @Inject(method = "handleRemoveEntities", at = @At("HEAD"))
    private void legacyconnector$beforeRemoval(ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        packet.getEntityIds().forEach((int id) -> PlayerTickOrder1710.entityGoes(id));
    }

    @Inject(method = "handleAddEntity", at = @At("HEAD"))
    private void legacyconnector$beforeReplacement(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        PlayerTickOrder1710.entityGoes(packet.getId());
    }
}
