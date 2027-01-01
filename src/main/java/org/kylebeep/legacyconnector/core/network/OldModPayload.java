package org.kylebeep.legacyconnector.core.network;

import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * A message of an old mod on the network. A player whose game lacks the mod's channel can join and play: the old loaders wrote such a message to every
 * connection and that game ignored it, while NeoForge's send refuses it with an exception in the code of the mod. Here the message is left out for that
 * player alone and reaches the others.
 */
public interface OldModPayload {
    /** Whether the packet is a message of an old mod and this player's game lacks its channel. Every other packet answers at the type check. */
    static boolean leftOut(Packet<?> packet, Connection connection, ConnectionProtocol protocol) {
        if (!(packet instanceof ClientboundCustomPayloadPacket custom) || !(custom.payload() instanceof OldModPayload)) return false;
        CustomPacketPayload payload = custom.payload();
        ResourceLocation id = payload.type().id();
        // made up by a mod, without a network behind it: nobody to ask
        if (connection == null || connection.channel() == null || NetworkRegistry.hasChannel(connection, protocol, id)) return false;
        LeftOut.tell(connection, id);
        return true;
    }

    /** One quiet line for each channel and connection. */
    final class LeftOut {
        private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector");
        private static final Map<Connection, Set<ResourceLocation>> TOLD = new WeakHashMap<>();

        private LeftOut() {}

        static boolean tell(Connection connection, ResourceLocation id) {
            boolean first;
            synchronized (TOLD) {
                first = TOLD.computeIfAbsent(connection, c -> ConcurrentHashMap.newKeySet()).add(id);
            }
            if (first) LOG.debug("The game of a player lacks the channel {}: its messages are left out for them", id);
            return first;
        }
    }
}
