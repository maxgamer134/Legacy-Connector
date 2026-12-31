package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * 1.7.10's raised sword: a legacy item whose use action is {@code block} turns in the hand while it is used. The game's own hand only holds such
 * an item still (its shields are turned by their models), so legacy swords showed no sign of blocking.
 */
public final class SwordBlock1710 {
    private SwordBlock1710() {}

    /** Whether the player is blocking with this legacy item in that arm. */
    public static boolean blocking(Player player, HumanoidArm arm, ItemStack stack) {
        if (player == null || !player.isUsingItem() || player.getUseItemRemainingTicks() <= 0 || stack.isEmpty()) return false;
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        return player.getUsedItemHand() == hand
                && (stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyItemAdapter
                        || stack.getItem() instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockItemAdapter)
                && stack.getUseAnimation() == UseAnim.BLOCK;
    }

    /**
     * Whether {@code RenderPlayer.renderEquippedItems} turned the item for a block: only an {@code isFull3D} one, and none whose own renderer draws it as a
     * block (those were placed as blocks, before this was asked).
     */
    public static boolean turns(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        if (stack == null || stack.getItem() == null || !stack.getItem().isFull3D()) return false;
        var type = legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED;
        try {
            var renderer = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(stack, type);
            return renderer == null || !renderer.shouldUseRenderHelper(type, stack, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.BLOCK_3D);
        } catch (RuntimeException | LinkageError e) {
            return true; // a renderer that cannot answer: the item renderer logs it
        }
    }

    /**
     * The game's resting arm, then what {@code renderItemInFirstPerson} added for a block. 1.7.10 added it after turning by 45 degrees and scaling
     * by 0.4, so it is wrapped in that turn and its offset scaled; the item model's own transform follows. The turns of a swing that still runs came
     * first, in use or not (only its shift was left out). {@code side} is -1 for the left arm.
     */
    public static void firstPerson(PoseStack pose, int side, float equip, float swing) {
        pose.translate(side * 0.56F, -0.52F - equip * 0.6F, -0.72F);
        pose.mulPose(Axis.YP.rotationDegrees(side * 45.0F));
        float f = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        pose.mulPose(Axis.YP.rotationDegrees(side * -20.0F * Mth.sin(swing * swing * Mth.PI)));
        pose.mulPose(Axis.ZP.rotationDegrees(side * -20.0F * f));
        pose.mulPose(Axis.XP.rotationDegrees(-80.0F * f));
        pose.translate(side * -0.5F * 0.4F, 0.2F * 0.4F, 0.0F);
        pose.mulPose(Axis.YP.rotationDegrees(side * 30.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-80.0F));
        pose.mulPose(Axis.YP.rotationDegrees(side * 60.0F));
        pose.mulPose(Axis.YP.rotationDegrees(side * -45.0F));
    }

    /**
     * The arm that blocks: {@code ModelBiped} with {@code heldItemRight} 3 raised it by 54 degrees and turned it to neither side. The game's own arm
     * turns 30 degrees inward and follows the head, which put the sword through the body.
     */
    public static void poseArm(net.minecraft.client.model.geom.ModelPart arm) {
        arm.xRot = arm.xRot * 0.5F - 0.31415927F * 3;
        arm.yRot = 0.0F;
    }

    /**
     * Third person, on the arm bone: {@code RenderPlayer.renderEquippedItems}' block turn, made at the grip it was made at. {@code side} is -1 for the left
     * arm, which 1.7.10 did not have: the mirror image. {@code turned} is {@code Item.shouldRotateAroundWhenRendering}: 1.7.10 made that half turn
     * first, and it is part of the item's own placement, which follows.
     */
    public static void thirdPerson(PoseStack pose, int side, boolean turned) {
        pose.translate(side * -0.0625F, 0.4375F, 0.0625F);
        if (turned) {
            pose.mulPose(Axis.ZP.rotationDegrees(180.0F));
            pose.translate(0.0F, -0.125F, 0.0F);
        }
        pose.translate(side * 0.05F, 0.0F, -0.1F);
        pose.mulPose(Axis.YP.rotationDegrees(side * -50.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-10.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(side * -60.0F));
        if (turned) {
            pose.translate(0.0F, 0.125F, 0.0F);
            pose.mulPose(Axis.ZP.rotationDegrees(-180.0F));
        }
        pose.translate(side * 0.0625F, -0.4375F, -0.0625F);
    }
}
