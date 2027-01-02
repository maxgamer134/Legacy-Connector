package legacyconnector.v1_20_4.net.neoforged.neoforge.network.event;

import java.util.function.Consumer;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.ConfigurationPayloadContext;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IConfigurationPayloadHandler;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IPlayPayloadHandler;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.PlayPayloadContext;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.registration.IDirectionAwarePayloadHandlerBuilder;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.registration.IPayloadRegistrar;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;
import net.neoforged.neoforge.network.handling.IPayloadHandler;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPayload120;

/** NeoForge 20.4's registration event: {@code Forge1201Runtime} posts it to the mod buses while 1.21.1's {@link RegisterPayloadHandlersEvent} runs. */
public class RegisterPayloadHandlerEvent extends Event implements IModBusEvent {
    private final RegisterPayloadHandlersEvent event;

    public RegisterPayloadHandlerEvent(RegisterPayloadHandlersEvent event) {
        this.event = event;
    }

    /** The namespace named the registrar then; the ids carry their own. */
    public IPayloadRegistrar registrar(String namespace) {
        return new Registrar(event.registrar("1").executesOn(HandlerThread.NETWORK));
    }

    private record Registrar(PayloadRegistrar host) implements IPayloadRegistrar {
        @Override
        public <T extends CustomPacketPayload> IPayloadRegistrar play(ResourceLocation id, StreamDecoder<?, T> reader, IPlayPayloadHandler<T> handler) {
            host.playBidirectional(new CustomPacketPayload.Type<T>(id), codec(reader), adapt(handler));
            return this;
        }

        @Override
        public <T extends CustomPacketPayload> IPayloadRegistrar play(ResourceLocation id, StreamDecoder<?, T> reader,
                Consumer<IDirectionAwarePayloadHandlerBuilder<T, IPlayPayloadHandler<T>>> handlers) {
            var built = new Builder<T, IPlayPayloadHandler<T>>();
            handlers.accept(built);
            CustomPacketPayload.Type<T> type = new CustomPacketPayload.Type<>(id);
            if (built.client != null && built.server != null) {
                host.playBidirectional(type, codec(reader), new DirectionalPayloadHandler<>(adapt(built.client), adapt(built.server)));
            } else if (built.client != null) {
                host.playToClient(type, codec(reader), adapt(built.client));
            } else if (built.server != null) {
                host.playToServer(type, codec(reader), adapt(built.server));
            } else {
                host.playBidirectional(type, codec(reader), adapt(IPlayPayloadHandler.noop()));
            }
            return this;
        }

        @Override
        public <T extends CustomPacketPayload> IPayloadRegistrar configuration(ResourceLocation id, StreamDecoder<?, T> reader,
                IConfigurationPayloadHandler<T> handler) {
            host.configurationBidirectional(new CustomPacketPayload.Type<T>(id), plain(reader), adapt(handler));
            return this;
        }

        @Override
        public <T extends CustomPacketPayload> IPayloadRegistrar configuration(ResourceLocation id, StreamDecoder<?, T> reader,
                Consumer<IDirectionAwarePayloadHandlerBuilder<T, IConfigurationPayloadHandler<T>>> handlers) {
            var built = new Builder<T, IConfigurationPayloadHandler<T>>();
            handlers.accept(built);
            CustomPacketPayload.Type<T> type = new CustomPacketPayload.Type<>(id);
            if (built.client != null && built.server != null) {
                host.configurationBidirectional(type, plain(reader), new DirectionalPayloadHandler<>(adapt(built.client), adapt(built.server)));
            } else if (built.client != null) {
                host.configurationToClient(type, plain(reader), adapt(built.client));
            } else if (built.server != null) {
                host.configurationToServer(type, plain(reader), adapt(built.server));
            } else {
                host.configurationBidirectional(type, plain(reader), (payload, context) -> {});
            }
            return this;
        }

        @Override
        public <T extends CustomPacketPayload> IPayloadRegistrar common(ResourceLocation id, StreamDecoder<?, T> reader, IPayloadHandler<T> handler) {
            host.commonBidirectional(new CustomPacketPayload.Type<T>(id), plain(reader), handler);
            return this;
        }

        @Override
        public <T extends CustomPacketPayload> IPayloadRegistrar common(ResourceLocation id, StreamDecoder<?, T> reader,
                Consumer<IDirectionAwarePayloadHandlerBuilder<T, IPayloadHandler<T>>> handlers) {
            var built = new Builder<T, IPayloadHandler<T>>();
            handlers.accept(built);
            CustomPacketPayload.Type<T> type = new CustomPacketPayload.Type<>(id);
            if (built.client != null && built.server != null) {
                host.commonBidirectional(type, plain(reader), new DirectionalPayloadHandler<>(built.client, built.server));
            } else if (built.client != null) {
                host.commonToClient(type, plain(reader), built.client);
            } else if (built.server != null) {
                host.commonToServer(type, plain(reader), built.server);
            } else {
                host.commonBidirectional(type, plain(reader), (payload, context) -> {});
            }
            return this;
        }

        @Override
        public IPayloadRegistrar versioned(String version) {
            return new Registrar(host.versioned(version));
        }

        @Override
        public IPayloadRegistrar optional() {
            return new Registrar(host.optional());
        }

        @SuppressWarnings("unchecked") // the reader was written against the plain buffer, which the play phase's buffer is
        private static <T extends CustomPacketPayload> StreamCodec<RegistryFriendlyByteBuf, T> codec(StreamDecoder<?, T> reader) {
            return StreamCodec.of((buffer, payload) -> ((LegacyPayload120) payload).write(buffer),
                    buffer -> ((StreamDecoder<FriendlyByteBuf, T>) reader).decode(buffer));
        }

        /** The codec of the phases that know no registries. */
        @SuppressWarnings("unchecked")
        private static <T extends CustomPacketPayload> StreamCodec<FriendlyByteBuf, T> plain(StreamDecoder<?, T> reader) {
            return StreamCodec.of((buffer, payload) -> ((LegacyPayload120) payload).write(buffer),
                    buffer -> ((StreamDecoder<FriendlyByteBuf, T>) reader).decode(buffer));
        }

        private static <T extends CustomPacketPayload> IPayloadHandler<T> adapt(IConfigurationPayloadHandler<T> handler) {
            return (payload, context) -> handler.handle(payload, new ConfigurationPayloadContext(context));
        }

        private static <T extends CustomPacketPayload> IPayloadHandler<T> adapt(IPlayPayloadHandler<T> handler) {
            return (payload, context) -> handler.handle(payload, new PlayPayloadContext(context));
        }
    }

    private static final class Builder<T extends CustomPacketPayload, H> implements IDirectionAwarePayloadHandlerBuilder<T, H> {
        private H client;
        private H server;

        @Override
        public IDirectionAwarePayloadHandlerBuilder<T, H> client(H handler) {
            client = handler;
            return this;
        }

        @Override
        public IDirectionAwarePayloadHandlerBuilder<T, H> server(H handler) {
            server = handler;
            return this;
        }
    }
}
