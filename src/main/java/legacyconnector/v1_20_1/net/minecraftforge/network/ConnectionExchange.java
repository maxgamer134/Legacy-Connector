package legacyconnector.v1_20_1.net.minecraftforge.network;

import io.netty.util.AttributeKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.network.ChannelRegistrationChangeEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.apache.commons.lang3.tuple.Pair;

/**
 * What the two sides of a connection told each other in Forge's login handshake, which {@link NetworkHooks#getConnectionData} answers: the server its mods
 * with names and versions and its channels ({@code S2CModData}, {@code S2CModList}), the client the ids of its mods and its channels
 * ({@code C2SModListReply}). NeoForge compares channels in the configuration phase and exchanges no mod list, so this is a step of its own there, before
 * the login payloads of legacy channels as in Forge. A side without this layer is not asked and nothing is known of it, as Forge knew nothing of a game
 * without mods.
 */
public final class ConnectionExchange {
    public static final CustomPacketPayload.Type<Announced> TYPE = new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "connection_data"));
    private static final ConfigurationTask.Type TASK = new ConfigurationTask.Type(TYPE.id());
    private static final AttributeKey<ConnectionData> DATA = AttributeKey.valueOf("legacyconnector:connection_data");

    private ConnectionExchange() {}

    /** Mod id to (display name, version) and channel to version. */
    public record Announced(Map<String, Pair<String, String>> mods, Map<ResourceLocation, String> channels) implements CustomPacketPayload {
        static final StreamCodec<FriendlyByteBuf, Announced> CODEC = StreamCodec.of((buf, a) -> {
            buf.writeCollection(a.mods.entrySet(), (b, e) -> b.writeUtf(e.getKey()).writeUtf(e.getValue().getLeft()).writeUtf(e.getValue().getRight()));
            buf.writeCollection(a.channels.entrySet(), (b, e) -> b.writeResourceLocation(e.getKey()).writeUtf(e.getValue()));
        }, buf -> {
            Map<String, Pair<String, String>> mods = new LinkedHashMap<>();
            for (int left = buf.readVarInt(); left > 0; left--) mods.put(buf.readUtf(), Pair.of(buf.readUtf(), buf.readUtf()));
            Map<ResourceLocation, String> channels = new LinkedHashMap<>();
            for (int left = buf.readVarInt(); left > 0; left--) channels.put(buf.readResourceLocation(), buf.readUtf());
            return new Announced(mods, channels);
        });

        @Override
        public Type<Announced> type() {
            return TYPE;
        }
    }

    private record Task(ServerConfigurationPacketListener listener) implements ICustomConfigurationTask {
        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            sender.accept(own(true));   // the client's answer ends the task
        }

        @Override
        public ConfigurationTask.Type type() {
            return TASK;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().configurationBidirectional(TYPE, Announced.CODEC, (payload, context) -> {
            handle(payload, context, () -> own(false));
            if (context.flow().isServerbound()) context.finishCurrentTask(TASK);
        });
    }

    public static void registerTask(RegisterConfigurationTasksEvent event) {
        ServerConfigurationPacketListener listener = event.getListener();
        if (listener.hasChannel(TYPE)) event.register(new Task(listener));
    }

    static void handle(Announced theirs, IPayloadContext context, Supplier<Announced> own) {
        context.connection().channel().attr(DATA).set(new ConnectionData(theirs.mods(), theirs.channels()));
        if (context.flow().isClientbound()) context.reply(own.get());
    }

    /**
     * Forge told mods which channels the other side listens on ({@code minecraft:register}). Listeners look for the player of that connection, so it
     * is told once the player has joined: on the bus of each event channel the other side has (Forge up to 47) and on the game bus (Forge 48 and later).
     */
    static void joined(Connection connection, IPayloadContext context) {
        ConnectionData theirs = connection.channel() == null ? null : of(connection);
        if (theirs == null) return;
        java.util.Set<ResourceLocation> channels = java.util.Set.copyOf(theirs.getChannels().keySet());
        EventNetworkChannel.registered(channels, context);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new ChannelRegistrationChangeEvent(connection, ChannelRegistrationChangeEvent.Type.REGISTER, channels));
    }

    public static void onServerLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player && player.connection != null) {
            joined(player.connection.getConnection(), new net.neoforged.neoforge.network.handling.ServerPayloadContext(player.connection, TYPE.id()));
        }
    }

    public static final class Client {
        private Client() {}

        public static void onLogin(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn event) {
            if (event.getConnection().getPacketListener() instanceof net.minecraft.network.protocol.common.ClientCommonPacketListener listener) {
                joined(event.getConnection(), new net.neoforged.neoforge.network.handling.ClientPayloadContext(listener, TYPE.id()));
            }
        }
    }

    static void forget(Connection connection) {
        connection.channel().attr(DATA).set(null);
    }

    static ConnectionData of(Connection connection) {
        return connection.channel().attr(DATA).get();
    }

    /** Forge's client told the ids alone. */
    private static Announced own(boolean server) {
        Map<String, Pair<String, String>> mods = new LinkedHashMap<>();
        for (var info : ModList.get().getMods()) {
            mods.put(info.getModId(), server ? Pair.of(info.getDisplayName(), String.valueOf(info.getVersion())) : Pair.of("", ""));
        }
        return new Announced(mods, channels());
    }

    /** {@code NetworkRegistry.buildChannelVersions()}: the first channel of a name counts. */
    static Map<ResourceLocation, String> channels() {
        Map<ResourceLocation, String> out = new LinkedHashMap<>();
        SimpleChannel.versions(out);
        EventNetworkChannel.versions(out);
        return out;
    }
}
