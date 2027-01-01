package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.kylebeep.legacyconnector.core.network.LegacyPayload;

/** The client's part of {@link ArchitecturyNetCompat}. */
final class ArchitecturyNetClient {
    private ArchitecturyNetClient() {}

    static void install() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ArchitecturyNetCompat.leftServer());
    }

    static void send(LegacyPayload payload) {
        if (Minecraft.getInstance().getConnection() == null) throw new IllegalStateException("Unable to send packet to the server while not in game!");
        PacketDistributor.sendToServer(payload);
    }
}
