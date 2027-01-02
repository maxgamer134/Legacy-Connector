package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** NeoForge 20.4's handler of a play payload; called on the network thread, as then. */
@FunctionalInterface
public interface IPlayPayloadHandler<T extends CustomPacketPayload> {
    void handle(T payload, PlayPayloadContext context);

    static <Z extends CustomPacketPayload> IPlayPayloadHandler<Z> noop() {
        return (payload, context) -> { };
    }
}
