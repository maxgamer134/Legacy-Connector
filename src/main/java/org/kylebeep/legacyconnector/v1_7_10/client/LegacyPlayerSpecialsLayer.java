package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EventBridge1710;

/**
 * 1.7.10's {@code RenderPlayer.renderSpecials}: {@code RenderPlayerEvent.Specials.Pre/Post} are posted here, after the model, in the model's own
 * matrix (the pose layers draw in), not at the camera as the other player events. Listeners that draw a model of their own at the player (Legends'
 * Kiryu mech) depend on that space.
 */
/*
 * It is there twice: the first of the layers posts Pre, whose answer hides the cape, the head item and the held item the game draws in between
 * (HiddenSpecials), the last one posts Post.
 */
public class LegacyPlayerSpecialsLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final boolean first;

    public LegacyPlayerSpecialsLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean first) {
        super(parent);
        this.first = first;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount, float partialTick,
            float ageInTicks, float netHeadYaw, float headPitch) {
        if (first) HiddenSpecials.clear(player);
        else EventBridge1710.drawReplacedHat(player, getParentModel(), pose, buffers, light); // a mod's own hat part, drawn in the main pass in 1.7.10
        if (!EventBridge1710.wantsPlayerSpecials()) return;
        if (!first && HiddenSpecials.takeRefused(player)) return; // 1.7.10 left the whole step then, its end included
        boolean overSkin = RenderContext.setOverSkin(true);
        try {
            LegacyPlayerPose.whilePosed(EventBridge1710.playerRenderer().modelBipedMain, getParentModel(),
                    () -> EventBridge1710.postPlayerSpecials(player, partialTick, pose, buffers, light, first));
        } finally {
            RenderContext.setOverSkin(overSkin);
        }
    }
}
