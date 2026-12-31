package legacyconnector.v1_7_10.net.minecraft.network;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.network.Connection;

/**
 * A network connection, as a view over the modern {@link Connection}: one per connection, so mods can key state by it
 * (FML's {@code NetworkDispatcher.get}). Mods also subclass it for fake players' connections (CoFH, EnderIO), which
 * have no modern connection behind them.
 */
public class NetworkManager {
    public static final NetworkManager MCC_DUMMY = new NetworkManager();
    private static final Map<Connection, NetworkManager> BY_CONNECTION = java.util.Collections.synchronizedMap(new WeakHashMap<>());

    static {
        // perf.sweepDeadViews: a view holds its connection (and through its listener the player, or the client level)
        if (org.kylebeep.legacyconnector.core.ViewLiveness.sweepDeadViews()) {
            org.kylebeep.legacyconnector.core.ViewSweeper.register("1.7.10 connection", BY_CONNECTION,
                    org.kylebeep.legacyconnector.core.ViewLiveness::connectionGone);
        }
    }

    public static final org.apache.logging.log4j.Marker logMarkerNetwork = org.apache.logging.log4j.MarkerManager.getMarker("NETWORK");
    public static final org.apache.logging.log4j.Marker logMarkerPackets = org.apache.logging.log4j.MarkerManager.getMarker("NETWORK_PACKETS").addParents(logMarkerNetwork);
    public static final org.apache.logging.log4j.Marker logMarkerStat = org.apache.logging.log4j.MarkerManager.getMarker("NETWORK_STAT").addParents(logMarkerNetwork);
    /** The packet sizes (see {@link NetworkStatistics}). */
    public static final NetworkStatistics STATISTICS = new NetworkStatistics();

    private final Connection mcc$connection;
    /** A mod opened this connection itself ({@link #provideLanClient}): its packets go there, not to the game's server. */
    private boolean mcc$own;
    /** Whether this is the client's end of the connection. */
    public boolean isClientSide;
    /** The connection's Netty channel (null for fake connections). */
    public io.netty.channel.Channel channel;
    private INetHandler mcc$netHandler;
    /** The 1.6.4 manager over this connection; it holds this object, so it lives here and in no map. Guarded by this object. */
    public Object mcc$manager164;
    private legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher mcc$dispatcher;

    public NetworkManager() {
        this(false);
    }

    public NetworkManager(boolean isClientSide) {
        this.isClientSide = isClientSide;
        this.mcc$connection = null;
    }

    private NetworkManager(Connection connection) {
        this.mcc$connection = connection;
        this.isClientSide = connection.getReceiving() == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND;
        this.channel = connection.channel();
        org.kylebeep.legacyconnector.core.network.FmlPipeline.ensure(this.channel);
    }

    /** The legacy view of a modern connection (always the same object for one connection). */
    public static NetworkManager mcc$of(Connection connection) {
        if (connection == null) return MCC_DUMMY;
        return BY_CONNECTION.computeIfAbsent(connection, NetworkManager::new);
    }

    public Connection mcc$connection() {
        return mcc$connection;
    }

    /** The player on the other end of a server-side connection, or null. */
    public net.minecraft.server.level.ServerPlayer mcc$player() {
        if (mcc$connection != null && mcc$connection.getPacketListener() instanceof net.minecraft.server.network.ServerGamePacketListenerImpl l) return l.player;
        return null;
    }

    /** FML's dispatcher of this connection (made on first use; also set as the channel's {@code FML_DISPATCHER} attribute). */
    public synchronized legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher mcc$dispatcher() {
        if (mcc$dispatcher == null) {
            mcc$dispatcher = new legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher(this);
            if (channel != null) {
                try {
                    channel.attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.IS_LOCAL).set(isLocalChannel());
                    channel.attr(legacyconnector.v1_7_10.cpw.mods.fml.common.network.handshake.NetworkDispatcher.FML_DISPATCHER).set(mcc$dispatcher);
                } catch (RuntimeException ignored) {
                    // a closed channel
                }
            }
        }
        return mcc$dispatcher;
    }

    public boolean isLocalChannel() {
        return mcc$connection != null && mcc$connection.isMemoryConnection();
    }

    public boolean isChannelOpen() {
        return mcc$connection == null || mcc$connection.isConnected();
    }

    public java.net.SocketAddress getSocketAddress() {
        return mcc$connection == null ? null : mcc$connection.getRemoteAddress();
    }

    public io.netty.channel.Channel channel() {
        org.kylebeep.legacyconnector.core.network.FmlPipeline.ensure(channel); // a mod asks for it to add its own handler
        if (channel != null) mcc$dispatcher(); // or to read the dispatcher off it, as FML left it there when the connection opened
        return channel;
    }

    /** The legacy handler of this connection: the player's server handler, or the client's. */
    public INetHandler getNetHandler() {
        if (mcc$netHandler != null) return mcc$netHandler;
        var player = mcc$player();
        if (player != null) {
            return legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.mcc$get$playerNetServerHandler((legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP)
                    org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(player));
        }
        if (isClientSide) return legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE;
        return null;
    }

    public void setNetHandler(INetHandler handler) {
        this.mcc$netHandler = handler;
    }

    /** Sends a packet to the other end (fake connections drop it). */
    /** Sends the packet; the listeners are told on the connection's thread once it is on its way (closing the connection after a message). */
    @SuppressWarnings("unchecked")
    public void scheduleOutboundPacket(Packet packet, io.netty.util.concurrent.GenericFutureListener... listeners) {
        if (packet == null || mcc$connection == null) return;
        if (mcc$own) {
            mcc$sendOwn(packet);
        } else if (isClientSide) {
            legacyconnector.v1_7_10.net.minecraft.client.network.NetHandlerPlayClient.INSTANCE.addToSendQueue(packet);
        } else if (getNetHandler() instanceof NetHandlerPlayServer server) {
            server.sendPacket(packet);
        }
        if (listeners == null || listeners.length == 0 || channel == null) return;
        channel.eventLoop().execute(() -> { // behind the packet, which this thread writes too
            for (io.netty.util.concurrent.GenericFutureListener listener : listeners) if (listener != null) channel.newSucceededFuture().addListener(listener);
        });
    }

    /** One tick of the connection: the game ticks its own; one a mod opened hands over what came in and tells its handler when it ended. */
    public void processReceivedPackets() {
        if (!mcc$own) return;
        mcc$connection.tick();
        if (mcc$netHandler != null) mcc$netHandler.onNetworkTick();
        if (!mcc$connection.isConnected()) mcc$connection.handleDisconnection();
    }

    /**
     * Opens a client connection to a server (1.7.10: the server list ping, a mod's own {@code /ping}): the modern connection, connected before this returns
     * (it throws when the server cannot be reached, as in 1.7.10). The mod then sets its handler and sends the handshake.
     */
    public static NetworkManager provideLanClient(java.net.InetAddress address, int port) {
        NetworkManager out = mcc$of(Connection.connectToServer(new java.net.InetSocketAddress(address, port), false, null));
        out.mcc$own = true;
        return out;
    }

    /** A packet on a connection a mod opened: the status handshake, the status question and the ping, which the modern server answers. */
    private void mcc$sendOwn(Packet packet) {
        if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.handshake.client.C00Handshake handshake) {
            if (handshake.getRequestedState() == EnumConnectionState.STATUS) {
                mcc$connection.initiateServerboundStatusConnection(handshake.ip == null ? "" : handshake.ip, handshake.port, new StatusListener(this));
                if (mcc$netHandler != null) mcc$netHandler.onConnectionStateTransition(EnumConnectionState.HANDSHAKING, EnumConnectionState.STATUS);
            } else {
                logger.warn("A mod asked for a {} connection of its own; only status (ping) connections are opened for mods", handshake.getRequestedState());
            }
        } else if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.status.client.C00PacketServerQuery) {
            mcc$connection.send(net.minecraft.network.protocol.status.ServerboundStatusRequestPacket.INSTANCE);
        } else if (packet instanceof legacyconnector.v1_7_10.net.minecraft.network.status.client.C01PacketPing ping) {
            mcc$connection.send(new net.minecraft.network.protocol.ping.ServerboundPingRequestPacket(ping.getClientTime()));
        }
    }

    /** The modern status replies handed to the legacy status handler of a connection (on the network thread, as 1.7.10 did with these packets of priority). */
    private record StatusListener(NetworkManager manager) implements net.minecraft.network.protocol.status.ClientStatusPacketListener {
        private legacyconnector.v1_7_10.net.minecraft.network.status.INetHandlerStatusClient handler() {
            return manager.mcc$netHandler instanceof legacyconnector.v1_7_10.net.minecraft.network.status.INetHandlerStatusClient h ? h : null;
        }

        @Override
        public void handleStatusResponse(net.minecraft.network.protocol.status.ClientboundStatusResponsePacket packet) {
            var h = handler();
            if (h != null) h.handleServerInfo(legacyconnector.v1_7_10.net.minecraft.network.status.server.S00PacketServerInfo.mcc$of(packet.status()));
        }

        @Override
        public void handlePongResponse(net.minecraft.network.protocol.ping.ClientboundPongResponsePacket packet) {
            var h = handler();
            if (h != null) h.handlePong(new legacyconnector.v1_7_10.net.minecraft.network.status.server.S01PacketPong(packet.time()));
        }

        @Override
        public void onDisconnect(net.minecraft.network.DisconnectionDetails details) {
            if (manager.mcc$netHandler != null) manager.mcc$netHandler.onDisconnect(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(details.reason()));
        }

        @Override
        public boolean isAcceptingMessages() {
            return manager.mcc$connection.isConnected();
        }
    }

    public void closeChannel(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent message) {
        if (mcc$connection != null) {
            mcc$connection.disconnect(message == null ? net.minecraft.network.chat.Component.empty() : message.mcc$toModern());
        }
    }

    /** The reason the connection ended; null while it is open. */
    public legacyconnector.v1_7_10.net.minecraft.util.IChatComponent getExitMessage() {
        var ended = mcc$connection == null ? null : mcc$connection.getDisconnectionDetails();
        return ended == null ? null : legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(ended.reason());
    }

    public void disableAutoRead() {
        if (channel != null) channel.config().setAutoRead(false);
    }

    private static final org.apache.logging.log4j.Logger logger = org.apache.logging.log4j.LogManager.getLogger();
}
