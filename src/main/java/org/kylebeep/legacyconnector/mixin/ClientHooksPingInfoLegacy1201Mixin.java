package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.neoforged.neoforge.client.ClientHooks;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Forge 1.20.1's {@code ForgeHooksClient.drawForgePingInfo(screen, server, graphics, x, y, width, relativeMouseX, relativeMouseY)}, which drew Forge's
 * mod-compatibility marker on a server list entry; 1.20.1 mods hook it to draw their own marker there. NeoForge draws nothing at that point, so the
 * body is empty; the server list entry calls it where Forge did ({@code OnlineServerEntryPingInfoLegacy1201Mixin}) when a translated mixin hooks it
 * ({@code E} row of {@code mixin-targets.tsv}). Applied before mods' mixins (priority).
 */
@Mixin(value = ClientHooks.class, priority = 100)
public abstract class ClientHooksPingInfoLegacy1201Mixin {
    private static void drawForgePingInfo(JoinMultiplayerScreen screen, ServerData server, GuiGraphicsExtractor graphics, int x, int y, int width,
            int relativeMouseX, int relativeMouseY) {
    }
}
