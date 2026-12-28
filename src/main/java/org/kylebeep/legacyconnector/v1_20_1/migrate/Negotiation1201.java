package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.PlayerNegotiationEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Posts Forge's {@link PlayerNegotiationEvent} as a task of the configuration phase. {@code HandshakeHandler.tickServer} posted it on the server thread at
 * its first tick for a connection and let the player in when every future was done, a failed one with an error in the log ("Error during negotiation").
 * The game's login listener ended a login that took {@value #LONGEST} ticks ("multiplayer.disconnect.slow_login"), waiting futures or not; the configuration
 * phase has no such end, so it is counted here, from the event on: steps before it, such as the server's resource pack question, were no part of Forge's
 * login, and a player may take their time with them. A handler that threw ended the connection too, as any exception of its tick did; in a world of the
 * player's own that crashed the game, here it is logged and the world opens.
 */
public final class Negotiation1201 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Negotiation");
    static final ConfigurationTask.Type TASK = new ConfigurationTask.Type(Identifier.fromNamespaceAndPath("legacyconnector", "player_negotiation"));
    /** Connections asked already: a player sent back to the configuration phase does not log in again. */
    private static final Set<Connection> ASKED = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /** Ticks a login may take: {@code ServerLoginPacketListenerImpl.tick} of 1.18.2 to 1.20.1. */
    static final int LONGEST = 600;
    /** Logins that wait for enqueued work; the server thread's. */
    private static final List<Login> WAITING = new ArrayList<>();

    private Negotiation1201() {
    }

    /** One login between the event and its end: it goes on or is refused, once. */
    static final class Login {
        private final Runnable goOn;
        private final Consumer<Component> refuse;
        private final BooleanSupplier connected;
        private int ticks;
        private boolean over;

        Login(Runnable goOn, Consumer<Component> refuse, BooleanSupplier connected) {
            this.goOn = goOn;
            this.refuse = refuse;
            this.connected = connected;
        }

        void done() {
            if (over) return;
            over = true;
            goOn.run();
        }

        void refused(Component why) {
            if (over) return;
            over = true;
            refuse.accept(why);
        }

        /** Another tick has passed; answers whether this login is still waited for. */
        boolean tick() {
            if (!over && !connected.getAsBoolean()) over = true;
            if (!over && ++ticks >= LONGEST) refused(Component.translatable("multiplayer.disconnect.slow_login"));
            return !over;
        }
    }

    public static void onServerTick(ServerTickEvent.Post event) {
        if (!WAITING.isEmpty()) WAITING.removeIf(login -> !login.tick());
    }

    public static void register(RegisterConfigurationTasksEvent event) {
        if (!(event.getListener() instanceof ServerConfigurationPacketListenerImpl listener) || !heard() || !ASKED.add(listener.getConnection())) return;
        event.register(new ICustomConfigurationTask() {
            @Override
            public void run(Consumer<CustomPacketPayload> sender) {
                Executor server = listener.getMainThreadEventLoop()::execute;
                Connection connection = listener.getConnection();
                Login login = new Login(() -> listener.finishCurrentTask(TASK), listener::disconnect, connection::isConnected);
                server.execute(() -> {
                    if (ask(connection, listener.getOwner(), connection.isMemoryConnection(), NeoForge.EVENT_BUS::post, server, login)) WAITING.add(login);
                });
            }

            @Override
            public ConfigurationTask.Type type() {
                return TASK;
            }
        });
    }

    private static boolean heard() {
        return org.kylebeep.legacyconnector.v1_20_1.ZombieAid1201.Listeners.any(NeoForge.EVENT_BUS, PlayerNegotiationEvent.class);
    }

    /** Posts the event, on the server thread; the login goes on there when the work handlers enqueued is done. Answers whether it has to wait. */
    static boolean ask(Connection connection, GameProfile profile, boolean ownWorld, Consumer<PlayerNegotiationEvent> post, Executor server, Login login) {
        List<Future<Void>> futures = new ArrayList<>();
        try {
            post.accept(new PlayerNegotiationEvent(connection, profile, futures));
        } catch (RuntimeException | LinkageError e) {
            LOG.error("A listener of the negotiation event failed", e);
            if (!ownWorld) {
                login.refused(Component.literal("Internal server error"));
                return false;
            }
        }
        CompletableFuture.allOf(futures.stream().map(Negotiation1201::finished).toArray(CompletableFuture[]::new)).thenRunAsync(login::done, server);
        return !login.over;
    }

    /** Completes normally when the future is done, however it ended. */
    private static CompletableFuture<Void> finished(Future<Void> future) {
        if (future instanceof CompletableFuture<Void> c) {
            return c.handle((ok, error) -> {
                if (error != null) LOG.error("Error during negotiation", error);
                return null;
            });
        }
        return CompletableFuture.runAsync(() -> {
            try {
                future.get();
            } catch (ExecutionException e) {
                LOG.error("Error during negotiation", e.getCause());
            } catch (InterruptedException | java.util.concurrent.CancellationException e) {
                LOG.error("Error during negotiation", e);
            }
        });
    }
}
