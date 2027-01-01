package legacyconnector.v1_20_4.net.neoforged.neoforge.network.registration;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public interface IDirectionAwarePayloadHandlerBuilder<P extends CustomPacketPayload, T> {
    IDirectionAwarePayloadHandlerBuilder<P, T> client(T handler);

    IDirectionAwarePayloadHandlerBuilder<P, T> server(T handler);
}
