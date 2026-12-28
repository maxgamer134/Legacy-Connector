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
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.configuration.ServerConfigurationPacketListener;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.ConfigurationTask;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.LoggerFactory;

/** Sends a joining client the world's numbers, before the first packet of any mod: compressed and in pieces, a big pack has tens of thousands of names. */
public final class NumbersSync {
    static final int PIECE = 256 * 1024;
    /** Far more than any pack's names; a server cannot make the client keep more. */
    private static final int MOST = 64 * 1024 * 1024;

    public record Piece(int index, int count, byte[] data) implements CustomPacketPayload {
        public static final Type<Piece> TYPE = new Type<>(Identifier.fromNamespaceAndPath("legacyconnector", "numbers"));
        static final StreamCodec<FriendlyByteBuf, Piece> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Piece::index, ByteBufCodecs.VAR_INT, Piece::count,
                ByteBufCodecs.byteArray(PIECE), Piece::data, Piece::new);

        @Override
        public Type<Piece> type() {
            return TYPE;
        }
    }

    private record Task(ServerConfigurationPacketListener listener) implements ICustomConfigurationTask {
        static final ConfigurationTask.Type TYPE = new ConfigurationTask.Type(Identifier.fromNamespaceAndPath("legacyconnector", "numbers"));

        @Override
        public void run(Consumer<CustomPacketPayload> sender) {
            // a client in the same game reads the same tables; one without the layer has no old mods
            if (!listener.getConnection().isMemoryConnection() && listener.hasChannel(Piece.TYPE)) {
                CompoundTag table = SavedNumbers.toSend();
                if (!table.isEmpty()) for (Piece piece : pieces(table)) sender.accept(piece);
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
