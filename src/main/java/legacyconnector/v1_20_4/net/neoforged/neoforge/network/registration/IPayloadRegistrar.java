package legacyconnector.v1_20_4.net.neoforged.neoforge.network.registration;

import java.util.function.Consumer;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IPlayPayloadHandler;
import net.minecraft.network.codec.StreamDecoder;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * NeoForge 20.4's registrar of play payloads (the reader was {@code FriendlyByteBuf.Reader}, which the translation renames). Its configuration and common
 * phase methods are not here.
 */
public interface IPayloadRegistrar {
    <T extends CustomPacketPayload> IPayloadRegistrar play(ResourceLocation id, StreamDecoder<?, T> reader, IPlayPayloadHandler<T> handler);

    <T extends CustomPacketPayload> IPayloadRegistrar play(ResourceLocation id, StreamDecoder<?, T> reader,
            Consumer<IDirectionAwarePayloadHandlerBuilder<T, IPlayPayloadHandler<T>>> handlers);

    IPayloadRegistrar versioned(String version);

    IPayloadRegistrar optional();
}
