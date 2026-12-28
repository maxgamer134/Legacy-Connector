package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AlertScreen;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.network.chat.Component;

/**
 * Client only. A legacy mod's missing member that throws while a world is being loaded or created leaves the player on the title screen with nothing but a log
 * line (vanilla shows no screen for a failed new world): names the mod there. A screen vanilla shows itself (its data pack failure screen) is left alone.
 */
final class WorldFailureClientScreen1201 {
    private WorldFailureClientScreen1201() {}

    static void show(String mod, String version, String detail) {
        Minecraft mc = Minecraft.getInstance();
        // queued, not run here: the failing task still has to unwind
        mc.schedule(() -> {
            if (mc.level != null || mc.getOverlay() != null || !(mc.screen instanceof TitleScreen || mc.screen instanceof GenericMessageScreen
                    || mc.screen instanceof CreateWorldScreen)) return;
            mc.setScreen(new AlertScreen(() -> mc.setScreen(new TitleScreen()), Component.literal("The world could not be loaded"),
                    Component.literal("Legacy Connector: the " + version + " mod '" + mod + "' uses something Minecraft 1.21.1 does not have (" + detail
                            + "). Remove the mod, or report this with logs/latest.log.")));
        });
    }
}
