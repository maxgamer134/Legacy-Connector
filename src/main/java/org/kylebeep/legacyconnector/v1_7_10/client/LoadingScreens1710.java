package org.kylebeep.legacyconnector.v1_7_10.client;

import legacyconnector.v1_7_10.net.minecraft.client.LoadingScreenRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.LoggerFactory;

/**
 * {@code Minecraft.loadingScreen}, which a mod may replace: 1.7.10's {@code loadWorld} told it when a world came, was changed for another or was left. The
 * game draws its own loading screens, so 1.7.10's own does nothing here; a mod's hears of it.
 */
public final class LoadingScreens1710 {
    private LoadingScreens1710() {}

    static void register(IEventBus bus) {
        bus.addListener((LevelEvent.Load e) -> {
            // a change of worlds: the old one's end follows and is the one call 1.7.10 made for both
            if (e.getLevel().isClientSide() && net.minecraft.client.Minecraft.getInstance().level == null) worldChanges();
        });
        bus.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel().isClientSide() && e.getLevel() == net.minecraft.client.Minecraft.getInstance().level) worldChanges();
        });
    }

    private static void worldChanges() {
        tell(legacyconnector.v1_7_10.net.minecraft.client.Minecraft.getMinecraft().loadingScreen);
    }

    /** The two calls of {@code loadWorld}. */
    static void tell(LoadingScreenRenderer screen) {
        if (screen == null || screen.getClass() == LoadingScreenRenderer.class) return;
        try {
            screen.resetProgressAndMessage("");
            screen.resetProgresAndWorkingMessage("");
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Client").warn("The loading screen of a mod, {}, failed", screen.getClass().getName(), e);
        }
    }
}
