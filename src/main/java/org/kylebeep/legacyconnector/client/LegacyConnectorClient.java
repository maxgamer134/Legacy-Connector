package org.kylebeep.legacyconnector.client;

import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * Client entry point for Legacy Connector's own settings: the Config button of the mod list, and the legacy HUD layout (its editor opens from
 * a button on the Options screen and from the config screen).
 */
public final class LegacyConnectorClient {
    private LegacyConnectorClient() {}

    public static void register(ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (IConfigScreenFactory) (c, parent) -> new LegacyConnectorConfigScreen(parent));
        org.kylebeep.legacyconnector.client.hud.HudLayout.register();
        InPlaceOptionRows.register();
    }
}
