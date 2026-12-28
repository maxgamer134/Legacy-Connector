package legacyconnector.v1_12_2.net.minecraft.network;

import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;

/** A player's connection on the server: a view over the modern player's connection. */
public class NetHandlerPlayServer implements legacyconnector.v1_12_2.net.minecraft.network.play.INetHandlerPlayServer {
    public EntityPlayerMP player;

    /** Phantom: the server the connection belongs to (redirected to {@link #mcc$get$server}). */
    @Deprecated
    public legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server;

    public static legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer mcc$get$server(NetHandlerPlayServer h) {
        return legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer.mcc$instance();
    }

    /** Phantom fields: accesses are redirected to the accessors below. */
    @Deprecated
    public NetworkManager netManager;
    @Deprecated
    public int floatingTickCount;

    /** Phantom fields: the tick counters of the 1.12 handler; they follow the server tick count. */
    @Deprecated
    public int networkTickCount;
    @Deprecated
    public int lastPositionUpdate;

    public static int mcc$get$networkTickCount(NetHandlerPlayServer h) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? 0 : server.getTickCount();
    }

    public static void mcc$set$networkTickCount(NetHandlerPlayServer h, int value) {
    }

    public static int mcc$get$lastPositionUpdate(NetHandlerPlayServer h) {
        return mcc$get$networkTickCount(h);
    }

    public static void mcc$set$lastPositionUpdate(NetHandlerPlayServer h, int value) {
    }

    public NetHandlerPlayServer(EntityPlayerMP player) {
        this.player = player;
    }

    private net.minecraft.server.network.ServerGamePacketListenerImpl modern() {
        var p = player == null ? null : player.mcc$serverPlayer();
        return p == null ? null : p.connection;
    }

    public static NetworkManager mcc$get$netManager(NetHandlerPlayServer h) {
        return h.getNetworkManager();
    }

    private static java.lang.reflect.Field aboveGround;

    /** A chat line or command as if the player had typed it (mods hand their own chat packet over here). */
    @Override
    public void processChatMessage(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketChatMessage packet) {
        var m = modern();
        if (m != null) org.kylebeep.legacyconnector.core.TypedChat.process(m.player, packet.getMessage());
    }

    /** A packet a mod hands over as if the player had sent it is handled as the modern packet it describes, on the server thread. */
    @SuppressWarnings("unchecked")
    private void mcc$handle(Packet<?> packet) {
        var m = modern();
        if (m == null) return;
        if (!m.player.level().getServer().isSameThread()) {
            m.player.level().getServer().execute(() -> mcc$handle(packet));
            return;
        }
        var described = packet.mcc$modern();
        if (described != null) ((net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ServerGamePacketListener>) described).handle(m);
    }

    @Override
    public void processUseEntity(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketUseEntity packet) {
        var m = modern();
        if (m == null) return;
        if (!m.player.level().getServer().isSameThread()) {
            m.player.level().getServer().execute(() -> processUseEntity(packet));
            return;
        }
        var described = packet.mcc$modern(m.player.isShiftKeyDown()); // the modern packet sets the player's sneaking, 1.12.2's did not touch it
        if (described != null) described.handle(m);
    }

    @Override
    public void handleAnimation(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketAnimation packet) {
        mcc$handle(packet);
    }

    @Override
    public void processClickWindow(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketClickWindow packet) {
        mcc$handle(packet);
    }

    @Override
    public void processClientSettings(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketClientSettings packet) {
        var m = modern();
        if (m == null) return;
        // keeps the player's settings 1.12.2's packet does not know (text filtering, being listed)
        if (m.player.level().getServer().isSameThread()) player.handleClientSettings(packet);
        else m.player.level().getServer().execute(() -> player.handleClientSettings(packet));
    }

    private static java.lang.reflect.Field aboveGroundField() throws ReflectiveOperationException {
        if (aboveGround == null) {
            java.lang.reflect.Field f = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField("aboveGroundTickCount");
            f.setAccessible(true);
            aboveGround = f;
        }
        return aboveGround;
    }

    /** How long the player has been in the air without flying (the server kicks for flying at 80). */
    public static int mcc$get$floatingTickCount(NetHandlerPlayServer h) {
        var m = h.modern();
        try {
            return m == null ? 0 : aboveGroundField().getInt(m);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return 0;
        }
    }

    public static void mcc$set$floatingTickCount(NetHandlerPlayServer h, int value) {
        var m = h.modern();
        try {
            if (m != null) aboveGroundField().setInt(m, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the kick timer stays as it is
        }
    }

    /** Phantom fields of the flying kick (mods' flight clears them each tick): the modern handler's fields of the same meaning. */
    @Deprecated
    public boolean floating;
    @Deprecated
    public boolean vehicleFloating;
    @Deprecated
    public int vehicleFloatingTickCount;
    /** Phantom field: 1.12's chat spam counter (mods reset it so their own chat messages are not kicked). */
    @Deprecated
    public int chatSpamThresholdCount;

    // Optional, so a field this game version lacks is looked up once, not on every read
    private static final java.util.Map<String, java.util.Optional<java.lang.reflect.Field>> MODERN_FIELDS = new java.util.concurrent.ConcurrentHashMap<>();

    private static java.lang.reflect.Field modernField(String name) {
        return MODERN_FIELDS.computeIfAbsent(name, n -> {
            try {
                java.lang.reflect.Field f = net.minecraft.server.network.ServerGamePacketListenerImpl.class.getDeclaredField(n);
                f.setAccessible(true);
                return java.util.Optional.of(f);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    private Object modernGet(String name, Object fallback) {
        var m = modern();
        var f = modernField(name);
        try {
            return m == null || f == null ? fallback : f.get(m);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return fallback;
        }
    }

    private void modernSet(String name, Object value) {
        var m = modern();
        var f = modernField(name);
        try {
            if (m != null && f != null) f.set(m, value);
        } catch (ReflectiveOperationException | RuntimeException e) {
            // the kick state stays as it is
        }
    }

    public static boolean mcc$get$floating(NetHandlerPlayServer h) {
        return (Boolean) h.modernGet("clientIsFloating", Boolean.FALSE);
    }

    public static void mcc$set$floating(NetHandlerPlayServer h, boolean value) {
        h.modernSet("clientIsFloating", value);
    }

    public static boolean mcc$get$vehicleFloating(NetHandlerPlayServer h) {
        return (Boolean) h.modernGet("clientVehicleIsFloating", Boolean.FALSE);
    }

    public static void mcc$set$vehicleFloating(NetHandlerPlayServer h, boolean value) {
        h.modernSet("clientVehicleIsFloating", value);
    }

    public static int mcc$get$vehicleFloatingTickCount(NetHandlerPlayServer h) {
        return (Integer) h.modernGet("aboveGroundVehicleTickCount", 0);
    }

    public static void mcc$set$vehicleFloatingTickCount(NetHandlerPlayServer h, int value) {
        h.modernSet("aboveGroundVehicleTickCount", value);
    }

    /** The chat spam counter (kicked above 200; each message adds 20 and it drops by one a tick). */
    public static int mcc$get$chatSpamThresholdCount(NetHandlerPlayServer h) {
        return (Integer) h.modernGet("chatSpamTickCount", 0);
    }

    public static void mcc$set$chatSpamThresholdCount(NetHandlerPlayServer h, int value) {
        h.modernSet("chatSpamTickCount", value);
    }

    /** The manager a mod passed in (fake players' handlers), else none. */
    private NetworkManager mcc$manager;

    /** The handler mods build for their fake players: it becomes the player's {@code connection}. */
    public NetHandlerPlayServer(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server, NetworkManager networkManager, EntityPlayerMP player) {
        this(player);
        this.mcc$manager = networkManager;
        if (player != null) EntityPlayerMP.mcc$set$connection(player, this);
    }

    /** Resets the anti-cheat's last good position to where the player is (after a mod moved it). */
    public void captureCurrentPosition() {
        var m = modern();
        if (m != null) m.resetPosition();
    }

    public NetworkManager getNetworkManager() {
        if (mcc$manager != null) return mcc$manager;
        var m = modern();
        return m == null ? null : NetworkManager.mcc$of(m.getConnection());
    }

    /** Sends a vanilla packet a mod built, as the modern packet it describes. */
    public void sendPacket(Packet<?> packetIn) {
        var m = modern();
        if (m != null && packetIn instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketConfirmTransaction confirm && !confirm.wasAccepted()) {
            // the client of 1.12.2 answered a refused click at once and could click again; today's does not know the packet. In a later tick, as the answer came
            m.player.level().getServer().schedule(new net.minecraft.server.TickTask(m.player.level().getServer().getTickCount(), () -> processConfirmTransaction(
                    new legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketConfirmTransaction(confirm.getWindowId(), confirm.getActionNumber(), true))));
            return;
        }
        var packet = packetIn == null ? null : packetIn.mcc$modern();
        if (packet == null && m != null && packetIn instanceof legacyconnector.v1_12_2.net.minecraft.network.play.server.SPacketUpdateTileEntity te) {
            packet = te.mcc$modern(m.player.level());
        }
        if (m != null && packet != null) m.send(packet);
    }

    /** The number of the refused click of each window (private; Colossal Chests' own click packet writes it by reflection). */
    private final legacyconnector.v1_12_2.net.minecraft.util.IntHashMap<Short> pendingTransactions = new legacyconnector.v1_12_2.net.minecraft.util.IntHashMap<>();

    /** The client has seen that its click was refused: it may click again. */
    @Override
    public void processConfirmTransaction(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketConfirmTransaction packetIn) {
        if (player == null) return;
        var open = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$openContainer(player);
        if (open == null) return;
        Short number = pendingTransactions.lookup(open.windowId);
        if (number != null && packetIn.getUid() == number && open.windowId == packetIn.getWindowId() && !open.getCanCraft(player) && !player.isSpectator()) {
            open.setCanCraft(player, true);
        }
    }

    /** 1.11.2: the reason as plain text. */
    public void disconnect(String reason) {
        disconnect(new legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString(reason));
    }

    public void disconnect(ITextComponent textComponent) {
        var m = modern();
        if (m != null) m.disconnect(textComponent == null ? net.minecraft.network.chat.Component.empty() : textComponent.mcc$modern());
    }

    @Override
    public void onDisconnect(ITextComponent reason) {
        disconnect(reason);
    }

    public void setPlayerLocation(double x, double y, double z, float yaw, float pitch) {
        var m = modern();
        if (m != null) m.teleport(x, y, z, yaw, pitch);
    }

    /** {@code relativeSet} holds SPacketPlayerPosLook.EnumFlags: X, Y, Z, Y_ROT, X_ROT, the parts that are relative. */
    public void setPlayerLocation(double x, double y, double z, float yaw, float pitch, java.util.Set<?> relativeSet) {
        var m = modern();
        if (m == null) return;
        java.util.Set<net.minecraft.world.entity.Relative> relative = java.util.EnumSet.noneOf(net.minecraft.world.entity.Relative.class);
        if (relativeSet != null) {
            for (Object o : relativeSet) {
                if (o instanceof Enum<?> e) {
                    try {
                        relative.add(net.minecraft.world.entity.Relative.valueOf(e.name()));
                    } catch (IllegalArgumentException ignored) {
                        // not a movement flag
                    }
                }
            }
        }
        m.teleport(x, y, z, yaw, pitch, relative);
    }

    /** Handles a digging packet a mod builds for its player (as the game's player action). */
    public void processPlayerDigging(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketPlayerDigging packet) {
        var p = player == null ? null : player.mcc$serverPlayer();
        if (p == null || packet == null || p.connection == null) return;
        p.connection.handlePlayerAction(packet.mcc$modern());
    }

    /**
     * Ticks the connection by hand. A real player's connection is ticked by the server already (a second tick would double the keep-alive and
     * flying checks), so only the handler of a fake player, which nothing else ticks, runs.
     */
    public void update() {
        var p = player == null ? null : player.mcc$serverPlayer();
        if (p != null && p.connection != null && p instanceof net.neoforged.neoforge.common.util.FakePlayer) p.connection.tick();
    }

    /** Hands over a movement packet a mod builds for its player. */
    public void processPlayer(legacyconnector.v1_12_2.net.minecraft.network.play.client.CPacketPlayer packet) {
        var m = modern();
        if (m != null && packet != null && packet.mcc$modern() instanceof net.minecraft.network.protocol.game.ServerboundMovePlayerPacket move) m.handleMovePlayer(move);
    }

    /** Phantom fields, 1.8: the movement check's state under its old names; redirected to the accessors below. */
    @Deprecated
    public boolean hasMoved;
    @Deprecated
    public double lastPosX;
    @Deprecated
    public double lastPosY;
    @Deprecated
    public double lastPosZ;
    /** Unnamed in 1.8: the tick the server last put the player back or took its movement. */
    @Deprecated
    public int field_175090_f;
    @Deprecated
    public long lastSentPingPacket;

    /** False while the server waits for the client to confirm a teleport. */
    public static boolean mcc$get$hasMoved(NetHandlerPlayServer h) {
        return h.modernGet("awaitingPositionFromClient", null) == null;
    }

    /** False makes the server wait: a client that knows of no teleport gets one after a second, as in 1.8. */
    public static void mcc$set$hasMoved(NetHandlerPlayServer h, boolean moved) {
        h.modernSet("awaitingPositionFromClient",
                moved ? null : new net.minecraft.world.phys.Vec3(mcc$get$lastPosX(h), mcc$get$lastPosY(h), mcc$get$lastPosZ(h)));
    }

    public static double mcc$get$lastPosX(NetHandlerPlayServer h) {
        return (Double) h.modernGet("lastGoodX", 0.0D);
    }

    public static void mcc$set$lastPosX(NetHandlerPlayServer h, double v) {
        h.modernSet("lastGoodX", v);
    }

    public static double mcc$get$lastPosY(NetHandlerPlayServer h) {
        return (Double) h.modernGet("lastGoodY", 0.0D);
    }

    public static void mcc$set$lastPosY(NetHandlerPlayServer h, double v) {
        h.modernSet("lastGoodY", v);
    }

    public static double mcc$get$lastPosZ(NetHandlerPlayServer h) {
        return (Double) h.modernGet("lastGoodZ", 0.0D);
    }

    public static void mcc$set$lastPosZ(NetHandlerPlayServer h, double v) {
        h.modernSet("lastGoodZ", v);
    }

    /** The modern handler counts its own ticks, {@link #networkTickCount} answers the server's: the value is given in those. */
    public static int mcc$get$field_175090_f(NetHandlerPlayServer h) {
        return mcc$get$networkTickCount(h) - (Integer) h.modernGet("tickCount", 0) + (Integer) h.modernGet("awaitingTeleportTime", 0);
    }

    public static void mcc$set$field_175090_f(NetHandlerPlayServer h, int tick) {
        h.modernSet("awaitingTeleportTime", tick - mcc$get$networkTickCount(h) + (Integer) h.modernGet("tickCount", 0));
    }

    private static final java.lang.reflect.Field KEEP_ALIVE_TIME = keepAliveTime();

    private static java.lang.reflect.Field keepAliveTime() {
        try {
            var f = net.minecraft.server.network.ServerCommonPacketListenerImpl.class.getDeclaredField("keepAliveTime");
            f.setAccessible(true);
            return f;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** The tick the last keep-alive went out; the modern handler notes the time in milliseconds. */
    public static long mcc$get$lastSentPingPacket(NetHandlerPlayServer h) {
        var m = h.modern();
        long now = mcc$get$networkTickCount(h);
        try {
            return m == null || KEEP_ALIVE_TIME == null ? now : now - (net.minecraft.util.Util.getMillis() - KEEP_ALIVE_TIME.getLong(m)) / 50L;
        } catch (IllegalAccessException e) {
            return now;
        }
    }

    /** An old tick only made 1.8 send the next one at once; the modern handler would throw the player out for it, so it goes back 14 of its 15 seconds at most. */
    public static void mcc$set$lastSentPingPacket(NetHandlerPlayServer h, long tick) {
        var m = h.modern();
        long ago = Math.max(0L, Math.min(14_000L, (mcc$get$networkTickCount(h) - tick) * 50L));
        try {
            if (m != null && KEEP_ALIVE_TIME != null) KEEP_ALIVE_TIME.setLong(m, net.minecraft.util.Util.getMillis() - ago);
        } catch (IllegalAccessException e) {
            // the time stays
        }
    }

    /** Phantom fields: where the player stood when this tick's movement checks began (the modern handler's own). */
    @Deprecated
    public double firstGoodX;
    @Deprecated
    public double firstGoodY;
    @Deprecated
    public double firstGoodZ;

    public static double mcc$get$firstGoodX(NetHandlerPlayServer h) {
        return (Double) h.modernGet("firstGoodX", 0.0D);
    }

    public static void mcc$set$firstGoodX(NetHandlerPlayServer h, double v) {
        h.modernSet("firstGoodX", v);
    }

    public static double mcc$get$firstGoodY(NetHandlerPlayServer h) {
        return (Double) h.modernGet("firstGoodY", 0.0D);
    }

    public static void mcc$set$firstGoodY(NetHandlerPlayServer h, double v) {
        h.modernSet("firstGoodY", v);
    }

    public static double mcc$get$firstGoodZ(NetHandlerPlayServer h) {
        return (Double) h.modernGet("firstGoodZ", 0.0D);
    }

    public static void mcc$set$firstGoodZ(NetHandlerPlayServer h, double v) {
        h.modernSet("firstGoodZ", v);
    }
}
