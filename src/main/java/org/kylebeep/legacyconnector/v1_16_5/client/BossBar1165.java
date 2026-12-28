package org.kylebeep.legacyconnector.v1_16_5.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_18_2.client.gui.RenderGameOverlay1182;

/**
 * Forward stage A1, Forge 36's {@code ForgeHooksClient.bossBarRenderPre/Post}: a mod that draws its own boss bars calls them around each bar, as the
 * vanilla overlay did, so overlay listeners can move or hide them. Forge 43 replaced the pair with {@code CustomizeGuiOverlayEvent.BossEventProgress},
 * which the vanilla overlay posts; these post Forge 36's events (the stand-ins of {@link RenderGameOverlay1182}) on the game bus, as Forge 36 did,
 * and hand the {@code BossInfo} event back for its cancel flag and increment.
 */
public final class BossBar1165 {
    private BossBar1165() {
    }

    public static RenderGameOverlay1182.BossInfo bossBarRenderPre(PoseStack poseStack, Window window, LerpingBossEvent bossInfo, int x, int y,
            int increment) {
        RenderGameOverlay1182.BossInfo event = new RenderGameOverlay1182.BossInfo(poseStack, partialTick(), window, bossInfo, x, y, increment);
        NeoForge.EVENT_BUS.post(event);
        return event;
    }

    public static void bossBarRenderPost(PoseStack poseStack, Window window) {
        NeoForge.EVENT_BUS.post(new RenderGameOverlay1182.Post(poseStack, partialTick(), window, RenderGameOverlay1182.ElementType.BOSSINFO));
    }

    private static float partialTick() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }
}
