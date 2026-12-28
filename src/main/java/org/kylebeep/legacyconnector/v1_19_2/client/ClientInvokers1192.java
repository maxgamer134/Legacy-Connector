package org.kylebeep.legacyconnector.v1_19_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.net.URI;
import net.minecraft.util.Util;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Client methods of 1.19.2 that mods reach through their own {@code @Invoker}s and that 1.21.1 removed or reshaped (rows of
 * {@code forward/1.19.2/mc-calls.tsv}): each does what the 1.19.2 method did.
 */
public final class ClientInvokers1192 {
    private ClientInvokers1192() {}

    /** 1.19.2 {@code Screen.openLink(uri)}: the system browser opens the link (1.21.1 asks through a confirm screen built elsewhere). */
    public static void openLink(Screen screen, URI uri) {
        Util.getPlatform().openUri(uri);
    }

    /**
     * 1.19.2-1.20.1 {@code DebugScreenOverlay.drawChart(pose, timer, x, width, left)}: the frame-time chart of the client's timer or the tick-time chart of
     * the integrated server's, drawn by 1.21.1's matching chart at that place on the graphics the pose belongs to.
     */
    public static void debugDrawChart(net.minecraft.client.gui.components.DebugScreenOverlay overlay, PoseStack pose,
            org.kylebeep.legacyconnector.v1_20_1.migrate.FrameTimer1201 timer, int x, int width, boolean left) {
        debugDrawChart(overlay, org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.graphics(pose), timer, x, width, left);
    }

    /** As {@link #debugDrawChart(net.minecraft.client.gui.components.DebugScreenOverlay, PoseStack, org.kylebeep.legacyconnector.v1_20_1.migrate.FrameTimer1201, int, int, boolean)}, 1.20.1's form. */
    public static void debugDrawChart(net.minecraft.client.gui.components.DebugScreenOverlay overlay, net.minecraft.client.gui.GuiGraphicsExtractor graphics,
            org.kylebeep.legacyconnector.v1_20_1.migrate.FrameTimer1201 timer, int x, int width, boolean left) {
        if (timer != null && timer.server()) overlay.tpsChart.extractRenderState(graphics, x, overlay.tpsChart.getWidth(width));
        else overlay.fpsChart.extractRenderState(graphics, x, overlay.fpsChart.getWidth(width));
    }

    /**
     * 1.19.2 {@code HumanoidArmorLayer.renderModel(poseStack, buffers, light, glint, model, red, green, blue, texture)}: the armour model drawn with the
     * texture, tinted, through the armour foil buffer when it glints (1.21.1 draws the glint in a separate pass and takes a packed colour).
     */
    public static void armorRenderModel(HumanoidArmorLayer<?, ?, ?> layer, PoseStack poseStack, MultiBufferSource buffers, int light, boolean glint, Model model,
            float red, float green, float blue, Identifier texture) {
        VertexConsumer consumer = ItemRenderer.getArmorFoilBuffer(buffers, net.minecraft.client.renderer.rendertype.RenderTypes.armorCutoutNoCull(texture), glint);
        model.renderToBuffer(poseStack, consumer, light, OverlayTexture.NO_OVERLAY, ARGB.ARGB32.colorFromFloat(1.0F, red, green, blue));
    }
}
