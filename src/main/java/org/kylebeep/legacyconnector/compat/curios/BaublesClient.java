package org.kylebeep.legacyconnector.compat.curios;

import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The client's part of {@link CuriosBaubles}: what it was told of its own player's baubles stays known when the game makes a new player object. */
public final class BaublesClient {
    private BaublesClient() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.Clone e) -> CuriosBaubles.moved(e.getOldPlayer(), e.getNewPlayer()));
    }
}
