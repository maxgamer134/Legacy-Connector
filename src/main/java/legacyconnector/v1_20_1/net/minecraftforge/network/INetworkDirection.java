package legacyconnector.v1_20_1.net.minecraftforge.network;

import net.neoforged.fml.LogicalSide;

/** NeoForge 20.2's interface of the directions a packet travels ({@code Context.getDirection()}); {@link NetworkDirection} is all of them here. */
public interface INetworkDirection<D extends INetworkDirection<D>> {
    /** What gives a direction in NeoForge 20.2's return type: the context implements it, so that both return types exist. */
    interface Source {
        INetworkDirection<?> getDirection();
    }

    /** Forge 1.20.1's return type of the packet event's {@code getSource()}, so that both return types exist there too. */
    interface SuppliedSource {
        java.util.function.Supplier<NetworkEvent.Context> getSource();
    }

    /** NeoForge 20.2's data of {@code buildPacket}: the message and its index on the channel. */
    record PacketData(net.minecraft.network.FriendlyByteBuf buffer, int index) {}

    D reply();

    LogicalSide getOriginationSide();

    LogicalSide getReceptionSide();
}
