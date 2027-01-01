package org.kylebeep.legacyconnector.core.network;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * A message of an old mod on the network. A player whose game lacks the mod's channel can join and play, and so can a player with the mod on a server
 * without it: the old loaders wrote such a message to every connection and the other side ignored it. Here it is left out on a connection whose other side
 * lacks the channel, with one line in the log for each channel.
 */
public interface OldModPayload {
    /** The channel as the log names it. */
    String shownChannel();

    /** Whether the packet is a message of an old mod and the other side of the connection lacks its channel. Every other packet answers at the type checks. */
    static boolean leftOut(Packet<?> packet, Connection connection, ConnectionProtocol protocol) {
        CustomPacketPayload payload = packet instanceof ClientboundCustomPayloadPacket toClient ? toClient.payload()
                : packet instanceof ServerboundCustomPayloadPacket toServer ? toServer.payload() : null;
        if (!(payload instanceof OldModPayload old)) return false;
        // a connection a mod made up, without a network behind it: nobody to ask
        if (connection == null || connection.channel() == null || NetworkRegistry.hasChannel(connection, protocol, payload.type().id())) return false;
        LeftOut.tell(connection, old.shownChannel());
        return true;
    }

    /** One line for each channel and connection, a bounded number of them. */
    final class LeftOut {
        private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
        private static final Map<Connection, PeerNames> TOLD = new WeakHashMap<>();

        private LeftOut() {}

        static boolean tell(Connection connection, String channel) {
            PeerNames told;
            synchronized (TOLD) {
                told = TOLD.computeIfAbsent(connection, c -> new PeerNames());
            }
            if (!told.first(channel)) return false;
            if (connection.getPacketListener() instanceof ServerGamePacketListenerImpl player) {
                LOG.info("The game of {} has no channel {}: messages on it are not sent to them", player.player.getScoreboardName(), PeerNames.shown(channel));
            } else {
                LOG.info("The other side of the connection has no channel {}: messages on it are not sent", PeerNames.shown(channel));
            }
            return true;
        }
    }
}
