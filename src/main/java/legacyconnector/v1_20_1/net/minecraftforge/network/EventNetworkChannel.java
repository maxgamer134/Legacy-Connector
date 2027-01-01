package legacyconnector.v1_20_1.net.minecraftforge.network;

import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Forge 48 to 50's raw channel, carried by 1.20.1's ({@code network.event.EventNetworkChannel}): one {@link CustomPayloadEvent} for both sides. */
public class EventNetworkChannel extends Channel<FriendlyByteBuf> {
    private final legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel carrier;
    private final int version;

    EventNetworkChannel(ResourceLocation name, int version) {
        this.version = version;
        this.carrier = new legacyconnector.v1_20_1.net.minecraftforge.network.event.EventNetworkChannel(name, () -> String.valueOf(version));
    }

    public <T extends CustomPayloadEvent> EventNetworkChannel addListener(Consumer<T> listener) {
        Consumer<NetworkEvent.ClientCustomPayloadEvent> fromClient = event -> post(listener, event);
        Consumer<NetworkEvent.ServerCustomPayloadEvent> fromServer = event -> post(listener, event);
        carrier.addListener(fromClient);
        carrier.addListener(fromServer);
        return this;
    }

    @SuppressWarnings("unchecked")
    private <T extends CustomPayloadEvent> void post(Consumer<T> listener, NetworkEvent event) {
        CustomPayloadEvent.Context context = new CustomPayloadEvent.Context(event.getSource().get());
        listener.accept((T) new CustomPayloadEvent(getName(), event.getPayload(), context, event.getLoginIndex()));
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

    @Override
    public FriendlyByteBuf toBuffer(FriendlyByteBuf message) {
        return message;
    }

    @Override
    public void send(FriendlyByteBuf message, Connection connection) {
        connection.send(RawChannels.wrap(connection.getSending() == net.minecraft.network.protocol.PacketFlow.SERVERBOUND
                ? NetworkDirection.PLAY_TO_SERVER : NetworkDirection.PLAY_TO_CLIENT, RawChannels.fromWire(getName(), message)));
    }

    @Override
    public void send(FriendlyByteBuf message, PacketDistributor.PacketTarget target) {
        target.send(RawChannels.fromWire(getName(), message));
    }

    @Override
    public void reply(FriendlyByteBuf message, CustomPayloadEvent.Context context) {
        context.mcc$legacy().mcc$delegate().reply(RawChannels.fromWire(getName(), message));
    }
}
