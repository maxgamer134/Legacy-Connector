package org.kylebeep.legacyconnector.client;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.kylebeep.legacyconnector.core.numbers.SavedNumbers;

/** A client uses the numbers of the server it is on, and its own again when it leaves or never gets in. */
public final class NumbersClient {
    private NumbersClient() {}

    public static void register(IEventBus game) {
        // before any mod's own handler asks for a number
        game.addListener(EventPriority.HIGHEST, (ClientPlayerNetworkEvent.LoggingIn e) -> SavedNumbers.onJoined(e.getConnection().isMemoryConnection()));
        // also posted, without a player, when a join breaks off (Minecraft.disconnect)
        game.addListener(EventPriority.LOWEST, (ClientPlayerNetworkEvent.LoggingOut e) -> {
            SavedNumbers.onLeft();
            org.kylebeep.legacyconnector.core.worldgen.ToldWorldType.onLeft();
        });
    }
}
