package org.kylebeep.legacyconnector.v1_12_2.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.item.ItemMap;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.EntityType;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Maps1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** Draws the picture of a 1.12.2 mod's map item in hand and in item frames, where 1.12.2 drew every {@code ItemMap} and 1.21.1 only draws its own. */
public final class MapDrawing1122 {
    private MapDrawing1122() {}

    /** The map of a stack as a 128x128 square at the current legacy matrix; nothing while the client has no data for it. */
    public static void draw(ItemStack stack, boolean onFrame) {
        if (!(stack.getItem() instanceof ItemMap map)) return;
        Minecraft mc = Minecraft.getMinecraft();
        var data = map.getMapData(stack, Minecraft.mcc$get$world(mc));
        if (data != null) Minecraft.mcc$get$entityRenderer(mc).getMapItemRenderer().renderMap(data, onFrame);
    }

    /** In hand: the pose is where the game drew the map's background. */
    public static void inHand(net.minecraft.world.item.ItemStack stack, PoseStack pose, MultiBufferSource buffers, int light) {
        RenderContext.beginWorld(pose, buffers, light, OverlayTexture.NO_OVERLAY);
        try {
            draw(Stacks1122.view(stack), false);
        } catch (RuntimeException | LinkageError e) {
            RenderContext.failed();
            RenderErrors1122.report("drawing a held map", e);
        } finally {
            RenderContext.end();
        }
    }

    /** Whether the frame shows a mod's map; the pose is then turned as 1.12.2 turned maps (quarter turns), before the frame event's handlers see it. */
    public static boolean turnFrame(net.neoforged.neoforge.client.event.RenderItemInFrameEvent e) {
        if (Maps1122.mapItem(e.getItemStack()) == null) return false;
        int rotation = e.getItemFrameEntity().getRotation();
        e.getPoseStack().mulPose(Axis.ZP.rotationDegrees((rotation % 4 * 2 - rotation) * 45.0F));
        return true;
    }

    /** The map in an item frame, instead of its flat item. */
    public static void inFrame(net.neoforged.neoforge.client.event.RenderItemInFrameEvent e) {
        org.kylebeep.legacyconnector.client.ItemFrames.drawFrame(e.getMultiBufferSource());
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
        pose.scale(0.0078125F, 0.0078125F, 0.0078125F);
        pose.translate(-64.0F, -64.0F, -1.0F);
        RenderContext.beginWorld(pose, e.getMultiBufferSource(), e.getItemFrameEntity().getType() == EntityType.GLOW_ITEM_FRAME ? 15728850 : e.getPackedLight(),
                OverlayTexture.NO_OVERLAY);
        try {
            draw(Stacks1122.view(e.getItemStack()), true);
        } catch (RuntimeException | LinkageError x) {
            RenderContext.failed();
            RenderErrors1122.report("drawing a map in an item frame", x);
        } finally {
            RenderContext.end();
            pose.popPose();
        }
        e.setCanceled(true);
    }
}
