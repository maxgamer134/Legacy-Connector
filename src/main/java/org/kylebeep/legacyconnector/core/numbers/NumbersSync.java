package org.kylebeep.legacyconnector.core.numbers;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.kylebeep.legacyconnector.core.WorldNotes;
import org.kylebeep.legacyconnector.core.worldgen.ToldWorldType;
import org.slf4j.LoggerFactory;

/** Sends a joining client the world's numbers, before the first packet of any mod: compressed and in pieces, a big pack has tens of thousands of names. */
public final class NumbersSync {
    static final int PIECE = 256 * 1024;
    /** Far more than any pack's names; a server cannot make the client keep more. */
    private static final int MOST = 64 * 1024 * 1024;

    public record Piece(int index, int count, byte[] data) implements CustomPacketPayload {
        public static final Type<Piece> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "numbers"));
        static final StreamCodec<FriendlyByteBuf, Piece> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Piece::index, ByteBufCodecs.VAR_INT, Piece::count,
                ByteBufCodecs.byteArray(PIECE), Piece::data, Piece::new);

        @Override
        public Type<Piece> type() {
            return TYPE;
        }
    }

    /** The numbers old mods know the server's modern dimensions by, for each old version ({@code WorldNotes}). */
    public record Dimensions(CompoundTag numbers) implements CustomPacketPayload {
        public static final Type<Dimensions> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "dimension_numbers"));
        static final StreamCodec<io.netty.buffer.ByteBuf, Dimensions> CODEC = ByteBufCodecs.COMPOUND_TAG.map(Dimensions::new, Dimensions::numbers);

        @Override
        public Type<Dimensions> type() {
            return TYPE;
        }
    }

    /** What the mods of each old version call the type of the server's world ({@code ToldWorldType}). */
    public record WorldTypes(CompoundTag names) implements CustomPacketPayload {
        public static final Type<WorldTypes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "world_type"));
        static final StreamCodec<io.netty.buffer.ByteBuf, WorldTypes> CODEC = ByteBufCodecs.COMPOUND_TAG.map(WorldTypes::new, WorldTypes::names);

        @Override
        public Type<WorldTypes> type() {
            return TYPE;
        }
    }

    private record Task(ServerConfigurationPacketListener listener) implements ICustomConfigurationTask {
        static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(ResourceLocation.fromNamespaceAndPath("legacyconnector", "numbers"));

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            // a client in the same game reads the same tables; one without the layer has no old mods
            if (!listener.getConnection().isMemoryConnection() && listener.hasChannel(Piece.TYPE)) {
                CompoundTag table = SavedNumbers.toSend();
                if (!table.isEmpty()) for (Piece piece : pieces(table)) sender.accept(piece);
            }
            if (!listener.getConnection().isMemoryConnection() && listener.hasChannel(Dimensions.TYPE)) {
                CompoundTag dimensions = WorldNotes.dimensionsToSend();
                if (!dimensions.isEmpty()) sender.accept(new Dimensions(dimensions));
            }
            // also in the same game: the client's world has an info of its own
            if (listener.hasChannel(WorldTypes.TYPE)) {
                sender.accept(new WorldTypes(ToldWorldType.toSend(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer())));
            }
            listener.finishCurrentTask(TYPE); // no answer needed: the pieces are handled before anything that is sent after them
        }

        @Override
        public ConfigurationTask.Type type() {
            return TYPE;
        }
    }

    private NumbersSync() {}

    public static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().commonToClient(Dimensions.TYPE, Dimensions.CODEC, (sent, context) -> WorldNotes.onServersDimensions(sent.numbers()));
        event.registrar("1").optional().configurationToClient(WorldTypes.TYPE, WorldTypes.CODEC, (sent, context) -> ToldWorldType.onServers(sent.names()));
        Joiner joiner = new Joiner();
        // optional: an older layer on the other side, or none, can still connect
        event.registrar("1").optional().configurationToClient(Piece.TYPE, Piece.CODEC, (piece, context) -> {
            try {
                CompoundTag table = joiner.add(piece);
                if (table != null) SavedNumbers.onServersTable(table);
            } catch (IOException | RuntimeException e) {
                LoggerFactory.getLogger("LegacyConnector/Numbers").error("The server's numbers of old blocks and items cannot be read", e);
                context.disconnect(net.minecraft.network.chat.Component.literal("Legacy Connector: the server's list of block and item numbers cannot be read"));
            }
        });
    }

    public static void onConfigurationTasks(RegisterConfigurationTasksEvent event) {
        event.register(new Task(event.getListener()));
    }

    /** A dimension made while the server runs: who plays already is told its number, before anything can send them there. */
    public static void onLevelLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var server = level.getServer();
        if (server != null && server.getPlayerList() != null) sendDimensions(server.getPlayerList().getPlayers());
    }

    public static void sendDimensions(List<ServerPlayer> players) {
        ClientboundCustomPayloadPacket packet = null;
        for (ServerPlayer player : players) {
            var line = player.connection;
            if (line == null || line.getConnection().isMemoryConnection() || !line.hasChannel(Dimensions.TYPE)) continue;
            if (packet == null) {
                CompoundTag dimensions = WorldNotes.dimensionsToSend();
                if (dimensions.isEmpty()) return;
                packet = new ClientboundCustomPayloadPacket(new Dimensions(dimensions));
            }
            line.send(packet);
        }
    }

    static List<Piece> pieces(CompoundTag table) {
        byte[] all;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(table, out);
            all = out.toByteArray();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        int count = (all.length + PIECE - 1) / PIECE;
        List<Piece> pieces = new ArrayList<>();
        for (int i = 0; i < count; i++) pieces.add(new Piece(i, count, Arrays.copyOfRange(all, i * PIECE, Math.min(all.length, (i + 1) * PIECE))));
        return pieces;
    }

    /** Puts the pieces together again. */
    static final class Joiner {
        private final ByteArrayOutputStream got = new ByteArrayOutputStream();
        private int next;

        /** The table with its last piece, else null. */
        synchronized CompoundTag add(Piece piece) throws IOException {
            if (piece.index() == 0) { // also after a join that broke off
                got.reset();
                next = 0;
            }
            if (piece.index() != next || piece.count() <= next || got.size() + piece.data().length > MOST) throw new IOException("piece " + piece.index() + " of " + piece.count());
            next++;
            got.write(piece.data());
            if (next < piece.count()) return null;
            byte[] all = got.toByteArray();
            got.reset();
            next = 0;
            return NbtIo.readCompressed(new ByteArrayInputStream(all), NbtAccounter.create(8L * MOST));
        }
    }
}
