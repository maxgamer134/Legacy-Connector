package legacyconnector.v1_20_1.net.minecraftforge.network;

import io.netty.util.AttributeKey;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.apache.commons.lang3.function.TriConsumer;

/** Forge 48 to 50's {@code SimpleChannel} (1.20.2 to 1.20.6), carried by 1.20.1's ({@code network.simple.SimpleChannel}): same messages, new names. */
public class SimpleChannel extends Channel<Object> {
    private final legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel carrier;
    private final int version;
    private int nextIndex;

    SimpleChannel(ResourceLocation name, int version) {
        this.version = version;
        this.carrier = new legacyconnector.v1_20_1.net.minecraftforge.network.simple.SimpleChannel(name, () -> String.valueOf(version), v -> true, v -> true);
    }

    public <M> MessageBuilder<M> messageBuilder(Class<M> type) {
        return messageBuilder(type, nextIndex, (NetworkDirection) null);
    }

    public <M> MessageBuilder<M> messageBuilder(Class<M> type, int id) {
        return messageBuilder(type, id, (NetworkDirection) null);
    }

    public <M> MessageBuilder<M> messageBuilder(Class<M> type, NetworkDirection direction) {
        return messageBuilder(type, nextIndex, direction);
    }

    public <M> MessageBuilder<M> messageBuilder(Class<M> type, int id, NetworkDirection direction) {
        nextIndex = Math.max(nextIndex, id + 1);
        return new MessageBuilder<>(this, type, id, direction);
    }

    /** Forge 50's last step of the setup; every message is registered by its {@code add}. */
    public SimpleChannel build() {
        return this;
    }

    @Override
    public ResourceLocation getName() {
        return carrier.getName();
    }

    @Override
    public int getProtocolVersion() {
        return version;
    }

    @Override
    public boolean isRemotePresent(Connection connection) {
        return carrier.isRemotePresent(connection);
    }

    /** The message index and then the message, as the packet carries them. */
    @Override
    public FriendlyByteBuf toBuffer(Object message) {
        FriendlyByteBuf out = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        encode(out, message);
        return out;
    }

    /** Forge 50's name for {@link #toBuffer}, into a buffer of the caller. */
    public void encode(FriendlyByteBuf out, Object message) {
        FriendlyByteBuf body = new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            out.writeByte(carrier.encodeMessage(message, body));
            out.writeBytes(body);
        } finally {
            body.release();
        }
    }

    @Override
    public void send(Object message, Connection connection) {
        carrier.sendTo(message, connection, connection.getSending() == net.minecraft.network.protocol.PacketFlow.SERVERBOUND
                ? NetworkDirection.PLAY_TO_SERVER : NetworkDirection.PLAY_TO_CLIENT);
    }

    @Override
    public void send(Object message, PacketDistributor.PacketTarget target) {
        carrier.send(target, message);
    }

    @Override
    public void reply(Object message, CustomPayloadEvent.Context context) {
        carrier.reply(message, context.mcc$legacy());
    }

    /** {@code channel.messageBuilder(Msg.class).encoder(..).decoder(..).consumerMainThread(..).add()}. */
    public static class MessageBuilder<MSG> {
        /** Forge's boolean-returning handler: the result says whether the packet was handled. */
        @FunctionalInterface
        public interface ToBooleanBiFunction<T, U> {
            boolean applyAsBool(T first, U second);
        }

        @FunctionalInterface
        public interface ToBooleanTriFunction<T, U, V> {
            boolean applyAsBool(T first, U second, V third);
        }

        private final SimpleChannel channel;
        private final Class<MSG> type;
        private final int id;
        private final NetworkDirection direction;
        private BiConsumer<MSG, FriendlyByteBuf> encoder;
        private Function<FriendlyByteBuf, MSG> decoder;
        private BiConsumer<MSG, CustomPayloadEvent.Context> consumer;

        MessageBuilder(SimpleChannel channel, Class<MSG> type, int id, NetworkDirection direction) {
            this.channel = channel;
            this.type = type;
            this.id = id;
            this.direction = direction;
        }

        public MessageBuilder<MSG> encoder(BiConsumer<MSG, FriendlyByteBuf> encoder) {
            this.encoder = encoder;
            return this;
        }

        public MessageBuilder<MSG> decoder(Function<FriendlyByteBuf, MSG> decoder) {
            this.decoder = decoder;
            return this;
        }

        public MessageBuilder<MSG> consumerNetworkThread(BiConsumer<MSG, CustomPayloadEvent.Context> consumer) {
            this.consumer = consumer;
            return this;
        }

        public MessageBuilder<MSG> consumerMainThread(BiConsumer<MSG, CustomPayloadEvent.Context> consumer) {
            this.consumer = consumer;
            return this;
        }

        public MessageBuilder<MSG> consumerNetworkThread(ToBooleanBiFunction<MSG, CustomPayloadEvent.Context> handler) {
            this.consumer = (message, context) -> {
                if (handler.applyAsBool(message, context)) context.setPacketHandled(true);
            };
            return this;
        }

        public <C> MessageBuilder<MSG> consumerNetworkThread(AttributeKey<C> key, TriConsumer<C, MSG, CustomPayloadEvent.Context> handler) {
            this.consumer = (message, context) -> handler.accept(context.attr(key).get(), message, context);
            return this;
        }

        public <C> MessageBuilder<MSG> consumerMainThread(AttributeKey<C> key, TriConsumer<C, MSG, CustomPayloadEvent.Context> handler) {
            return consumerNetworkThread(key, handler);
        }

        public <C> MessageBuilder<MSG> consumerNetworkThread(AttributeKey<C> key, ToBooleanTriFunction<C, MSG, CustomPayloadEvent.Context> handler) {
            this.consumer = (message, context) -> {
                if (handler.applyAsBool(context.attr(key).get(), message, context)) context.setPacketHandled(true);
            };
            return this;
        }

        public SimpleChannel add() {
            BiConsumer<MSG, CustomPayloadEvent.Context> target = consumer;
            BiConsumer<MSG, Supplier<NetworkEvent.Context>> adapted = (message, legacy) -> target.accept(message, new CustomPayloadEvent.Context(legacy.get()));
            channel.carrier.registerMessage(id, type, encoder, decoder, adapted, Optional.ofNullable(direction));
            return channel;
        }
    }
}
