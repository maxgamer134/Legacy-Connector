package testarch.networking.simple;

import net.minecraft.resources.ResourceLocation;
import testarch.networking.NetworkManager;

public final class MessageType {
    public final SimpleNetworkManager manager;
    public final ResourceLocation id;
    public final NetworkManager.Side side;

    MessageType(SimpleNetworkManager manager, ResourceLocation id, NetworkManager.Side side) {
        this.manager = manager;
        this.id = id;
        this.side = side;
    }
}
