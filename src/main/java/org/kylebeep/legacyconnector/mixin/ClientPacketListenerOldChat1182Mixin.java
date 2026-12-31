package org.kylebeep.legacyconnector.mixin;

import java.time.Instant;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.LastSeenMessagesTracker;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.SignedMessageBody;
import net.minecraft.network.chat.SignedMessageChain;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import net.minecraft.util.Crypt;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ChatLine1165;
import org.kylebeep.legacyconnector.v1_18_2.migrate.OldChatPackets1182;
import org.kylebeep.legacyconnector.v1_20_1.migrate.GiveLines1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/**
 * Sends the line of an old chat packet: signed as the game signs the player's own, but without the events of a typed line, which the packet never passed
 * (a mod that cancels a typed line and sends another packet would be asked again without end).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerOldChat1182Mixin implements OldChatPackets1182.Sender {
    @Shadow private LastSeenMessagesTracker lastSeenMessages;
    @Shadow private SignedMessageChain.Encoder signedMessageEncoder;

    @Override
    public void legacyconnector$sendOldChat(String line) {
        ClientPacketListener connection = (ClientPacketListener) (Object) this;
        if (line.startsWith("/")) {
            ChatLine1165.asItIs(() -> connection.sendCommand(GiveLines1201.now(line.substring(1))));
            return;
        }
        Instant now = Instant.now();
        long salt = Crypt.SaltSupplier.getLong();
        LastSeenMessagesTracker.Update seen = lastSeenMessages.generateAndApplyUpdate();
        MessageSignature signature = signedMessageEncoder.pack(new SignedMessageBody(line, now, salt, seen.lastSeen()));
        connection.send(new ServerboundChatPacket(line, now, salt, signature, seen.update()));
    }
}
