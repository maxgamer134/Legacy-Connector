package legacyconnector.v1_7_10.net.minecraft.client.renderer.entity;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_7_10.org.lwjgl.opengl.GL11;

/** 1.7.10's snow golem renderer (also the base of mod snowmen): the snowman model and texture, and the pumpkin it has for a head. */
public class RenderSnowMan extends RenderLiving {
    private static final ResourceLocation snowManTextures = new ResourceLocation("textures/entity/snowman.png");

    private legacyconnector.v1_7_10.net.minecraft.client.model.ModelSnowMan snowmanModel;

    public RenderSnowMan() {
        super(new legacyconnector.v1_7_10.net.minecraft.client.model.ModelSnowMan(), 0.5F);
        this.snowmanModel = (legacyconnector.v1_7_10.net.minecraft.client.model.ModelSnowMan) mainModel;
        setRenderPassModel(snowmanModel);
    }

    /** 1.7.10's typed overload, the one a mod's subclass overrides to give its mob its own skin. */
    protected ResourceLocation getEntityTexture(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman snowman) {
        return snowManTextures;
    }

    @Override
    protected ResourceLocation getEntityTexture(Entity entity) {
        return entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman snowman ? getEntityTexture(snowman) : snowManTextures;
    }

    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman snowman, float partialTicks) {
        super.renderEquippedItems(snowman, partialTicks);
        var pumpkin = new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Blocks.pumpkin, 1);
        if (!(pumpkin.getItem() instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock)) return;
        GL11.glPushMatrix();
        snowmanModel.head.postRender(0.0625F);
        if (mcc$held3d(pumpkin)) {
            GL11.glTranslatef(0.0F, -0.34375F, 0.0F);
            GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
            GL11.glScalef(0.625F, -0.625F, 0.625F);
        }
        (renderManager != null ? renderManager : RenderManager.instance).itemRenderer.renderItem(snowman, pumpkin, 0);
        GL11.glPopMatrix();
    }

    @Override
    protected void renderEquippedItems(legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase entity, float partialTicks) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySnowman snowman) renderEquippedItems(snowman, partialTicks);
        else super.renderEquippedItems(entity, partialTicks);
    }

    /** Whether 1.7.10 held the block as a cube: by its render type, or because the item's own renderer asks for the block helper (Forge). */
    static boolean mcc$held3d(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
        var type = legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRenderType.EQUIPPED;
        var custom = legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.getItemRenderer(stack, type);
        if (custom != null && custom.shouldUseRenderHelper(type, stack, legacyconnector.v1_7_10.net.minecraftforge.client.IItemRenderer.ItemRendererHelper.BLOCK_3D)) return true;
        return legacyconnector.v1_7_10.net.minecraft.client.renderer.RenderBlocks.renderItemIn3d(legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(stack.getItem()).getRenderType());
    }
}
