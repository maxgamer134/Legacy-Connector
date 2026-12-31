package legacyconnector.v1_7_10.net.minecraft.client.network;

/** Client connection handle; legacy handlers mostly ignore it and use Minecraft.getMinecraft(). */
public class NetHandlerPlayClient implements legacyconnector.v1_7_10.net.minecraft.network.play.INetHandlerPlayClient {
    public static final NetHandlerPlayClient INSTANCE = new NetHandlerPlayClient();

    /** Phantom: the players on the server, as tab list entries (redirected to {@link #mcc$get$playerInfoList}). */
    @Deprecated
    public java.util.List playerInfoList;
    /** Phantom: the same entries by player name (redirected to {@link #mcc$get$playerInfoMap}). */
    @Deprecated
    public java.util.Map playerInfoMap;

    /** Phantom: the connection's client-side saved data (redirected to {@link #mcc$get$mapStorageOrigin}); Mystcraft keeps its client ages there. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage mapStorageOrigin;

    private static legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage clientStorage;

    public NetHandlerPlayClient() {
    }

    /** The saved data of the current connection: in memory, a new one for every connection (1.7.10 made one per handler; see {@link #mcc$connectionClosed}). */
    public static synchronized legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage mcc$get$mapStorageOrigin(NetHandlerPlayClient handler) {
        if (clientStorage == null) {
            clientStorage = new legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage((legacyconnector.v1_7_10.net.minecraft.world.storage.ISaveHandler) null);
        }
        return clientStorage;
    }

    /** The client left its server: the next connection starts with empty client-side saved data. */
    public static synchronized void mcc$connectionClosed() {
        clientStorage = null;
        players = new PlayerInfos();
        playersOf.clear();
    }

    public static void mcc$set$mapStorageOrigin(NetHandlerPlayClient handler, legacyconnector.v1_7_10.net.minecraft.world.storage.MapStorage storage) {
        // one per connection, owned by the layer
    }

    /** A handler a mod makes for a client world of its own (fake worlds); it talks to the game's real connection. */
    public NetHandlerPlayClient(legacyconnector.v1_7_10.net.minecraft.client.Minecraft mc, legacyconnector.v1_7_10.net.minecraft.client.gui.GuiScreen screen,
            legacyconnector.v1_7_10.net.minecraft.network.NetworkManager manager) {
    }

    /** Queues a packet for the server: custom-channel packets go through the channel bridge, vanilla ones as their modern equivalent. */
    public void addToSendQueue(legacyconnector.v1_7_10.net.minecraft.network.Packet packet) {
        if (packet instanceof legacyconnector.v1_7_10.cpw.mods.fml.common.network.internal.FMLProxyPacket fml) {
            org.kylebeep.legacyconnector.v1_7_10.bridge.FmlChannelBridge.send(fml,
                    legacyconnector.v1_7_10.cpw.mods.fml.common.network.FMLOutboundHandler.OutboundTarget.TOSERVER, null);
        } else if (packet != null) {
            // while a click runs: after the client's own packet, as 1.7.10 ordered them
            if (!org.kylebeep.legacyconnector.core.AfterClick.later(packet::mcc$sendToServer)) packet.mcc$sendToServer();
        }
    }

    @Override
    public legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer getPlayer() {
        var mc = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$thePlayer(mc);
    }

    /** The connection to the server. */
    public legacyconnector.v1_7_10.net.minecraft.network.NetworkManager getNetworkManager() {
        return org.kylebeep.legacyconnector.v1_7_10.client.ClientNetwork1710.manager();
    }

    /** The server ended the connection (mods call it to drop the player with their reason after a failed handshake). */
    @Override
    public void handleDisconnect(legacyconnector.v1_7_10.net.minecraft.network.play.server.S40PacketDisconnect packet) {
        var manager = getNetworkManager();
        if (manager != null) manager.closeChannel(packet == null ? null : packet.func_149165_c());
    }

    /** The players the server lists, with their ping, in the order they came: one list a mod may keep and put entries of its own in, as the old client's. */
    public static java.util.List mcc$get$playerInfoList(NetHandlerPlayClient handler) {
        return PLAYER_LIST;
    }

    private static final org.kylebeep.legacyconnector.core.GameList<legacyconnector.v1_7_10.net.minecraft.client.gui.GuiPlayerInfo> PLAYER_LIST =
            new org.kylebeep.legacyconnector.core.GameList<>(() -> mcc$players().list, NetHandlerPlayClient::mcc$tick);

    /** Asked of the client's level itself: handed on as a {@code Level} it would be loaded with this class, which a dedicated server refuses. */
    private static long mcc$tick() {
        var level = net.minecraft.client.Minecraft.getInstance().level;
        return level == null ? 0L : level.getGameTime();
    }

    /** The same entries by player name (redirected from {@link #playerInfoMap}). */
    public static java.util.Map mcc$get$playerInfoMap(NetHandlerPlayClient handler) {
        return mcc$players().map;
    }

    public static void mcc$set$playerInfoMap(NetHandlerPlayClient handler, java.util.Map map) {
        // the server owns the player list
    }

    private static PlayerInfos players = new PlayerInfos();
    private static java.lang.ref.WeakReference<Object> playersOf = new java.lang.ref.WeakReference<>(null);

    private static synchronized PlayerInfos mcc$players() {
        var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
        if (playersOf.get() != connection) {
            players = new PlayerInfos();
            playersOf = new java.lang.ref.WeakReference<>(connection);
        }
        if (connection != null) {
            var online = new java.util.LinkedHashMap<String, Integer>();
            for (var info : connection.getListedOnlinePlayers()) online.put(info.getProfile().getName(), info.getLatency());
            players.update(online);
        }
        return players;
    }

    /** The entries of one connection. */
    static final class PlayerInfos {
        /** Another list when somebody joined or left: a walk over the one before goes on. */
        java.util.List<legacyconnector.v1_7_10.net.minecraft.client.gui.GuiPlayerInfo> list = new java.util.ArrayList<>();
        final java.util.Map<String, legacyconnector.v1_7_10.net.minecraft.client.gui.GuiPlayerInfo> map = new java.util.HashMap<>();
        private final java.util.Set<String> known = new java.util.HashSet<>();

        /** Takes in who is on the server now, by name with the ping, as 1.7.10 did from the server's packets. */
        void update(java.util.Map<String, Integer> online) {
            if (!known.equals(online.keySet())) list = new java.util.ArrayList<>(list);
            known.removeIf(name -> {
                if (online.containsKey(name)) return false;
                var gone = map.remove(name);
                if (gone != null) list.remove(gone);
                return true;
            });
            online.forEach((name, ping) -> {
                if (known.add(name) && !map.containsKey(name)) {
                    var entry = new legacyconnector.v1_7_10.net.minecraft.client.gui.GuiPlayerInfo(name);
                    map.put(name, entry);
                    list.add(entry);
                }
                var entry = map.get(name);
                if (entry != null) entry.responseTime = ping;
            });
        }
    }

    public static void mcc$set$playerInfoList(NetHandlerPlayClient handler, java.util.List list) {
        // the server owns the player list
    }

    private static ClientConnection connectionView;

    /**
     * 1.7.10 rebuilt the client world for the new dimension here. The modern client switches worlds when the server's own
     * respawn packet arrives (sent by the teleport that moved the player), so a respawn packet handled by a mod changes nothing.
     */
    public void handleRespawn(legacyconnector.v1_7_10.net.minecraft.network.play.server.S07PacketRespawn packet) {
    }

    /** A tile's description packet: mods hand their own to the handler (the game's reach the tile by themselves). */
    public void handleUpdateTileEntity(legacyconnector.v1_7_10.net.minecraft.network.play.server.S35PacketUpdateTileEntity packet) {
        var world = legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
        if (packet == null || world == null || !world.blockExists(packet.getX(), packet.getY(), packet.getZ())) return;
        var tile = world.getTileEntity(packet.getX(), packet.getY(), packet.getZ());
        if (tile == null) return;
        // 1.7.10 read the numbered types of its own tiles straight from the tag and gave every other packet to the tile
        if (packet.getTileEntityType() > 0 && packet.getNbtCompound() != null && tile.getClass().getName().startsWith("legacyconnector.")) tile.readFromNBT(packet.getNbtCompound());
        else tile.onDataPacket(getNetworkManager(), packet);
    }

    /** The modern connection behind the legacy network manager calls. */
    private static final class ClientConnection extends legacyconnector.v1_7_10.net.minecraft.network.NetworkManager {
        final net.minecraft.network.Connection modern;

        ClientConnection(net.minecraft.network.Connection modern) {
            this.modern = modern;
        }

        @Override
        public boolean isLocalChannel() {
            return modern.isMemoryConnection();
        }

        @Override
        public boolean isChannelOpen() {
            return modern.isConnected();
        }

        @Override
        public java.net.SocketAddress getSocketAddress() {
            return modern.getRemoteAddress();
        }

        @Override
        public io.netty.channel.Channel channel() {
            return modern.channel();
        }
    }

    /** Phantom: the game. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.Minecraft gameController;

    public static legacyconnector.v1_7_10.net.minecraft.client.Minecraft mcc$get$gameController(NetHandlerPlayClient e) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft();
    }

    /** Phantom: the client world. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient clientWorldController;

    public static legacyconnector.v1_7_10.net.minecraft.client.multiplayer.WorldClient mcc$get$clientWorldController(NetHandlerPlayClient e) {
        return legacyconnector.v1_7_10.net.minecraft.client.Minecraft.mcc$get$theWorld(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft());
    }

    /** Phantom: the connection to the server. */
    @Deprecated
    public legacyconnector.v1_7_10.net.minecraft.network.NetworkManager netManager;

    public static legacyconnector.v1_7_10.net.minecraft.network.NetworkManager mcc$get$netManager(NetHandlerPlayClient e) {
        return org.kylebeep.legacyconnector.v1_7_10.client.ClientNetwork1710.manager();
    }

    /** Phantom: whether the player has its place in the world. */
    @Deprecated
    public boolean doneLoadingTerrain;

    public static boolean mcc$get$doneLoadingTerrain(NetHandlerPlayClient e) {
        return net.minecraft.client.Minecraft.getInstance().player != null;
    }

    /** Phantom: the integrated server's limit; other servers no longer tell theirs (20, 1.7.10's default). */
    @Deprecated
    public int currentServerMaxPlayers;

    public static int mcc$get$currentServerMaxPlayers(NetHandlerPlayClient e) {
        var server = net.minecraft.client.Minecraft.getInstance().getSingleplayerServer();
        return server != null ? server.getMaxPlayers() : 20;
    }
}
