package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import net.minecraft.network.FriendlyByteBuf;

/** Forge 1.20.1's per-channel message table; mods only keep the {@link MessageHandler} that {@code registerMessage} returns. */
public final class IndexedMessageCodec {
    private IndexedMessageCodec() {
    }

    /** One registered message type: the mod's encoder, decoder and handler. */
    public static final class MessageHandler<MSG> {
        final int index;
        final Class<MSG> type;
        private final BiConsumer<MSG, FriendlyByteBuf> encoder;
        /**
         * The mod's decoder as it gave it: a {@code Function}, or a {@code StreamDecoder}. 1.20.1's {@code FriendlyByteBuf.Reader} extended
         * {@code Function<FriendlyByteBuf, T>}, so a mod passes a Reader lambda as the decoder without any conversion in its code (CC: Tweaked's message
         * types); translated, Reader is 1.21.1's StreamDecoder, which is no Function, and calling it as one failed every message of the channel.
         */
        private final Object decoder;
        private final BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer;
        /** The only direction the message may arrive in, or null when the mod named none (any direction: Forge 1.14.4 had no way to name one). */
        final NetworkDirection direction;
        /** Whether the message is read when it arrives, on the network thread, as the Forge of its mod did; null until asked ({@link SimpleChannel#arrive}). */
        volatile Boolean readOnArrival;

        MessageHandler(int index, Class<MSG> type, BiConsumer<MSG, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, MSG> decoder,
                BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer) {
            this(index, type, encoder, decoder, consumer, null);
        }

        MessageHandler(int index, Class<MSG> type, BiConsumer<MSG, FriendlyByteBuf> encoder, Function<FriendlyByteBuf, MSG> decoder,
                BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer, NetworkDirection direction) {
            this.direction = direction;
            this.index = index;
            this.type = type;
            this.encoder = encoder;
            this.decoder = decoder;
            this.consumer = consumer;
        }

        @SuppressWarnings("unchecked")
        void encode(Object message, FriendlyByteBuf buf) {
            encoder.accept((MSG) message, buf);
        }

        @SuppressWarnings("unchecked")
        MSG decode(FriendlyByteBuf buf) {
            return decode(decoder, buf);
        }

        /** Decodes with a {@code Function} or a {@code StreamDecoder} (a translated 1.20.1 Reader passed as a Function). */
        @SuppressWarnings({"unchecked", "rawtypes"})
        static <MSG> MSG decode(Object decoder, FriendlyByteBuf buf) {
            if (decoder instanceof Function f) return (MSG) f.apply(buf);
            if (decoder instanceof net.minecraft.network.codec.StreamDecoder d) return (MSG) d.decode(buf);
            throw new IllegalStateException("Not a message decoder: " + decoder);
        }

        /**
         * Forge's {@code NetworkHooks.validatePacketDirection} (1.15.2 to 1.20.1), asked before the message is decoded: one that arrives in another
         * direction than it was registered for ends the connection. Play and login are different directions.
         */
        void checkDirection(NetworkEvent.Context context) {
            if (direction == null || direction == context.getDirection()) return;
            context.mcc$delegate().disconnect(net.minecraft.network.chat.Component.literal("Illegal packet received, terminating connection"));
            throw new IllegalStateException("Invalid packet received, aborting connection");
        }

        @SuppressWarnings("unchecked")
        void handle(Object message, NetworkEvent.Context context) {
            consumer.accept((MSG) message, () -> context);
        }
    }
}
