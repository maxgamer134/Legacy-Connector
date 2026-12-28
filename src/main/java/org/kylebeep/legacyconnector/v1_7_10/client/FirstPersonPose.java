package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemUseAnimation;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * 1.7.10's first-person item matrix, for {@code IItemRenderer}s drawing {@code EQUIPPED_FIRST_PERSON}: they are tuned to it
 * (Thaumcraft's Thaumometer undoes it to hold the device in front of the camera) and land off screen from the modern item
 * display transform. The main hand's pose is captured where NeoForge posts {@link RenderHandEvent} (camera bob and arm sway
 * applied, as in 1.7.10 before {@code renderItemInFirstPerson} placed the item), and the item is placed from it the 1.7.10 way.
 */
public final class FirstPersonPose {
    private static final Matrix4f POSE = new Matrix4f();
    private static final Matrix3f NORMAL = new Matrix3f();
    private static float equipProgress = 1.0F;
    private static float swing;
    private static long frame = -1;
    /** Whether vanilla places this frame's main-hand item itself (no mod cancelled the hand to draw it in its own place). */
    private static boolean vanillaHand;

    private FirstPersonPose() {}

    public static void register() {
        // last, cancelled events too: a mod that draws the hand itself (Create's Extendo Grip holds the item at the grip's tip) cancels it
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, RenderHandEvent.class, e -> {
            if (e.getHand() != InteractionHand.MAIN_HAND) return;
            vanillaHand = !e.isCanceled();
            POSE.set(e.getPoseStack().last().pose());
            NORMAL.set(e.getPoseStack().last().normal());
            equipProgress = 1.0F - e.getEquipProgress(); // modern 0 = raised, 1.7.10 1 = raised
            swing = e.getSwingProgress();
            frame = net.minecraft.client.Minecraft.getInstance().getFrameTimeNs();
        });
    }

    /** How far the held item is raised, 1.7.10's {@code equippedProgress}. */
    public static float equipProgress() {
        return equipProgress;
    }

    /**
     * Replaces the pose with 1.7.10's first-person item matrix, up to Forge's {@code renderEquippedItem}. False when this
     * frame's hand pose is unknown or a mod draws the hand in its own place (the caller keeps its pose and the modern transform: the matrix
     * starts from the hand's pose and would pull the item back to where the bare hand holds it).
     */
    public static boolean apply(PoseStack pose) {
        if (frame != net.minecraft.client.Minecraft.getInstance().getFrameTimeNs() || !vanillaHand) return false;
        pose.last().pose().set(POSE);
        pose.last().normal().set(NORMAL);
        float f6 = Mth.sin(swing * Mth.PI);
        float f7 = Mth.sin(Mth.sqrt(swing) * Mth.PI);
        // ItemRenderer.renderItemInFirstPerson: an item in use (eaten, drunk, blocking) does not sway with the swing; eating and drinking
        // raise it to the mouth and shake it
        var player = net.minecraft.client.Minecraft.getInstance().player;
        var use = player != null && player.isUsingItem() && player.getUsedItemHand() == InteractionHand.MAIN_HAND ? player.getUseItem() : null;
        ItemUseAnimation anim = use == null || use.isEmpty() ? null : use.getUseAnimation();
        if (anim == ItemUseAnimation.EAT || anim == ItemUseAnimation.DRINK) {
            float partial = net.minecraft.client.Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
            float left = player.getUseItemRemainingTicks() - partial + 1.0F;
            int duration = Math.max(1, use.getUseDuration(player));
            float done = 1.0F - left / duration;
            float rest = 1.0F - done;
            rest = rest * rest * rest;
            rest = rest * rest * rest;
            rest = rest * rest * rest;
            float raise = 1.0F - rest;
            pose.translate(0.0F, Mth.abs(Mth.cos(left / 4.0F * Mth.PI) * 0.1F) * (done > 0.2F ? 1 : 0), 0.0F);
            pose.translate(raise * 0.6F, -raise * 0.5F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(raise * 90.0F));
            pose.mulPose(Axis.XP.rotationDegrees(raise * 10.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(raise * 30.0F));
        } else if (anim == null) {
            pose.translate(-f7 * 0.4F, Mth.sin(Mth.sqrt(swing) * Mth.PI * 2.0F) * 0.2F, -f6 * 0.2F);
        }
        pose.translate(0.7F * 0.8F, -0.65F * 0.8F - (1.0F - equipProgress) * 0.6F, -0.9F * 0.8F);
        pose.mulPose(Axis.YP.rotationDegrees(45.0F));
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.sin(swing * swing * Mth.PI) * 20.0F));
        pose.mulPose(Axis.ZP.rotationDegrees(-f7 * 20.0F));
        pose.mulPose(Axis.XP.rotationDegrees(-f7 * 80.0F));
        pose.scale(0.4F, 0.4F, 0.4F);
        if (anim == ItemUseAnimation.BLOCK) {
            // a sword held up to block
            pose.translate(-0.5F, 0.2F, 0.0F);
            pose.mulPose(Axis.YP.rotationDegrees(30.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-80.0F));
            pose.mulPose(Axis.YP.rotationDegrees(60.0F));
        }
        return true;
    }
}
