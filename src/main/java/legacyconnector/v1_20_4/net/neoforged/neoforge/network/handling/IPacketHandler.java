package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public interface IPacketHandler {
    void handle(Packet<?> packet);

    void handle(CustomPacketPayload payload);

    void disconnect(Component reason);
}
