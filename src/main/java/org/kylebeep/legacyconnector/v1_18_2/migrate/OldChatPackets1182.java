package org.kylebeep.legacyconnector.v1_18_2.migrate;

import java.time.Instant;
import java.util.BitSet;
import java.util.Collections;
import java.util.Set;
import net.minecraft.network.chat.LastSeenMessages;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundChatPacket;
import org.apache.commons.lang3.StringUtils;

/**
 * {@code new ServerboundChatPacket(message)}: up to 1.18.2 this packet was the text alone, a command when it began with a slash. 1.19 signs chat and sends
 * commands with a packet of their own. The packet a mod builds is remembered, and the client's connection sends what the player's own line would have
 * been in its place ({@code ClientConnectionOldChat1182Mixin}); sent another way it goes out unsigned.
 */
public final class OldChatPackets1182 {
    /** By identity: two packets of one text are equal records. */
    private static final Set<Object> OLD = Collections.newSetFromMap(new com.google.common.collect.MapMaker().weakKeys().makeMap());

    private OldChatPackets1182() {}

    /** The client's connection, as the mixin makes it. */
    public interface Sender {
        void legacyconnector$sendOldChat(String line);
    }

    public static ServerboundChatPacket packet(String message) {
        String text = message.length() > 256 ? message.substring(0, 256) : message;
        ServerboundChatPacket packet = new ServerboundChatPacket(text, Instant.now(), 0L, null, new LastSeenMessages.Update(0, new BitSet(20)));
        OLD.add(packet);
        return packet;
    }

    /** The line of a packet a mod built this way, null for any other packet; asked once, when it is sent. The server took the text with single spaces. */
    public static String line(Packet<?> packet) {
        return packet instanceof ServerboundChatPacket chat && OLD.remove(packet) ? StringUtils.normalizeSpace(chat.message()) : null;
    }
}
