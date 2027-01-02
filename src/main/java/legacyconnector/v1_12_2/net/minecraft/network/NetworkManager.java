package legacyconnector.v1_12_2.net.minecraft.network;

import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/** A connection: a view over the modern one (a fake player's is a modern connection that is never opened). */
public class NetworkManager extends io.netty.channel.SimpleChannelInboundHandler<Object> {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger();
    private final net.minecraft.network.Connection connection;

    /** The threads of the game's client connections, made on first use: the game's own groups. */
    public static final legacyconnector.v1_12_2.net.minecraft.util.LazyLoadBase<io.netty.channel.nio.NioEventLoopGroup> CLIENT_NIO_EVENTLOOP =
            mcc$lazy(net.minecraft.network.Connection.NETWORK_WORKER_GROUP);
    public static final legacyconnector.v1_12_2.net.minecraft.util.LazyLoadBase<io.netty.channel.epoll.EpollEventLoopGroup> CLIENT_EPOLL_EVENTLOOP =
            mcc$lazy(net.minecraft.network.Connection.NETWORK_EPOLL_WORKER_GROUP);
    /** 1.12's type; the game's group for connections inside the process is netty's newer one of the same base. */
    public static final legacyconnector.v1_12_2.net.minecraft.util.LazyLoadBase<io.netty.channel.DefaultEventLoopGroup> CLIENT_LOCAL_EVENTLOOP =
            mcc$lazy(net.minecraft.network.Connection.LOCAL_WORKER_GROUP);

    private static <T> legacyconnector.v1_12_2.net.minecraft.util.LazyLoadBase<T> mcc$lazy(java.util.function.Supplier<T> group) {
        return new legacyconnector.v1_12_2.net.minecraft.util.LazyLoadBase<>() {
            @Override
            protected T load() {
                return group.get();
            }
        };
    }

    public NetworkManager(EnumPacketDirection packetDirection) {
        this(new net.minecraft.network.Connection(packetDirection.mcc$modern()));
    }

    protected NetworkManager(net.minecraft.network.Connection connection) {
        this.connection = connection;
    }

    public static NetworkManager mcc$of(net.minecraft.network.Connection connection) {
        return connection == null ? null : new NetworkManager(connection);
    }

    public net.minecraft.network.Connection mcc$modern() {
        return connection;
    }

    /**
     * Opens a client connection to a server (1.12.2: the server list ping, a mod's own {@code /ping}): the modern connection, connected
     * before this returns (it throws when the server cannot be reached, as in 1.12.2). The mod then sets its handler and sends the
     * handshake, which starts the modern handshake into the state the mod asks for ({@link #sendPacket}).
     */
    public static NetworkManager createNetworkManagerAndConnect(java.net.InetAddress address, int serverPort, boolean useNativeTransport) {
        var connection = net.minecraft.network.Connection.connectToServer(new java.net.InetSocketAddress(address, serverPort), useNativeTransport, null);
        return new NetworkManager(connection);
    }

    /** The handshake on a connection a mod opened: the status handshake hands the server's replies to the mod's status handler. */
    private void mcc$handshake(legacyconnector.v1_12_2.net.minecraft.network.handshake.client.C00Handshake handshake) {
        if (handshake.getRequestedState() != EnumConnectionState.STATUS) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Network").warn(
                    "A mod asked for a {} connection of its own; only status (ping) connections are opened for mods", handshake.getRequestedState());
            return;
        }
        String host = handshake.mcc$ip() == null ? "" : handshake.mcc$ip();
        connection.initiateServerboundStatusConnection(host, handshake.mcc$port(), new StatusListener(this));
    }

    /** The modern status replies handed to the legacy status handler of a connection (on the network thread, as 1.12.2 did). */
    private record StatusListener(NetworkManager manager) implements net.minecraft.network.protocol.status.ClientStatusPacketListener {
        private legacyconnector.v1_12_2.net.minecraft.network.status.INetHandlerStatusClient handler() {
            return manager.mcc$handler instanceof legacyconnector.v1_12_2.net.minecraft.network.status.INetHandlerStatusClient h ? h : null;
        }

        @Override
        public void handleStatusResponse(net.minecraft.network.protocol.status.ClientboundStatusResponsePacket packet) {
            var h = handler();
            if (h != null) h.handleServerInfo(legacyconnector.v1_12_2.net.minecraft.network.status.server.SPacketServerInfo.mcc$of(packet.status()));
        }

        @Override
        public void handlePongResponse(net.minecraft.network.protocol.ping.ClientboundPongResponsePacket packet) {
            var h = handler();
            if (h != null) h.handlePong(new legacyconnector.v1_12_2.net.minecraft.network.status.server.SPacketPong(packet.time()));
        }

        @Override
        public void onDisconnect(net.minecraft.network.DisconnectionDetails details) {
            var h = manager.mcc$handler;
            manager.mcc$told = true;
            if (h != null) h.onDisconnect(new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(details.reason().getString()));
        }

        @Override
        public boolean isAcceptingMessages() {
            return manager.connection.isConnected();
        }
    }

    public void sendPacket(Packet<?> packetIn) {
        if (packetIn instanceof legacyconnector.v1_12_2.net.minecraft.network.handshake.client.C00Handshake handshake) {
            mcc$handshake(handshake);
            return;
        }
        var modern = packetIn == null ? null : packetIn.mcc$modern();
        if (modern != null && connection.isConnected()
                && !org.kylebeep.legacyconnector.core.AfterClick.later(() -> connection.send(modern))) connection.send(modern);
    }

    /** 1.12 send with completion listeners: told on the connection's thread once the packet is on its way (closing the connection after a message). */
    @SafeVarargs
    public final void sendPacket(Packet<?> packetIn, io.netty.util.concurrent.GenericFutureListener<? extends io.netty.util.concurrent.Future<? super Void>> listener,
            io.netty.util.concurrent.GenericFutureListener<? extends io.netty.util.concurrent.Future<? super Void>>... listeners) {
        sendPacket(packetIn);
        var channel = channel();
        if (channel == null) return;
        channel.eventLoop().execute(() -> { // behind the packet, which this thread writes too
            var sent = channel.newSucceededFuture();
            if (listener != null) sent.addListener(listener);
            if (listeners != null) for (var other : listeners) if (other != null) sent.addListener(other);
        });
    }

    public java.net.SocketAddress getRemoteAddress() {
        return connection.getRemoteAddress();
    }

    public void closeChannel(ITextComponent message) {
        connection.disconnect(message == null ? net.minecraft.network.chat.Component.empty() : message.mcc$modern());
    }

    public boolean isLocalChannel() {
        return connection.isMemoryConnection();
    }

    public boolean isChannelOpen() {
        return connection.isConnected();
    }

    public boolean hasNoChannel() {
        return connection.channel() == null;
    }

    public io.netty.channel.Channel channel() {
        var channel = connection.channel();
        org.kylebeep.legacyconnector.core.network.FmlPipeline.ensure(channel); // a mod asks for it to add its own handler
        // or to read the dispatcher off it, as FML left it there when the connection opened
        legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.handshake.NetworkDispatcher.mcc$attach(this, channel);
        return channel;
    }

    /** Phantom: whether the connection is encrypted ({@link #mcc$get$isEncrypted}). */
    @Deprecated
    private boolean isEncrypted;
    private static final org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122 MCC$ENCRYPTED =
            new org.kylebeep.legacyconnector.v1_12_2.entity.ModernField1122(net.minecraft.network.Connection.class, "encrypted");

    public static boolean mcc$get$isEncrypted(NetworkManager m) {
        return m.connection.isEncrypted();
    }

    /** Only the mark (the lock in the player list): the ciphers sit in the connection's pipeline. */
    public static void mcc$set$isEncrypted(NetworkManager m, boolean value) {
        MCC$ENCRYPTED.setBoolean(m.connection, value);
    }

    public boolean isEncrypted() {
        return connection.isEncrypted();
    }

    public void disableAutoRead() {
        if (connection.channel() != null) connection.channel().config().setAutoRead(false);
    }


    private INetHandler mcc$handler;

    public EnumPacketDirection getDirection() {
        return connection.getReceiving() == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND ? EnumPacketDirection.CLIENTBOUND
                : EnumPacketDirection.SERVERBOUND;
    }

    public void setNetHandler(INetHandler handler) {
        this.mcc$handler = handler;
    }

    /**
     * The legacy handler of this connection. {@link #mcc$of} makes a new view for each call, so a handler set on another view is not
     * seen here: without one, the server end answers its player's handler and the client end the client's, as in 1.12.
     */
    public INetHandler getNetHandler() {
        if (mcc$handler != null) return mcc$handler;
        if (connection.getPacketListener() instanceof net.minecraft.server.network.ServerGamePacketListenerImpl l && l.player != null) {
            return legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP.mcc$get$connection(
                    (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP) org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122.wrap(l.player));
        }
        if (connection.getReceiving() == net.minecraft.network.protocol.PacketFlow.CLIENTBOUND) {
            return legacyconnector.v1_12_2.net.minecraftforge.fml.common.network.simpleimpl.MessageContext.clientHandler();
        }
        return null;
    }

    /** The modern connection handles its own packets; nothing is queued here. */
    public void processReceivedPackets() {
    }

    /** The channel attribute 1.12 kept the connection state in. */
    public static final io.netty.util.AttributeKey<EnumConnectionState> PROTOCOL_ATTRIBUTE_KEY = io.netty.util.AttributeKey.valueOf("legacy_protocol");

    /** The game switches the connection's protocol itself; the requested state is only remembered on the channel. */
    public void setConnectionState(EnumConnectionState state) {
        var ch = channel();
        if (ch != null) ch.attr(PROTOCOL_ATTRIBUTE_KEY).set(state);
    }

    // ---- netty handler surface (1.12's manager is a SimpleChannelInboundHandler; the modern connection owns the pipeline, this one is in none)

    /** Nothing arrives here: what netty hands a manager a mod put into a pipeline of its own ends here, as in one without a handler. */
    @Override
    protected void channelRead0(io.netty.channel.ChannelHandlerContext context, Object packet) {
    }

    public void channelActive(io.netty.channel.ChannelHandlerContext context) {
    }

    public void channelInactive(io.netty.channel.ChannelHandlerContext context) {
    }

    public void exceptionCaught(io.netty.channel.ChannelHandlerContext context, Throwable throwable) {
    }

    /** Sets the compression threshold of the connection (-1 turns compression off). */
    public void setCompressionThreshold(int threshold) {
        if (connection.channel() != null && connection.isConnected()) connection.setupCompression(threshold, false);
    }

    /** Encryption is negotiated by the modern login; a mod enabling it by hand has nothing left to do. */
    public void enableEncryption(javax.crypto.SecretKey key) {
    }

    /** Handles a lost connection: the modern connection closes itself and tells its listener. */
    public void handleDisconnection() {
        connection.handleDisconnection();
        // a handler a mod set on this manager is no listener of the game's connection: it is told here, once, as 1.12.2 told its one handler
        var channel = connection.channel();
        if (mcc$handler == null || mcc$told || channel == null || channel.isOpen()) return;
        mcc$told = true;
        var reason = getExitMessage();
        mcc$handler.onDisconnect(reason != null ? reason : new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation("multiplayer.disconnect.generic"));
    }

    private boolean mcc$told;

    /** The reason the connection ended; null while it is open or when none was given. */
    public legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent getExitMessage() {
        var ended = connection.getDisconnectionDetails();
        return ended == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Texts1122.legacy(ended.reason());
    }

    // ---- gap batch (kept together at the end)

    /** Phantom: the netty channel (redirected to {@link #mcc$get$channel}). */
    @Deprecated
    public io.netty.channel.Channel channel;

    public static io.netty.channel.Channel mcc$get$channel(NetworkManager m) {
        return m.channel();
    }
}
