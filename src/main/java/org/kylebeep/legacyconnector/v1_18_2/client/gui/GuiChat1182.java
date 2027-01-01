package org.kylebeep.legacyconnector.v1_18_2.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_19_2.migrate.GuiCalls1192;

/**
 * Forge 36 to 40's protected {@code ForgeIngameGui.renderChat(width, height, poseStack)}, which a mod's own screen calls by name to show the chat over it:
 * the overlay event, then the chat at the place the event's listeners leave it.
 */
public final class GuiChat1182 {
    private GuiChat1182() {}

    /** {@code gui}: the game's, of which Forge's class is no longer a subclass. */
    public static void renderChat(Object gui, int width, int height, PoseStack pose) {
        Minecraft mc = Minecraft.getInstance();
        var event = new RenderGameOverlay1182.Chat(pose, mc.getTimer().getGameTimeDeltaPartialTick(false), mc.getWindow(), 0, height - 48);
        if (NeoForge.EVENT_BUS.post(event).isCanceled()) return;
        pose.pushPose();
        // up to 1.19 the chat was drawn upwards from the matrix, moved to 48 above the lower edge; it finds that place itself now
        pose.translate(event.getPosX(), event.getPosY() - (height - 48), 0.0D);
        GuiCalls1192.renderChat(mc.gui.getChat(), pose, mc.gui.getGuiTicks());
        pose.popPose();
    }
}
