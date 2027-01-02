package legacyconnector.v1_20_4.net.neoforged.neoforge.network.registration;

import java.util.function.Consumer;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IConfigurationPayloadHandler;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IPlayPayloadHandler;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

/** NeoForge 20.4's registrar of payloads (the reader was {@code FriendlyByteBuf.Reader}, which the translation renames). */
public interface IPayloadRegistrar {
    <T extends CustomPacketPayload> IPayloadRegistrar play(ResourceLocation id, StreamDecoder<?, T> reader, IPlayPayloadHandler<T> handler);

    <T extends CustomPacketPayload> IPayloadRegistrar play(ResourceLocation id, StreamDecoder<?, T> reader,
            Consumer<IDirectionAwarePayloadHandlerBuilder<T, IPlayPayloadHandler<T>>> handlers);

    <T extends CustomPacketPayload> IPayloadRegistrar configuration(ResourceLocation id, StreamDecoder<?, T> reader, IConfigurationPayloadHandler<T> handler);

    <T extends CustomPacketPayload> IPayloadRegistrar configuration(ResourceLocation id, StreamDecoder<?, T> reader,
            Consumer<IDirectionAwarePayloadHandlerBuilder<T, IConfigurationPayloadHandler<T>>> handlers);

    /** A payload of both the configuration and the play phase. */
    <T extends CustomPacketPayload> IPayloadRegistrar common(ResourceLocation id, StreamDecoder<?, T> reader, IPayloadHandler<T> handler);

    <T extends CustomPacketPayload> IPayloadRegistrar common(ResourceLocation id, StreamDecoder<?, T> reader,
            Consumer<IDirectionAwarePayloadHandlerBuilder<T, IPayloadHandler<T>>> handlers);

    IPayloadRegistrar versioned(String version);

    IPayloadRegistrar optional();
}
