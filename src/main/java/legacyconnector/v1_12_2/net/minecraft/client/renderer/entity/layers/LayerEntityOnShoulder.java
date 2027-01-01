package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers;

import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderManager;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;

/**
 * 1.12.2 shoulder-parrot layer of the player renderer. The modern player renderer draws the parrots of the players it draws; for a player the legacy
 * renderer draws, this layer places the modern parrot where 1.12.2 had it (the modern layer moves and poses it alike).
 */
public class LayerEntityOnShoulder implements LayerRenderer<EntityPlayer> {
    private final RenderManager renderManager;
    /** The player renderer this layer belongs to. */
    public legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer mcc$player;
    private static net.minecraft.client.renderer.entity.player.PlayerRenderer mcc$parent;
    private static net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer<net.minecraft.client.player.AbstractClientPlayer> mcc$parrots;
    protected RenderLivingBase<? extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase> leftRenderer;
    private ModelBase leftModel;
    private ResourceLocation leftResource;
    private java.util.UUID leftUniqueId;
    private Class<?> leftEntityClass;
    protected RenderLivingBase<? extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase> rightRenderer;
    private ModelBase rightModel;
    private ResourceLocation rightResource;
    private java.util.UUID rightUniqueId;
    private Class<?> rightEntityClass;

    public LayerEntityOnShoulder(RenderManager p_i47370_1_) {
        this.renderManager = p_i47370_1_;
    }

    @Override
    public void doRenderLayer(EntityPlayer entitylivingbaseIn, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        if (legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderPlayer.mcc$drawing != entitylivingbaseIn
                || !(entitylivingbaseIn.mcc$entity instanceof net.minecraft.client.player.AbstractClientPlayer player)) return;
        for (int side = 0; side < 2; side++) {
            boolean left = side == 0;
            if ((left ? player.getShoulderEntityLeft() : player.getShoulderEntityRight()).isEmpty()) continue;
            legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.pushMatrix();
            try {
                org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.tell(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122.PARROT, mcc$player, entitylivingbaseIn, left);
                var pose = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.pose();
                var buffers = org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.buffers();
                if (pose == null || buffers == null || !(net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player)
                        instanceof net.minecraft.client.renderer.entity.player.PlayerRenderer parent)) continue;
                if (mcc$parent != parent) { // the renderers are made anew with the resources
                    mcc$parrots = new net.minecraft.client.renderer.entity.layers.ParrotOnShoulderLayer<>(parent, net.minecraft.client.Minecraft.getInstance().getEntityModels());
                    mcc$parent = parent;
                }
                mcc$parrots.render(pose, buffers, org.kylebeep.legacyconnector.v1_7_10.client.RenderContext.vertexLight(), player, limbSwing, limbSwingAmount, netHeadYaw, headPitch, left);
            } finally {
                legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager.popMatrix();
            }
        }
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
