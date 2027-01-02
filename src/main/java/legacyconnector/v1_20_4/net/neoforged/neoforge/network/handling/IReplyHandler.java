package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** NeoForge 20.4's way back to the sender of a payload. */
public interface IReplyHandler {
    void send(CustomPacketPayload payload);

    void disconnect(Component reason);
}
