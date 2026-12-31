package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_7_10.net.minecraft.client.model.ModelBiped;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import org.kylebeep.legacyconnector.client.LegacyArmorPose;

/**
 * Forge's {@code RenderPlayerEvent.SetArmorModel}: 1.7.10's RenderPlayer posted it for each of its four armour passes, whatever was worn there (the stack is
 * null for an empty slot), in the player's own matrix and with its model posed. Handlers draw gloves, belts and wings from it.
 */
final class ArmorPasses1710 {
    private ArmorPasses1710() {}

    /** 1.7.10's renderPassModel between two draws: the model a handler left, null once a worn piece's own model took its place. */
    static ModelBase left;

    /** What the model of a pass is drawn with. */
    record Walk(float swing, float amount, float age, float yaw, float pitch, float partial) {}

    /**
     * Posts pass {@code pass} (0 helmet .. 3 boots). True when a handler answered for it: the worn piece is not drawn then, but the model the handler gave the
     * renderer is, if the answer is above 0.
     */
    static boolean answered(EntityPlayer player, RenderPlayer renderer, int pass, ItemStack worn, HumanoidModel<?> body, ModelBiped posed, Walk walk,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        ModelBiped main = renderer.modelBipedMain;
        float onGround = main.onGround;
        boolean riding = main.isRiding, child = main.isChild, sneak = main.isSneak, aimed = main.aimedBow;
        int right = main.heldItemRight;
        boolean[] answered = new boolean[1];
        RenderContext.beginWorld(pose, buffers, light, overlay);
        boolean overSkin = RenderContext.setOverSkin(true);
        try {
            // handlers copy these onto models of their own
            main.onGround = posed.onGround;
            main.isRiding = posed.isRiding;
            main.isChild = player.isChild();
            main.isSneak = posed.isSneak;
            if (posed.aimedBow) main.aimedBow = true; // one a Pre handler set stays, like heldItemLeft
            main.heldItemRight = posed.heldItemRight;
            if (pass == 0 && left != null) { // RendererLivingEntity.doRender, before the passes
                left.onGround = main.onGround;
                left.isRiding = main.isRiding;
                left.isChild = main.isChild;
            }
            LegacyPlayerPose.whilePosed(main, body instanceof PlayerModel<?> p ? p : null, () -> {
                renderer.setRenderPassModel(null);
                int answer = ClientEvents1710.armorPass(player, renderer, 3 - pass, walk.partial(), worn);
                ModelBase model = renderer.mcc$renderPassModel();
                if (answer == -1 && worn != null && worn.getItem() instanceof ItemArmor) left = null;
                else if (model != null) left = model;
                if (answer == -1 || answer > 0 && model == null) return;
                answered[0] = true;
                if (answer > 0) draw(player, renderer, pass, model, answer, body, walk, pose, buffers, light, overlay);
            });
        } finally {
            RenderContext.setOverSkin(overSkin);
            RenderContext.end();
            main.onGround = onGround;
            main.isRiding = riding;
            main.isChild = child;
            main.isSneak = sneak;
            main.aimedBow = aimed;
            main.heldItemRight = right;
        }
        return answered[0];
    }

    private static void draw(EntityPlayer player, RenderPlayer renderer, int pass, ModelBase model, int answer, HumanoidModel<?> body, Walk w, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay) {
        boolean glint = (answer & 15) == 15, second = (answer & 240) == 16;
        RenderContext.setArmorLayering(true); // the pass' model alone: what a handler draws itself keeps the state it set
        RenderContext.setLayersMatch(glint || second);
        if (model instanceof ModelBiped b) {
            LegacyArmorPose.begin(player.mcc$entity, body, b.bipedHead, b.bipedBody, b.bipedRightArm, b.bipedLeftArm, b.bipedRightLeg, b.bipedLeftLeg);
        }
        try {
            Runnable render = () -> model.render(player, w.swing(), w.amount(), w.age(), w.yaw(), w.pitch(), 0.0625F);
            model.setLivingAnimations(player, w.swing(), w.amount(), w.partial());
            render.run();
            if (second) { // the undyed layer of dyed armour
                renderer.mcc$secondLayer(player, pass, w.partial());
                render.run();
            }
            if (glint) RenderContext.drawArmorGlint(pose, buffers, light, overlay, render);
        } finally {
            LegacyArmorPose.end();
            RenderContext.setArmorLayering(false);
            RenderContext.setLayersMatch(false);
        }
    }
}
