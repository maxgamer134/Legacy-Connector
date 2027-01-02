package legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** NeoForge 20.4's handler of a configuration payload. */
public interface IConfigurationPayloadHandler<T extends CustomPacketPayload> {
    void handle(T payload, ConfigurationPayloadContext context);
}
