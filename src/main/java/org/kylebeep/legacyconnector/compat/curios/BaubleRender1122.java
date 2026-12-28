package org.kylebeep.legacyconnector.compat.curios;

import com.mojang.blaze3d.vertex.PoseStack;
import legacyconnector.v1_12_2.baubles.api.render.IRenderBauble;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyEntityRenderer1122;
import org.kylebeep.legacyconnector.v1_12_2.client.LegacyPlayerLayer1122;
import org.kylebeep.legacyconnector.v1_12_2.client.RenderErrors1122;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.client.CuriosRendererRegistry;
import top.theillusivec4.curios.api.client.ICurioRenderer;

/**
 * Worn 1.12 baubles drawn through Curios: an item that implements {@link IRenderBauble} gets a Curios renderer, so Curios' layer calls it
 * where it draws curios (and leaves it out when the slot's rendering is switched off). The renderer runs the item's
 * {@code onPlayerBaubleRender} as the 1.12 bauble layer did: once for the body in the player's model space, then once for the head in
 * the head's rotation (body yaw undone, head yaw and pitch applied), with a pushed matrix and a white colour each, skipped for invisible
 * players. Client only.
 */
public final class BaubleRender1122 implements ICurioRenderer {
    private static final BaubleRender1122 INSTANCE = new BaubleRender1122();

    private BaubleRender1122() {}

    /** Registers the renderer for a modern item whose legacy item draws itself when worn. */
    static void register(net.minecraft.world.item.Item modern, legacyconnector.v1_12_2.net.minecraft.item.Item legacy) {
        if (legacy instanceof IRenderBauble) CuriosRendererRegistry.register(modern, () -> INSTANCE);
    }

    @Override
    public <T extends LivingEntity, M extends EntityModel<T>> void render(net.minecraft.world.item.ItemStack stack, SlotContext slotContext, PoseStack pose,
            RenderLayerParent<T, M> parent, MultiBufferSource buffers, int light, float limbSwing, float limbSwingAmount, float partialTicks,
            float ageInTicks, float netHeadYaw, float headPitch) {
        if (!(slotContext.entity() instanceof AbstractClientPlayer player) || player.hasEffect(MobEffects.INVISIBILITY)) return;
        ItemStack legacyStack = Stacks1122.fromModern(stack);
        if (!(legacyStack.getItem() instanceof IRenderBauble bauble)) return;
        if (!(EntityBridge1122.wrap(player) instanceof EntityPlayer legacyPlayer)) return;
        LegacyEntityRenderer1122.updateView(RenderManager.mcc$instance(), partialTicks);
        if (parent.getModel() instanceof PlayerModel<?> model) {
            RenderPlayer renderer = RenderManager.mcc$instance().getSkinMap().get(player.getSkin().model() == net.minecraft.world.entity.player.PlayerSkin.Model.SLIM ? "slim" : "default");
            @SuppressWarnings("unchecked") PlayerModel<AbstractClientPlayer> playerModel = (PlayerModel<AbstractClientPlayer>) model;
            if (renderer != null) LegacyPlayerLayer1122.pose(renderer.getMainModel(), playerModel, player);
        }
        // Baubles' layer answered false to shouldCombineTextures: a hurt player's baubles were not reddened
        RenderContext.beginWorld(pose, buffers, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
        try {
            draw(bauble, legacyStack, legacyPlayer, IRenderBauble.RenderType.BODY, partialTicks);
            float yaw = player.yHeadRotO + (player.yHeadRot - player.yHeadRotO) * partialTicks;
            float yawOffset = player.yBodyRotO + (player.yBodyRot - player.yBodyRotO) * partialTicks;
            float pitch = player.xRotO + (player.getXRot() - player.xRotO) * partialTicks;
            GlStateManager.pushMatrix();
            try {
                GlStateManager.rotate(yawOffset, 0.0F, -1.0F, 0.0F);
                GlStateManager.rotate(yaw - 270.0F, 0.0F, 1.0F, 0.0F);
                GlStateManager.rotate(pitch, 0.0F, 0.0F, 1.0F);
                draw(bauble, legacyStack, legacyPlayer, IRenderBauble.RenderType.HEAD, partialTicks);
            } finally {
                GlStateManager.popMatrix();
            }
        } finally {
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            RenderContext.resetState();
            RenderContext.end();
        }
    }

    private static void draw(IRenderBauble bauble, ItemStack stack, EntityPlayer player, IRenderBauble.RenderType type, float partialTicks) {
        GlStateManager.pushMatrix();
        try {
            GlStateManager.color(1.0F, 1.0F, 1.0F, 1.0F);
            legacyconnector.v1_12_2.net.minecraft.client.renderer.Tessellator.mcc$reset();
            bauble.onPlayerBaubleRender(stack, player, type, partialTicks);
        } catch (RuntimeException | LinkageError e) {
            RenderErrors1122.report("drawing the worn bauble " + bauble.getClass().getName(), e);
        } finally {
            GlStateManager.popMatrix();
        }
    }
}
