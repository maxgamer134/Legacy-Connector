package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.net.SocketAddress;
import legacyconnector.v1_6_4.net.minecraft.network.INetworkManager;
import legacyconnector.v1_6_4.net.minecraft.network.MemoryConnection;
import legacyconnector.v1_6_4.net.minecraft.network.TcpConnection;
import legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient;
import legacyconnector.v1_7_10.net.minecraft.network.INetHandler;
import legacyconnector.v1_7_10.net.minecraft.network.NetHandlerPlayServer;
import legacyconnector.v1_7_10.net.minecraft.network.NetworkManager;
import legacyconnector.v1_7_10.net.minecraft.network.Packet;

/**
 * A 1.6.4 {@link INetworkManager} over the 1.7.10 shim's connection and handler: one per connection, sending through its handler.
 * {@link #of} gives the kind of connection it is, {@code MemoryConnection} or {@code TcpConnection}: mods cast to them.
 */
public class Manager164 implements INetworkManager {
    private final NetworkManager connection;
    private INetHandler handler;

    protected Manager164(NetworkManager connection, INetHandler handler) {
        this.connection = connection;
        this.handler = handler;
    }

    /** The 1.7.10 connection this manager wraps (null or the dummy for a connection-less handler). */
    public NetworkManager mcc$connection() {
        return connection;
    }

    /** The manager of the connection {@code handler} belongs to. */
    public static Manager164 of(INetHandler handler) {
        NetworkManager connection = null;
        if (handler instanceof NetHandlerPlayServer s) connection = s.getNetworkManager();
        else if (handler instanceof NetHandlerPlayClient c) connection = c.getNetworkManager();
        return of(connection, handler);
    }

    public static Manager164 of(NetworkManager connection, INetHandler handler) {
        if (connection == null || connection == NetworkManager.MCC_DUMMY) return new Manager164(connection, handler);
        synchronized (connection) {
            Manager164 m = (Manager164) connection.mcc$manager164;
            if (m == null) {
                connection.mcc$manager164 = m = connection.isLocalChannel() ? new MemoryConnection(connection, handler) : new TcpConnection(connection, handler);
            }
            if (m.handler == null) m.handler = handler;
            return m;
        }
    }

    @Override
    public INetHandler getNetHandler() {
        return handler;
    }

    @Override
    public void setNetHandler(INetHandler handler) {
        this.handler = handler;
    }

    @Override
    public void addToSendQueue(Packet packet) {
        if (packet == null) return;
        if (handler instanceof NetHandlerPlayServer s) s.sendPacket(packet);
        else NetHandlerPlayClient.INSTANCE.addToSendQueue(packet);
    }

    @Override
    public void wakeThreads() {
    }

    @Override
    public void processReadPackets() {
    }

    @Override
    public SocketAddress getSocketAddress() {
        return connection == null ? null : connection.getSocketAddress();
    }

    @Override
    public void serverShutdown() {
        closeConnections();
    }

    @Override
    public int packetSize() {
        return 0;
    }

    @Override
    public void networkShutdown(String reason, Object... args) {
        if (connection != null) connection.closeChannel(new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(reason));
    }

    @Override
    public void closeConnections() {
        if (connection != null) connection.closeChannel(null);
    }
}
