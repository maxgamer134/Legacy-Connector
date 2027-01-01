package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.common.collect.MapMaker;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.kylebeep.legacyconnector.core.network.LegacyClientPayloads;
import org.kylebeep.legacyconnector.core.network.LegacyNetwork;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;
import org.kylebeep.legacyconnector.core.network.LegacyServerSends;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * An old mod's message the server sent from inside a player's tick reaches that player's client after the client's own tick, as up to 1.8 ({@link TickOrder}).
 * Only old mods' messages wait, on the client, as a rule for less than a tick; ticks, the game's packets and other mods' stay as they are. Without a
 * message of an old mod from the client there is nothing to compare, and nothing is counted or sent.
 * <p>
 * Neither side counts the other's messages: one that is lost on the way or refused would put them apart for good. Ahead of each of its own the client says
 * which tick it is in ({@link LegacyClientPayloads#ahead}), and the server names that tick again.
 * <p>
 * A game packet can so overtake a waiting message. Where that could be seen, what waits is handled first: an old window opens, an entity goes that a message
 * may name, the world changes.
 */
public final class PlayerTickOrder1710 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Network");
    private static final String FAMILY = "1.7.10-tick-order";

    /** By connection: it goes on through death and a change of dimension. */
    private static final Map<Connection, TickOrder.Server> SERVERS = new MapMaker().weakKeys().makeMap();
    /** The player whose tick is on, if its messages are counted. */
    private static volatile ServerPlayer ticking;

    private PlayerTickOrder1710() {}

    static void register(IEventBus gameBus) {
        network();
        gameBus.addListener(EventPriority.HIGHEST, (PlayerTickEvent.Pre e) -> {
            if (SERVERS.isEmpty() || !(e.getEntity() instanceof ServerPlayer player) || player.connection == null) return;
            TickOrder.Server order = SERVERS.get(player.connection.getConnection());
            if (order == null) return;
            order.tick();
            ticking = player;
        });
        gameBus.addListener(EventPriority.LOWEST, (PlayerTickEvent.Post e) -> {
            if (e.getEntity() == ticking) ticking = null;
        });
        if (FMLEnvironment.dist.isClient()) Client.register(gameBus);
    }

    public static void network() {
        LegacyNetwork.registerReceiver(FAMILY, PlayerTickOrder1710::receive);
        for (String family : new String[] {NetworkBridge.VERSION, FmlChannelBridge.FAMILY}) LegacyClientPayloads.ahead(family, PlayerTickOrder1710::mark);
    }

    private static LegacyPayload mark(Connection connection) {
        return new LegacyPayload(FAMILY, "", Client.mark(connection), new byte[0]);
    }

    private static void receive(LegacyPayload payload, IPayloadContext context) {
        if (context.flow().isServerbound()) {
            context.enqueueWork(() -> SERVERS.computeIfAbsent(context.connection(), c -> new TickOrder.Server()).mark(payload.discriminator()));
            return;
        }
        if (payload.data().length != 4) return;
        int ticks = org.kylebeep.legacyconnector.core.network.LegacyBuffers.wrap(payload.data()).readInt();
        Connection connection = context.connection();
        context.enqueueWork(() -> {
            if (Client.order != null && Client.connection == connection) Client.order.told(payload.discriminator(), ticks);
        });
    }

    /** An old mod's message is about to leave. */
    static void beforeSend() {
        ServerPlayer player = ticking;
        if (player == null || !player.server.isSameThread() || player.connection == null) return;
        TickOrder.Server order = SERVERS.get(player.connection.getConnection());
        if (order == null || !order.tell()) return;
        byte[] ticks = {(byte) (order.ticks() >> 24), (byte) (order.ticks() >> 16), (byte) (order.ticks() >> 8), (byte) order.ticks()};
        LegacyServerSends.toPlayer(player, new LegacyPayload(FAMILY, "", order.since(), ticks));
    }

    /** An old mod's message has come to the client. */
    public static void onClient(byte[] data, Runnable handler) {
        if (Client.order == null) handler.run();
        else Client.receive(data, handler);
    }

    /** What waits is handled now: what comes next was sent after it and can't wait. */
    static void release() {
        if (Client.order != null) Client.order.release();
    }

    /** The server takes an entity away from the client, or gives its number to another. */
    public static void entityGoes(int id) {
        if (Client.order != null && Client.order.waits()) Client.entityGoes(id);
    }

    /** Client thread, but for {@link #mark}. */
    private static final class Client {
        /** Of the connection whose server an old mod has sent something; else null. */
        static volatile TickOrder.Client order;
        static volatile Connection connection;
        private static boolean playerTicked;
        private static int ticksInFrame;

        static void register(IEventBus gameBus) {
            // where the client sent its movement packet: after what the mods sent in this tick
            gameBus.addListener(EventPriority.LOWEST, (PlayerTickEvent.Post e) -> {
                if (order == null || playerTicked || !e.getEntity().isLocalPlayer()) return;
                playerTicked = true;
                order.playerTick();
            });
            gameBus.addListener(EventPriority.HIGHEST, (ClientTickEvent.Post e) -> {
                // the player's chunk is not there yet, or it is in no world: the server does not stop for that
                if (order != null && !playerTicked && !Minecraft.getInstance().isPaused()) order.playerTick();
                playerTicked = false;
            });
            gameBus.addListener(EventPriority.LOWEST, (ClientTickEvent.Post e) -> tickOver());
            gameBus.addListener((RenderFrameEvent.Pre e) -> ticksInFrame = 0);
            gameBus.addListener(EventPriority.HIGHEST, (LevelEvent.Unload e) -> {
                if (e.getLevel().isClientSide()) release();
            });
        }

        static synchronized int mark(Connection to) {
            if (order == null || connection != to) {
                connection = to;
                order = new TickOrder.Client();
            }
            return order.mark();
        }

        private static void tickOver() {
            if (order == null) return;
            order.gameTick();
            Minecraft game = Minecraft.getInstance();
            if (++ticksInFrame >= 10) order.forget(); // the game makes no more in one frame: the rest is lost
            else if (game.player == null || game.player.isDeadOrDying() || game.screen instanceof WinScreen) order.release();
        }

        static void receive(byte[] data, Runnable handler) {
            if (order.free()) {
                handler.run();
                return;
            }
            order.receive(data, () -> {
                try {
                    handler.run();
                } catch (RuntimeException | LinkageError e) {
                    LOG.error("An old mod's message failed", e);
                }
            });
        }

        static void entityGoes(int id) {
            Minecraft game = Minecraft.getInstance();
            if (!game.isSameThread() || game.level == null) return;
            Entity entity = game.level.getEntity(id);
            if (entity == null) return;
            order.entityGoes(id, entity.getUUID());
        }
    }
}
