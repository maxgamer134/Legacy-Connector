package testarch.networking;

import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import testarch.impl.NetworkAggregator;

/** What Architectury 13's networking does with registrations, read from its bytecode: one payload type for each id, which NeoForge takes once. */
public final class NetworkManager {
    private NetworkManager() {}

    public enum Side { S2C, C2S }

    public interface NetworkReceiver<T> {
        void receive(T value);
    }

    public static Side s2c() { return Side.S2C; }
    public static Side c2s() { return Side.C2S; }

    public static void registerS2CPayloadType(ResourceLocation id, List<?> transformers) {
        type(NetworkAggregator.S2C_TYPE, id);
        NetworkAggregator.TRANSFORMERS.put(id, transformers);
    }

    public static void registerReceiver(Side side, ResourceLocation id, List<?> transformers, NetworkReceiver<?> receiver) {
        type(side == Side.S2C ? NetworkAggregator.S2C_TYPE : NetworkAggregator.C2S_TYPE, id);
        NetworkAggregator.TRANSFORMERS.put(id, transformers);
        (side == Side.S2C ? NetworkAggregator.S2C_RECEIVER : NetworkAggregator.C2S_RECEIVER).put(id, receiver);
    }

    private static void type(Map<ResourceLocation, CustomPacketPayload.Type<?>> types, ResourceLocation id) {
        types.put(id, new CustomPacketPayload.Type<>(id));
        if (!NetworkAggregator.REGISTERED.add(id)) throw new UnsupportedOperationException("Cannot register payload " + id + " as it is already registered.");
    }

    /** The id a message travels under. */
    public static ResourceLocation wire(Side side, ResourceLocation id) {
        return (side == Side.C2S ? NetworkAggregator.C2S_TYPE : NetworkAggregator.S2C_TYPE).get(id).id();
    }
}
