package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/** A 1.7.10 mod's map in the first person: {@code ItemRenderer.renderItemInFirstPerson}'s own steps, which swing it to the side as any held item. */
public final class MapHand1710 {
    private static final RenderType BACKGROUND = RenderType.text(ResourceLocation.withDefaultNamespace("textures/map/map_background.png"));

    private MapHand1710() {}

    /** From the hand's pose to where both arms start. {@code raised}: 1 = fully up; {@code pitch}: looking down is positive. */
    static void toArms(PoseStack pose, float swing, float raised, float pitch) {
        float root = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        pose.translate(-root * 0.4F, Mth.sin(Mth.sqrt(swing) * Mth.PI * 2.0F) * 0.2F, -Mth.sin(swing * Mth.PI) * 0.2F);
        float up = Mth.clamp(1.0F - pitch / 45.0F + 0.1F, 0.0F, 1.0F);
        up = -Mth.cos(up * Mth.PI) * 0.5F + 0.5F;
        pose.translate(0.0F, -(1.0F - raised) * 1.2F - up * 0.5F + 0.04F, -0.9F * 0.8F);
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(up * -85.0F));
    }

    static void toArm(PoseStack pose, int side) {
        pose.translate(0.0F, -0.6F, 1.1F * side);
        pose.mulPose(Axis.XP.rotationDegrees(-45.0F * side));
        pose.mulPose(Axis.ZP.rotationDegrees(-90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(59.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-65.0F * side));
    }

    /** From there to the picture's pixels. */
    static void toMap(PoseStack pose, float swing) {
        float root = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.sin(swing * swing * Mth.PI) * 20.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(-root * 20.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-root * 80.0F));
        pose.scale(0.38F, 0.38F, 0.38F);
        pose.mulPose(Axis.YP.rotationDegrees(90.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
        pose.translate(-1.0F, -1.0F, 0.0F);
        pose.scale(0.015625F, 0.015625F, 0.015625F);
    }

    /** Whether the stack was drawn here. */
    public static boolean draw(AbstractClientPlayer player, ItemStack stack, float pitch, float swing, float lowered, PoseStack pose, MultiBufferSource buffers,
            int light) {
        if (MapDrawing1710.mapItem(stack) == null) return false;
        pose.pushPose();
        try {
            toArms(pose, swing, 1.0F - lowered, pitch);
            if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer) {
                for (int side = -1; side <= 1; side += 2) {
                    pose.pushPose();
                    toArm(pose, side);
                    renderer.renderRightHand(pose, buffers, light, player); // the right arm on both sides, as the original
                    pose.popPose();
                }
            }
            toMap(pose, swing);
            var quad = buffers.getBuffer(BACKGROUND);
            var m = pose.last().pose();
            quad.addVertex(m, -7.0F, 135.0F, 0.0F).setColor(-1).setUv(0.0F, 1.0F).setLight(light);
            quad.addVertex(m, 135.0F, 135.0F, 0.0F).setColor(-1).setUv(1.0F, 1.0F).setLight(light);
            quad.addVertex(m, 135.0F, -7.0F, 0.0F).setColor(-1).setUv(1.0F, 0.0F).setLight(light);
            quad.addVertex(m, -7.0F, -7.0F, 0.0F).setColor(-1).setUv(0.0F, 0.0F).setLight(light);
            MapDrawing1710.inHand(stack, pose, buffers, light);
        } finally {
            pose.popPose();
        }
        return true;
    }
}
