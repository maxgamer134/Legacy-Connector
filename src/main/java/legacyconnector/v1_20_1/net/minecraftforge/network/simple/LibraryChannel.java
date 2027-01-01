package legacyconnector.v1_20_1.net.minecraftforge.network.simple;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkDirection;
import legacyconnector.v1_20_1.net.minecraftforge.network.NetworkEvent;
import legacyconnector.v1_20_1.net.minecraftforge.network.PacketDistributor;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * What an add-on gets for the {@code SimpleChannel} of a library that is there as its 1.21.1 build. The library's packets are payloads of their own now, so
 * they go out as they are, and the library handles them; this channel has no wire format and is not registered.
 */
public final class LibraryChannel extends SimpleChannel {
    private static final LibraryChannel SHARED = new LibraryChannel();

    private LibraryChannel() {
        super(ResourceLocation.fromNamespaceAndPath("legacyconnector", "library"));
    }

    public static SimpleChannel shared() {
        return SHARED;
    }

    /** A layer object an add-on holds in place of a library's packet. */
    public interface Carrier {
        CustomPacketPayload payload();
    }

    private static CustomPacketPayload payload(Object message) {
        if (message instanceof Carrier c) return c.payload();
        if (message instanceof CustomPacketPayload p) return p;
        throw new IllegalArgumentException("Not a packet of the library this channel belongs to: " + message.getClass().getName());
    }

    @Override
    public void sendToServer(Object message) {
        PacketDistributor.toServer(payload(message));
    }

    @Override
    public void send(PacketDistributor.PacketTarget target, Object message) {
        target.send(payload(message));
    }

    @Override
    public <MSG> void sendTo(MSG message, Connection manager, NetworkDirection direction) {
        manager.send(toVanillaPacket(message, direction));
    }

    @Override
    public <MSG> void reply(MSG message, NetworkEvent.Context context) {
        context.mcc$delegate().reply(payload(message));
    }

    @Override
    public Packet<?> toVanillaPacket(Object message, NetworkDirection direction) {
        CustomPacketPayload p = payload(message);
        return direction == NetworkDirection.PLAY_TO_SERVER || direction == NetworkDirection.LOGIN_TO_SERVER ? new ServerboundCustomPayloadPacket(p)
                : new ClientboundCustomPayloadPacket(p);
    }

    /** The library's packets are not optional: a connection without them is refused before play. */
    @Override
    public boolean isRemotePresent(Connection manager) {
        return true;
    }

    @Override
    public <MSG> IndexedMessageCodec.MessageHandler<MSG> registerMessage(int index, Class<MSG> messageType, BiConsumer<MSG, FriendlyByteBuf> encoder,
            Function<FriendlyByteBuf, MSG> decoder, BiConsumer<MSG, Supplier<NetworkEvent.Context>> consumer, Optional<NetworkDirection> direction) {
        throw new UnsupportedOperationException("A message of an add-on on its library's channel: " + messageType.getName());
    }
}
