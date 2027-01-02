package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.INetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.IndexedMessageCodec;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.MessageFunctions;
import legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel;
import net.minecraft.network.FriendlyByteBuf;

/** NeoForge 20.2's forms of {@code SimpleChannel}'s registration, over the 1.20.1 ones (mc-calls rows of changed-1.20.3). */
public final class Neo202Network {
    private Neo202Network() {}

    private static <MSG> BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer(MessageFunctions.MessageConsumer<MSG> consumer) {
        return (message, context) -> consumer.handle(message, context.get());
    }

    private static <MSG> Function<FriendlyByteBuf, MSG> decoding(MessageFunctions.MessageDecoder<MSG> decoder) {
        return decoder::decode;
    }

    public static <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(SimpleChannel channel, int index, Class<MSG> type,
            MessageFunctions.MessageEncoder<MSG> encoder, MessageFunctions.MessageDecoder<MSG> decoder, MessageFunctions.MessageConsumer<MSG> consumer) {
        return registerMessage(channel, index, type, encoder, decoder, consumer, Optional.empty());
    }

    public static <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(SimpleChannel channel, int index, Class<MSG> type,
            MessageFunctions.MessageEncoder<MSG> encoder, MessageFunctions.MessageDecoder<MSG> decoder, MessageFunctions.MessageConsumer<MSG> consumer,
            Optional<INetworkDirection<?>> direction) {
        return channel.registerMessage(index, type, encoder::encode, decoding(decoder), consumer(consumer),
                direction.map(NetworkDirection.class::cast));
    }

    public static <MSG> SimpleChannel.MessageBuilder<MSG> messageBuilder(SimpleChannel channel, Class<MSG> type, int index, INetworkDirection<?> direction) {
        return channel.messageBuilder(type, index, (NetworkDirection) direction);
    }

    public static <MSG> SimpleChannel.MessageBuilder<MSG> encoder(SimpleChannel.MessageBuilder<MSG> builder, MessageFunctions.MessageEncoder<MSG> encoder) {
        return builder.encoder(encoder::encode);
    }

    public static <MSG> SimpleChannel.MessageBuilder<MSG> decoder(SimpleChannel.MessageBuilder<MSG> builder, MessageFunctions.MessageDecoder<MSG> decoder) {
        return builder.decoder(decoding(decoder));
    }

    public static <MSG> SimpleChannel.MessageBuilder<MSG> consumerNetworkThread(SimpleChannel.MessageBuilder<MSG> builder,
            MessageFunctions.MessageConsumer<MSG> consumer) {
        return builder.consumerNetworkThread(consumer(consumer));
    }

    public static <MSG> SimpleChannel.MessageBuilder<MSG> consumerMainThread(SimpleChannel.MessageBuilder<MSG> builder,
            MessageFunctions.MessageConsumer<MSG> consumer) {
        return builder.consumerMainThread(consumer(consumer));
    }
}
