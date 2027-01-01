package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAwardStatsPacket;
import org.kylebeep.legacyconnector.v1_16_5.client.StatsUpdateListener1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16.5's statistics packet told any open screen that implemented {@code StatsUpdateListener}; 1.21.1 tells only its own statistics screen. A legacy
 * screen implementing the stand-in {@link StatsUpdateListener1165} is told again, after the values were stored (one instanceof test per packet).
 * So is a 1.7.10 screen that waits for them ({@code IProgressMeter}).
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerStats1165Mixin {
    @Inject(method = "handleAwardStats", at = @At("TAIL"), require = 0)
    private void legacyconnector$legacyStatsListener(ClientboundAwardStatsPacket packet, CallbackInfo ci) {
        Object screen = Minecraft.getInstance().screen;
        if (screen instanceof StatsUpdateListener1165 listener && !(screen instanceof StatsScreen)) listener.onStatsUpdated();
        org.kylebeep.legacyconnector.v1_7_10.client.ClientGui.statisticsCame(screen);
    }
}
