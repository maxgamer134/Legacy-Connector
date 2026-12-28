package org.kylebeep.legacyconnector.mixin;

import java.lang.reflect.Method;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.multiplayer.ServerSelectionList;
import net.minecraft.client.multiplayer.ServerData;
import net.neoforged.neoforge.client.ClientHooks;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A server list entry calls Forge 1.20.1's {@code drawForgePingInfo} at the end of its render, with Forge's arguments (the entry's left and top, its
 * width, the mouse relative to the entry), so 1.20.1 mods' hooks of it draw their marker ({@code ClientHooksPingInfoLegacy1201Mixin}). Only when a
 * translated mixin hooks the method; otherwise nothing is called.
 */
@Mixin(ServerSelectionList.OnlineServerEntry.class)
public abstract class OnlineServerEntryPingInfoLegacy1201Mixin {
    @Unique
    private static final String PING_INFO = "(Lnet/minecraft/client/gui/screens/multiplayer/JoinMultiplayerScreen;Lnet/minecraft/client/multiplayer/ServerData;"
            + "Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIII)V";

    @Unique
    private static Method legacyconnector$pingInfo;

    @Unique
    private static byte legacyconnector$state;

    @Shadow @Final private JoinMultiplayerScreen screen;

    @Shadow @Final private ServerData serverData;

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void legacyconnector$legacyPingInfo(GuiGraphicsExtractor graphics, int index, int top, int left, int width, int height, int mouseX, int mouseY,
            boolean hovering, float partialTick, CallbackInfo ci) {
        byte s = legacyconnector$state;
        if (s == 0) {
            s = 1;
            if (LegacyHookTargets.hooked("net/neoforged/neoforge/client/ClientHooks", "drawForgePingInfo", PING_INFO)) {
                try {
                    Method m = ClientHooks.class.getDeclaredMethod("drawForgePingInfo", JoinMultiplayerScreen.class, ServerData.class, GuiGraphicsExtractor.class,
                            int.class, int.class, int.class, int.class, int.class);
                    m.setAccessible(true);
                    legacyconnector$pingInfo = m;
                    s = 2;
                } catch (ReflectiveOperationException | RuntimeException e) {
                    s = 1;
                }
            }
            legacyconnector$state = s;
        }
        if (s != 2) return;
        try {
            legacyconnector$pingInfo.invoke(null, this.screen, this.serverData, graphics, left, top, width, mouseX - left, mouseY - top);
        } catch (ReflectiveOperationException | RuntimeException e) {
            legacyconnector$state = 1;
            org.slf4j.LoggerFactory.getLogger("legacyconnector").warn("Forge 1.20.1 drawForgePingInfo failed (reported once): {}", e.toString());
        }
    }
}
