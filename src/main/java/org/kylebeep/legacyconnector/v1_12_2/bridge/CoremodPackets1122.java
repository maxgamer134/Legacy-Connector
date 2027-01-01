package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.client.network.NetHandlerPlayClient;
import legacyconnector.v1_12_2.net.minecraft.network.NetHandlerPlayServer;
import legacyconnector.v1_12_2.net.minecraft.network.PacketBuffer;
import legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketCustomPayload;
import legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketCustomPayload;
import legacyconnector.v1_12_2.net.minecraftforge.fml.relauncher.Side;
import org.kylebeep.legacyconnector.core.network.LegacyBuffers;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites.Site;

/**
 * Coremod hooks at the start of 1.12.2's {@code processCustomPayload} (server) and {@code handleCustomPayload} (client). FML took the packets of the
 * channels registered with it before; what no mod registered came to these methods, where a hook may take it: true leaves the game's own handling out.
 * 1.7.10's are {@code CoremodSites.SERVER_PAYLOAD} and {@code CoremodSites.Client.CUSTOM_PAYLOAD}.
 */
public final class CoremodPackets1122 {
    private static final String FIRST = "#head-cancel", LOADED = "#cancel-after:aload 0",
            CHECKED = "#cancel-after:invokestatic net/minecraft/network/PacketThreadUtil.func_180031_a(Lnet/minecraft/network/Packet;Lnet/minecraft/network/INetHandler;Lnet/minecraft/util/IThreadListener;)V";
    private static final String FROM_CLIENT = "net/minecraft/network/NetHandlerPlayServer.func_147349_a(Lnet/minecraft/network/play/client/CPacketCustomPayload;)V",
            FROM_SERVER = "net/minecraft/client/network/NetHandlerPlayClient.func_147240_a(Lnet/minecraft/network/play/server/SPacketCustomPayload;)V";

    private CoremodPackets1122() {}

    /** Values: packet, net handler. */
    public static final Site SERVER = CoremodSites.site("custom payload (server)", new Class<?>[] {CPacketCustomPayload.class, NetHandlerPlayServer.class},
            FROM_CLIENT + FIRST, FROM_CLIENT + LOADED, FROM_CLIENT + CHECKED).returns(boolean.class);

    /** Whether a hook took the packet of a channel no mod registered. */
    public static boolean takes(String channel, byte[] data, Side side, Object handler) {
        if (side == Side.CLIENT) return Client.takes(channel, data, handler);
        return handler instanceof NetHandlerPlayServer && SERVER.active()
                && SERVER.cancels(new CPacketCustomPayload(channel, new PacketBuffer(LegacyBuffers.wrap(data))), handler);
    }

    public static void touch() {}

    /** Client classes, never loaded on a dedicated server. */
    public static final class Client {
        private Client() {}

        /** Values: packet, net handler. */
        public static final Site CLIENT = CoremodSites.site("custom payload (client)", new Class<?>[] {SPacketCustomPayload.class, NetHandlerPlayClient.class},
                FROM_SERVER + FIRST, FROM_SERVER + LOADED, FROM_SERVER + CHECKED).returns(boolean.class);

        static boolean takes(String channel, byte[] data, Object handler) {
            return handler instanceof NetHandlerPlayClient && CLIENT.active()
                    && CLIENT.cancels(new SPacketCustomPayload(channel, new PacketBuffer(LegacyBuffers.wrap(data))), handler);
        }

        public static void touch() {}
    }
}
