package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.layers;

import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelBox;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.GlStateManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderHelper;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.entity.RenderLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityTippedArrow;
import legacyconnector.v1_12_2.net.minecraft.util.math.MathHelper;

/** 1.12.2 stuck-arrows layer: each arrow, drawn as the entity it is, at a random point of a random box of the model (the same points every frame, by entity id). */
public class LayerArrow implements LayerRenderer<EntityLivingBase> {
    /** Not in 1.12.2 and no longer used; stays because {@code checkShimMembers} holds the shim to what it once offered. */
    private static final legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation ARROW = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/entity/projectiles/arrow.png");
    private final RenderLivingBase<?> renderer;

    public LayerArrow(RenderLivingBase<?> rendererIn) {
        this.renderer = rendererIn;
    }

    @Override
    public void doRenderLayer(EntityLivingBase entitylivingbaseIn, float limbSwing, float limbSwingAmount, float partialTicks, float ageInTicks, float netHeadYaw, float headPitch, float scale) {
        int count = entitylivingbaseIn.getArrowCountInEntity();
        if (count <= 0 || renderer.getMainModel() == null || renderer.getMainModel().boxList.isEmpty()) return;
        EntityTippedArrow arrow = new EntityTippedArrow(Entity.mcc$get$world(entitylivingbaseIn), Entity.mcc$get$posX(entitylivingbaseIn), Entity.mcc$get$posY(entitylivingbaseIn),
                Entity.mcc$get$posZ(entitylivingbaseIn));
        Random random = new Random((long) entitylivingbaseIn.getEntityId());
        RenderHelper.disableStandardItemLighting();
        for (int i = 0; i < count; ++i) {
            GlStateManager.pushMatrix();
            ModelRenderer part = renderer.getMainModel().getRandomModelBox(random);
            if (part.cubeList.isEmpty()) {
                GlStateManager.popMatrix();
                continue;
            }
            ModelBox box = part.cubeList.get(random.nextInt(part.cubeList.size()));
            part.postRender(0.0625F);
            float fx = random.nextFloat(), fy = random.nextFloat(), fz = random.nextFloat();
            GlStateManager.translate((box.posX1 + (box.posX2 - box.posX1) * fx) / 16.0F, (box.posY1 + (box.posY2 - box.posY1) * fy) / 16.0F,
                    (box.posZ1 + (box.posZ2 - box.posZ1) * fz) / 16.0F);
            fx = fx * 2.0F - 1.0F;
            fy = fy * 2.0F - 1.0F;
            fz = fz * 2.0F - 1.0F;
            fx = fx * -1.0F;
            fy = fy * -1.0F;
            fz = fz * -1.0F;
            float horizontal = MathHelper.sqrt(fx * fx + fz * fz);
            float yaw = (float) (Math.atan2((double) fx, (double) fz) * (180D / Math.PI));
            float pitch = (float) (Math.atan2((double) fy, (double) horizontal) * (180D / Math.PI));
            Entity.mcc$set$rotationYaw(arrow, yaw);
            Entity.mcc$set$rotationPitch(arrow, pitch);
            Entity.mcc$set$prevRotationYaw(arrow, yaw);
            Entity.mcc$set$prevRotationPitch(arrow, pitch);
            // by the renderer registered for arrows, which a mod may have replaced
            renderer.getRenderManager().renderEntity(arrow, 0.0D, 0.0D, 0.0D, 0.0F, partialTicks, false);
            GlStateManager.popMatrix();
        }
        RenderHelper.enableStandardItemLighting();
    }

    @Override
    public boolean shouldCombineTextures() {
        return false;
    }
}
