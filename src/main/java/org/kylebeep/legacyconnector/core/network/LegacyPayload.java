package org.kylebeep.legacyconnector.core.network;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Carrier for every legacy network message: which legacy family and channel it belongs to, the legacy
 * discriminator, and the raw bytes the legacy message serialized itself into.
 */
public record LegacyPayload(String version, String channel, int discriminator, byte[] data) implements CustomPacketPayload, OldModPayload {
    public static final Type<LegacyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "legacy"));
    /** The layer's own family names are short. */
    static final int MAX_FAMILY = 64;
    /** Channel names and ids are short too, but entity views list their changed values here. */
    static final int MAX_CHANNEL = 4096;
    public static final StreamCodec<ByteBuf, LegacyPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(MAX_FAMILY), LegacyPayload::version,
            ByteBufCodecs.stringUtf8(MAX_CHANNEL), LegacyPayload::channel,
            ByteBufCodecs.VAR_INT, LegacyPayload::discriminator,
            ByteBufCodecs.BYTE_ARRAY, LegacyPayload::data,
            LegacyPayload::new);

    /** The mod's channel and its version; for the layer's own messages, whose channel field may hold data, what they are about. */
    @Override
    public String shownChannel() {
        return FmlPipeline.ofMods(version) ? channel + " (" + version + ")" : version;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
